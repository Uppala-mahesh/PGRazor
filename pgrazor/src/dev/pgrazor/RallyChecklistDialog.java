package dev.pgrazor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.net.Uri;
import android.util.AtomicFile;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;

/** A per-profile checklist with no connection to the live rally or route stores. */
final class RallyChecklistDialog {
    private static final String FILE="rally-checklist-v1.txt";
    private static final Object LOCK=new Object();
    private final Activity activity;
    private final Context ui;
    private final AccountProfileStore profiles;
    private final String profile;
    private final AtomicFile file;
    private RallyChecklist checklist;
    private LinearLayout rows;
    private TextView summary;
    private AlertDialog window;

    static void show(Activity activity){
        AccountProfileStore store=AccountProfiles.store();
        String id=AccountProfiles.currentId();
        if(store==null||id==null){
            Toast.makeText(activity,"No local profile is available.",Toast.LENGTH_SHORT).show();
            return;
        }
        try{new RallyChecklistDialog(activity,store,id).open();}
        catch(IOException error){Toast.makeText(activity,"Could not read the checklist. Nothing was overwritten.",Toast.LENGTH_LONG).show();}
    }
    private RallyChecklistDialog(Activity activity,AccountProfileStore profiles,String profile)throws IOException{
        this.activity=activity;this.ui=MapTheme.wrap(activity);this.profiles=profiles;this.profile=profile;
        file=new AtomicFile(profiles.dataFile(profile,FILE));
        synchronized(LOCK){checklist=read();}
    }
    private boolean current(){
        return !activity.isFinishing()&&!activity.isDestroyed()
            &&profiles==AccountProfiles.store()&&profile.equals(AccountProfiles.currentId());
    }
    private RallyChecklist read()throws IOException{
        try(FileInputStream in=file.openRead()){return RallyChecklist.read(in);}
        catch(FileNotFoundException missing){
            if(!file.getBaseFile().exists())return new RallyChecklist("My rally");
            throw missing;
        }
    }
    private boolean replace(RallyChecklist expected,RallyChecklist next){
        if(!current()){say("Profile changed. Reopen the checklist.");return false;}
        synchronized(LOCK){
            try{
                if(!Arrays.equals(expected.bytes(),read().bytes())){
                    say("The checklist changed. Reopen it and try again.");
                    return false;
                }
                FileOutputStream out=file.startWrite();
                try{
                    out.write(next.bytes());out.getFD().sync();
                    file.finishWrite(out);out=null;
                }finally{if(out!=null)file.failWrite(out);}
                if(!Arrays.equals(next.bytes(),read().bytes()))throw new IOException("Save could not be verified.");
                checklist=next;
            }catch(IOException error){say("Could not verify the saved checklist. Reopen it to check.");return false;}
        }
        return true;
    }
    private void say(String value){Toast.makeText(activity,value,Toast.LENGTH_LONG).show();}
    private LinearLayout column(){LinearLayout view=new LinearLayout(ui);view.setOrientation(LinearLayout.VERTICAL);return view;}
    private Button button(LinearLayout parent,String label,Runnable action){
        Button button=new Button(ui);button.setAllCaps(false);button.setText(label);
        button.setOnClickListener(v->action.run());parent.addView(button);return button;
    }
    private void open(){
        if(!current()||(window!=null&&window.isShowing()))return;
        LinearLayout body=column();
        int padding=MapTheme.dp(activity,16);body.setPadding(padding,padding,padding,padding);
        summary=new TextView(ui);body.addView(summary);
        button(body,"Rename checklist",()->name(false));
        button(body,"Add stop",()->name(true));
        button(body,"Import checklist file",this::importFile);
        button(body,"Export checklist file",this::exportFile);
        rows=column();body.addView(rows);render();
        ScrollView scroll=new ScrollView(ui);scroll.addView(body);
        AlertDialog dialog=new AlertDialog.Builder(ui).setTitle("Rally checklist").setView(scroll)
            .setPositiveButton("Done",null).create();
        dialog.setOnShowListener(d->{MapTheme.fullScreen(dialog);MapTheme.style(body);MapTheme.styleButtons(dialog);});
        DialogLifecycle.bind(activity,dialog,null);
        window=dialog;
        dialog.show();
    }
    private void render(){
        summary.setText(checklist.title+" · "+checklist.completed()+" / "+checklist.stops.size()+" checked"
            +(checklist.stops.isEmpty()?"\nNo stops yet. Add a stop or import a checklist.":""));
        rows.removeAllViews();
        for(int i=0;i<checklist.stops.size();i++){
            final int index=i;
            RallyChecklist.Stop stop=checklist.stops.get(i);
            CheckBox check=new CheckBox(ui);check.setText(stop.name);check.setChecked(stop.done);
            check.setOnClickListener(v->{
                if(replace(checklist,checklist.checked(index,check.isChecked())))
                    summary.setText(checklist.title+" · "+checklist.completed()+" / "+checklist.stops.size()+" checked");
                else check.setChecked(checklist.stops.get(index).done);
            });
            rows.addView(check);
            Button remove=button(rows,"Remove stop",()->new AlertDialog.Builder(ui).setTitle("Remove stop?")
                .setMessage(stop.name).setNegativeButton("Cancel",null)
                .setPositiveButton("Remove",(d,w)->{if(replace(checklist,checklist.remove(index)))render();}).show());
            remove.setContentDescription("Remove stop "+stop.name);
        }
        MapTheme.style(rows);
    }
    private void name(boolean add){
        EditText field=new EditText(ui);field.setSingleLine(true);
        field.setHint(add?"Stop name":"Checklist name");
        if(!add)field.setText(checklist.title);
        AlertDialog edit=new AlertDialog.Builder(ui).setTitle(add?"Add stop":"Rename checklist")
            .setView(field).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();
        edit.setOnShowListener(d->{
            MapTheme.styleButtons(edit);
            edit.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                try{
                    String value=field.getText().toString();
                    RallyChecklist next=add?checklist.add(value):checklist.rename(value);
                    if(replace(checklist,next)){render();edit.dismiss();}
                }catch(IllegalArgumentException|IllegalStateException error){field.setError(error.getMessage());}
            });
        });
        edit.show();
    }
    private void importFile(){
        if(!current())return;
        RallyChecklist before=checklist;
        GpxDocuments.open(activity,new GpxDocuments.Callback(){
            public void onPicked(Uri uri){
                if(!current())return;
                new Thread(()->{
                    try(InputStream in=activity.getContentResolver().openInputStream(uri)){
                        RallyChecklist imported=RallyChecklist.read(in);
                        activity.runOnUiThread(()->review(before,imported));
                    }catch(IOException|RuntimeException error){
                        activity.runOnUiThread(()->{if(current()){say("Could not read that checklist. Nothing was overwritten.");open();}});
                    }
                },"pgrazor-checklist-import").start();
            }
            public void onCancelled(){open();}
        });
    }
    private void review(RallyChecklist before,RallyChecklist next){
        if(!current())return;
        AlertDialog dialog=new AlertDialog.Builder(ui).setTitle("Replace local checklist?")
            .setMessage("Import: "+next.title+"\n"+next.stops.size()+" stops, "+next.completed()+" checked."
                +"\n\nThis replaces “"+before.title+"”. Export it first if you want to keep it.")
            .setNegativeButton("Keep current",(d,w)->open())
            .setPositiveButton("Replace",(d,w)->{
                if(replace(before,next)){
                    if(window!=null&&window.isShowing())render();else open();
                }
            })
            .setOnCancelListener(d->open()).create();
        DialogLifecycle.bind(activity,dialog,null);
        dialog.show();
    }
    private void exportFile(){
        if(!current())return;
        byte[] snapshot=checklist.bytes();
        GpxDocuments.create(activity,"rally-checklist.txt","text/plain",new GpxDocuments.Callback(){
            public void onPicked(Uri uri){
                if(!current())return;
                new Thread(()->{
                    String message;
                    try(OutputStream out=activity.getContentResolver().openOutputStream(uri,"wt")){
                        if(out==null)throw new IOException("No file was opened.");
                        out.write(snapshot);message="Checklist exported.";
                    }catch(IOException|RuntimeException error){message="Could not export the checklist.";}
                    final String result=message;
                    activity.runOnUiThread(()->{if(current()){say(result);open();}});
                },"pgrazor-checklist-export").start();
            }
            public void onCancelled(){open();}
        });
    }
}
