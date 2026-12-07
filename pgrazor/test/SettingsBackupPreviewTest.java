package dev.pgrazor;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.function.BooleanSupplier;
import org.json.JSONObject;

public final class SettingsBackupPreviewTest {
    private static final String LABEL="privateFavorite";
    private static final String VALUE="PrivateReplacement";
    private static final String PRIVATE_COORD="17.12345";
    private static final String FILE_META="private-backup-metadata";
    private static int importsAtChoose;

    private static void require(boolean condition,String description){
        if(!condition)throw new AssertionError(description);
    }
    private static void await(BooleanSupplier predicate)throws Exception{
        long stop=System.nanoTime()+3_000_000_000L;
        while(!predicate.getAsBoolean()&&System.nanoTime()<stop)Thread.sleep(5);
        require(predicate.getAsBoolean(),"Asynchronous UI did not reach expected state");
    }
    private static boolean hasText(View view,String text){
        if(view instanceof TextView&&((TextView)view).getText().toString().contains(text))return true;
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)if(hasText(group.getChildAt(i),text))return true;
        }
        return false;
    }
    private static byte[] valid(String replacement)throws Exception{
        JSONObject doc=new JSONObject().put("format","PGRazor settings").put("version",1).put("speedKmh",3)
            .put("privateMetadata",FILE_META)
            .put("settings",new JSONObject().put("darkTheme","true").put("concealUsernameText",replacement))
            .put("preferences",new JSONObject()
                .put("pgrazor-map",new JSONObject().put("Stops",true))
                .put("pgrazor-saved-places-v1",new JSONObject().put("places",
                    "[{\"id\":\"privateId\",\"name\":\""+LABEL+"\",\"latitude\":"+PRIVATE_COORD+",\"longitude\":12}]  \n")));
        return doc.toString().getBytes(StandardCharsets.UTF_8);
    }
    private static void choose(SettingsBackup flow,Application app,byte[] bytes){
        importsAtChoose=Control.imports.get();
        AlertDialog.latest=null;app.resolver.supplied=bytes;
        flow.result(72,Activity.RESULT_OK,new Intent().setData(Uri.fromFile(new File("fixture"))));
    }
    private static AlertDialog review()throws Exception{
        await(()->AlertDialog.latest!=null||Control.imports.get()>importsAtChoose);
        AlertDialog shown=AlertDialog.latest;
        require(shown!=null,"A selected backup was imported before review");
        require("Review settings import".equals(shown.title),"Wrong confirmation dialog");
        return shown;
    }
    private static void assertRejected(SettingsBackup flow,Application app,String input,String reason)throws Exception{
        choose(flow,app,input.getBytes(StandardCharsets.UTF_8));
        await(()->AlertDialog.latest!=null||hasText(app.body,"Cannot review this backup"));
        require(AlertDialog.latest==null&&Control.imports.get()==0&&AccountProfiles.edits.get()==0
            &&!hasText(app.body,FILE_META),reason+" reached review or changed settings");
    }

    private static void documentBoundaries(SettingsBackup flow,Application app)throws Exception{
        String valid=new String(valid(VALUE),StandardCharsets.UTF_8);
        assertRejected(flow,app,valid+" /* "+FILE_META+" */","Trailing comment");
        String nesting="[".repeat(40)+"0"+"]".repeat(40);
        assertRejected(flow,app,valid.substring(0,valid.length()-1)+",\"extra\":"+nesting+"}","Deep document");
        JSONObject doc=new JSONObject(valid);
        doc.getJSONObject("preferences").put("pgrazor-livefeed",
            new JSONObject().put("filters_v1","{\"extra\":"+nesting+"}"));
        assertRejected(flow,app,doc.toString(),"Deep embedded JSON");
    }

    public static void main(String[] args)throws Exception{
        Application app=new Application();
        SettingsBackup flow=new SettingsBackup(app);flow.show();
        documentBoundaries(flow,app);
        choose(flow,app,(new String(valid(VALUE),StandardCharsets.UTF_8)+" \t\r\n").getBytes(StandardCharsets.UTF_8));
        AlertDialog shown=review();
        require(shown.message.contains("Settings entries: 2")&&shown.message.contains("Map preferences: 1")
            &&shown.message.contains("Favorites: 1"),"Counts not shown");
        for(String privateText:new String[]{LABEL,VALUE,PRIVATE_COORD,FILE_META,"privateId","private-current-id","darkTheme"})
            require(!shown.message.contains(privateText),"Preview leaked a fixture value or key");
        require(Control.exports.get()==0&&Control.imports.get()==0&&AccountProfiles.edits.get()==0,
            "Preview must not snapshot or mutate settings");
        shown.negative.onClick(shown,0);
        await(()->hasText(app.body,"Import cancelled."));
        require(Control.exports.get()==0&&Control.imports.get()==0&&AccountProfiles.edits.get()==0,"Cancel mutated state");

        choose(flow,app,valid(VALUE));
        shown=review();
        shown.cancel.onCancel(shown);
        await(()->hasText(app.body,"Import cancelled."));
        require(Control.exports.get()==0&&Control.imports.get()==0&&AccountProfiles.edits.get()==0,"Back cancellation mutated state");

        choose(flow,app,valid(VALUE));
        shown=review();
        AccountProfiles.current="other-profile";
        shown.positive.onClick(shown,0);
        await(()->hasText(app.body,"settings owner changed"));
        require(Control.exports.get()==0&&Control.imports.get()==0&&AccountProfiles.edits.get()==0,"Wrong-profile import mutated state");

        choose(flow,app,("{\"format\":\""+FILE_META+"\"}").getBytes(StandardCharsets.UTF_8));
        await(()->hasText(app.body,"Cannot review this backup"));
        require(AlertDialog.latest==null&&Control.imports.get()==0&&AccountProfiles.edits.get()==0
            &&!hasText(app.body,FILE_META),"Malformed backup was shown, applied, or echoed");

        String trailing=new String(valid(VALUE),StandardCharsets.UTF_8)+" "+FILE_META;
        choose(flow,app,trailing.getBytes(StandardCharsets.UTF_8));
        await(()->hasText(app.body,"Cannot review this backup"));
        require(AlertDialog.latest==null&&Control.imports.get()==0,"Trailing malformed input reached review");

        for(String key:new String[]{"places","filters_v1","filter_presets_v1"})for(String tail:new String[]{" "+FILE_META," {}", " /* note */",String.valueOf((char)0)}){
            JSONObject doc=new JSONObject(new String(valid(VALUE),StandardCharsets.UTF_8));
            JSONObject prefs=doc.getJSONObject("preferences");
            if(key.equals("places")){
                prefs.getJSONObject("pgrazor-saved-places-v1").put(key,"[]"+tail);
            }else{
                prefs.put("pgrazor-livefeed",new JSONObject().put(key,"{}"+tail));
            }
            choose(flow,app,doc.toString().getBytes(StandardCharsets.UTF_8));
            await(()->AlertDialog.latest!=null||hasText(app.body,"Cannot review this backup"));
            require(AlertDialog.latest==null&&Control.imports.get()==0&&AccountProfiles.edits.get()==0
                &&!hasText(app.body,FILE_META),"Malformed embedded JSON reached review: "+key);
        }

        choose(flow,app,valid(VALUE));
        shown=review();
        app.resolver.supplied=valid("UnreviewedReplacement");
        int reads=app.resolver.opens.get();
        shown.positive.onClick(shown,0);
        await(()->hasText(app.body,"Settings restored."));
        require(app.resolver.opens.get()==reads,"Confirmation reopened the backup URI");
        require(Control.imports.get()==1&&AccountProfiles.edits.get()==2
            &&VALUE.equals(Control.last.getProperty("concealUsernameText")),"Import differs from reviewed snapshot");
        Control.durability=false;
        choose(flow,app,valid(VALUE));
        shown=review();shown.positive.onClick(shown,0);
        await(()->hasText(app.body,"Disk durability isn’t confirmed yet"));
        require(Control.imports.get()==2&&AccountProfiles.edits.get()==4,"Committed-but-unconfirmed path rolled back");
        System.out.println("PASS synthetic settings backup review, cancellation, validation, target drift, one-read confirmation");
    }
}
