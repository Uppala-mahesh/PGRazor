package dev.pgrazor;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.widget.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** User-selected, bounded backups. Never enumerates account or game storage. */
final class SettingsBackup {
    private static final int EXPORT=71, IMPORT=72, LIMIT=512*1024;
    private static final String[] SCOPES={"pgrazor-map","pgrazor-overlays","pgrazor-saved-places-v1","pgrazor-livefeed"};
    private static final String[][] KEYS={{"Stops","Gyms","Raids"},{"cooldown.fx","cooldown.fy","vgp.fx","vgp.fy","transfer.fx","transfer.fy","gym-feed.fx","gym-feed.fy","local-time.fx","local-time.fy","nearby.fx","nearby.fy"},{"places"},{"category","radius","minIv","myShinies","filters_v1","filter_presets_v1","nearbyShow","nearbyMinIv","nearbyOverlay","nearbyOverlayAlpha","nearbyOverlayTap","nearbyOverlayW2","nearbyOverlayH2"}};
    private final Activity activity;
    private TextView status;
    private Button export,restore,back;
    private boolean busy;
    private android.app.AlertDialog dialog;
    SettingsBackup(Activity activity){this.activity=activity;}
    void show(){
        LinearLayout root=new LinearLayout(activity);root.setOrientation(LinearLayout.VERTICAL);
        int p=MapTheme.dp(activity,20);root.setPadding(p,p*3,p,p*2);
        TextView title=new TextView(activity);title.setText("Settings backup");title.setTextSize(22);root.addView(title);
        TextView detail=new TextView(activity);detail.setText("Save a backup outside the app to keep settings through reinstalls. Includes favorites and their coordinates. Login tokens, current location, cooldown history and active routes are excluded.\n\nImport replaces the included settings and favorites. VGP stays off.");detail.setPadding(0,p,0,p);root.addView(detail);
        export=new Button(activity);export.setText("Export settings");root.addView(export);
        restore=new Button(activity);restore.setText("Import settings");root.addView(restore);
        status=new TextView(activity);status.setPadding(0,p,0,p);root.addView(status);
        back=new Button(activity);back.setText("Back to game");back.setOnClickListener(v->{if(dialog!=null)dialog.dismiss();else activity.finish();});root.addView(back);
        export.setOnClickListener(v->pick(EXPORT));restore.setOnClickListener(v->pick(IMPORT));
        ScrollView scroll=new ScrollView(activity);scroll.addView(root);MapTheme.style(scroll);
        if(PgAssets.rooted()){
            detail.append("\n\nRoot uses a fixed file in the game's external files folder. Copy it elsewhere before uninstalling the game; to import, place your backup at this path:\n"+rootedFile());
            dialog=new android.app.AlertDialog.Builder(MapTheme.wrap(activity)).setView(scroll).create();
            dialog.setCancelable(false);dialog.show();
        }else activity.setContentView(scroll);
    }
    private File rootedFile(){File dir=activity.getExternalFilesDir(null);return dir==null?null:new File(dir,"PGRazor-settings.json");}
    private void pick(int code){
        if(PgAssets.rooted()){
            File file=rootedFile();
            if(file==null){status.setText("External storage is unavailable.");return;}
            if(code==IMPORT)result(code,Activity.RESULT_OK,new Intent().setData(Uri.fromFile(file)));
            else new android.app.AlertDialog.Builder(MapTheme.wrap(activity))
                .setMessage("Replace the settings backup at "+file+"?")
                .setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,w)->result(code,Activity.RESULT_OK,new Intent().setData(Uri.fromFile(file)))).show();
            return;
        }
        Intent i=new Intent(code==EXPORT?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json");
        if(code==EXPORT)i.putExtra(Intent.EXTRA_TITLE,"PGRazor-settings.json");
        try{activity.startActivityForResult(i,code);}catch(android.content.ActivityNotFoundException e){status.setText("No file picker is available.");}
    }
    void result(int request,int result,Intent data){
        if((request!=EXPORT&&request!=IMPORT)||result!=Activity.RESULT_OK||data==null||data.getData()==null)return;
        if(busy)return;busy=true;
        Uri uri=data.getData();export.setEnabled(false);restore.setEnabled(false);back.setEnabled(false);
        status.setText(request==EXPORT?"Saving backup...":"Reading backup for review...");
        ImportTarget target=request==IMPORT?new ImportTarget():null;
        new Thread(()->{
            try{
                if(request==IMPORT){
                    ImportReview review;
                    try(InputStream in=activity.getContentResolver().openInputStream(uri)){
                        review=ImportReview.read(in);
                    }
                    activity.runOnUiThread(()->showReview(review,target));
                    return;
                }
                byte[] bytes=snapshot(activity).toString(2).getBytes(StandardCharsets.UTF_8);
                if(bytes.length>LIMIT)throw new IOException("Backup is too large");
                try(OutputStream out=activity.getContentResolver().openOutputStream(uri,"wt")){
                    if(out==null)throw new IOException("Cannot open destination");out.write(bytes);
                }
                finish("Settings exported.");
            }catch(SettingsWriter.CommittedButUnconfirmed pending){
                finish("Backup not completed. Existing settings are visible, but disk durability is unconfirmed. Please retry.");
            }catch(Exception invalid){
                // Malformed files/providers can put account information in exception messages.
                finish(request==IMPORT?"Cannot review this backup. Choose a valid settings backup under 512 KB.":
                       "Backup failed. Check the destination and try again.");
            }
        },"pgrazor-settings-backup").start();
    }
    private void finish(String message){
        activity.runOnUiThread(()->{
            busy=false;if(activity.isFinishing()||activity.isDestroyed())return;
            status.setText(message);export.setEnabled(true);restore.setEnabled(true);back.setEnabled(true);
        });
    }
    private void showReview(ImportReview review,ImportTarget target){
        if(activity.isFinishing()||activity.isDestroyed()){busy=false;return;}
        if(!target.unchanged()){finish("The active profile or settings owner changed. Choose the backup again.");return;}
        status.setText("Review this backup before importing.");
        Runnable cancel=()->finish("Import cancelled. No settings changed.");
        new android.app.AlertDialog.Builder(MapTheme.wrap(activity))
            .setTitle("Review settings import").setMessage(review.summary)
            .setNegativeButton("Cancel",(d,w)->cancel.run()).setOnCancelListener(d->cancel.run())
            .setPositiveButton("Import",(d,w)->{
                if(!target.unchanged()){finish("The active profile or settings owner changed. Choose the backup again.");return;}
                status.setText("Restoring backup...");
                new Thread(()->{
                    try{
                        boolean durable=restore(activity,review.document,target);
                        finish(durable?"Settings restored. Return to the game to use them. VGP is off.":
                               "Settings restored and in use. Disk durability isn’t confirmed yet; a later save will retry.");
                    }catch(ImportTargetChanged changed){
                        finish("The active profile or settings owner changed. Choose the backup again.");
                    }catch(SettingsWriter.CommittedButUnconfirmed pending){
                        finish("Backup not completed. Existing settings are visible, but disk durability is unconfirmed. Please retry.");
                    }catch(Exception error){finish("Import failed. Check the backup and available storage.");}
                },"pgrazor-settings-import").start();
            }).show();
    }
    private static final class ImportTargetChanged extends IOException {}
    private static final class ImportTarget {
        private final AccountProfileStore store=AccountProfiles.store();
        private final String account=AccountProfiles.currentId(), main=AccountProfiles.mainId();
        private final boolean shared=AccountProfiles.globalSettings();
        boolean unchanged(){
            return store==AccountProfiles.store()&&Objects.equals(account,AccountProfiles.currentId())
                &&Objects.equals(main,AccountProfiles.mainId())&&shared==AccountProfiles.globalSettings();
        }
        void verify()throws IOException{if(!unchanged())throw new ImportTargetChanged();}
    }
    private static final class ImportReview {
        private final JSONObject document;
        private final String summary;
        ImportReview(JSONObject document,String summary){this.document=document;this.summary=summary;}
        static ImportReview read(InputStream in)throws IOException,JSONException{
            if(in==null)throw new IOException("Cannot open backup");
            ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int n;
            while((n=in.read(buffer))!=-1){
                if(out.size()+n>LIMIT)throw new IOException("Backup is too large");
                out.write(buffer,0,n);
            }
            String data=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(out.toByteArray())).toString();
            if(data.indexOf('\0')>=0)throw new JSONException("Invalid backup");
            JSONTokener tokens=new JSONTokener(data);
            Object parsed=tokens.nextValue();
            if(!(parsed instanceof JSONObject)||tokens.nextClean()!=0)throw new JSONException("Invalid backup");
            JSONObject document=(JSONObject)parsed;
            SettingsBackupRules.validate(document);
            JSONObject prefs=document.getJSONObject("preferences");
            StringBuilder summary=new StringBuilder("Settings entries: ").append(document.getJSONObject("settings").length())
                .append("\nMovement speed setting: included");
            String[] labels={"Map preferences","Overlay preferences","Favorites","Feed preferences"};
            for(int i=0;i<SCOPES.length;i++)if(prefs.has(SCOPES[i])){
                JSONObject group=prefs.getJSONObject(SCOPES[i]);int count=0;
                if(AccountProfiles.FAVORITES_SCOPE.equals(SCOPES[i])){
                    if(group.has("places"))count=new JSONArray(group.getString("places")).length();
                }else for(String key:KEYS[i])if(group.has(key))count++;
                summary.append("\n").append(labels[i]).append(": ").append(count);
            }
            summary.append("\n\nIncluded groups replace their existing values, even when empty. VGP stays off. Account names and saved values are not shown.");
            return new ImportReview(document,summary.toString());
        }
    }
    boolean isBusy(){return busy;}
    private static synchronized JSONObject snapshot(Context context)throws Exception{
        JSONObject result=new JSONObject();result.put("format","PGRazor settings");result.put("version",1);result.put("speedKmh",Control.engine.speedKmh);
        JSONObject settings=new JSONObject();Properties p=Control.exportSettings();
        for(String key:SettingsBackupRules.SETTINGS)if(p.containsKey(key))settings.put(key,p.getProperty(key));result.put("settings",settings);
        JSONObject prefs=new JSONObject();for(int i=0;i<SCOPES.length;i++){
            Map<String,?> all=AccountProfiles.preferences(context,SCOPES[i]).getAll();JSONObject group=new JSONObject();
            for(String key:KEYS[i])if(all.containsKey(key))group.put(key,all.get(key));prefs.put(SCOPES[i],group);
        }result.put("preferences",prefs);SettingsBackupRules.validate(result);return result;
    }
    private static void writeGroup(Context c,String scope,JSONObject data,String[] keys)throws Exception{
        SharedPreferences.Editor edit=AccountProfiles.preferences(c,scope).edit();for(String key:keys)edit.remove(key);
        for(String key:keys)if(data.has(key)){
            Object value=data.get(key);
            if(value instanceof Boolean)edit.putBoolean(key,(Boolean)value);
            else if(value instanceof Number){if(scope.equals("pgrazor-overlays"))edit.putFloat(key,((Number)value).floatValue());else edit.putInt(key,((Number)value).intValue());}
            else edit.putString(key,(String)value);
        }if(!edit.commit())throw new IOException("Could not save settings");
    }
    private static synchronized boolean restore(Context context,JSONObject document,ImportTarget target)throws Exception{
        target.verify();
        JSONObject previous=snapshot(context),prefs=document.getJSONObject("preferences");
        Properties props=new Properties();JSONObject settings=document.getJSONObject("settings");for(String key:SettingsBackupRules.SETTINGS)if(settings.has(key))props.setProperty(key,settings.getString(key));
        target.verify();
        try{
            for(int i=0;i<SCOPES.length;i++)if(prefs.has(SCOPES[i]))writeGroup(context,SCOPES[i],prefs.getJSONObject(SCOPES[i]),KEYS[i]);
            return Control.importSettings((android.app.Application)context.getApplicationContext(),props,document.getDouble("speedKmh"));
        }catch(Exception error){
            JSONObject old=previous.getJSONObject("preferences");for(int i=0;i<SCOPES.length;i++)try{writeGroup(context,SCOPES[i],old.getJSONObject(SCOPES[i]),KEYS[i]);}catch(Exception rollback){error.addSuppressed(rollback);}
            throw error;
        }
    }
}
