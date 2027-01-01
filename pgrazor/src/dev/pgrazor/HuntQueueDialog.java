package dev.pgrazor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/** Explicit review of the whole run. No saved permission to move or use items. */
final class HuntQueueDialog {
    private final Activity activity;
    private final Context ui;
    private final AlertDialog parent;
    private final List<AlertDialog> children;
    private final String owner;
    private final SmartHunt.Travel travel;
    private final int dailies;
    private final LinkedHashMap<String,HuntPreset> picks=new LinkedHashMap<>();

    HuntQueueDialog(Activity activity,AlertDialog parent,List<AlertDialog> children,String owner,SmartHunt.Travel travel,int dailies){
        this.activity=activity;this.ui=MapTheme.wrap(activity);this.parent=parent;
        this.children=children;this.owner=owner;this.travel=travel;this.dailies=dailies;
    }
    private boolean valid(){
        return parent.isShowing()&&!activity.isFinishing()&&!activity.isDestroyed()&&owner!=null&&
            !owner.isEmpty()&&owner.equals(AccountProfiles.currentId())&&!SmartHunt.running();
    }
    private void message(String s){Toast.makeText(activity,s,Toast.LENGTH_LONG).show();}
    private void show(AlertDialog d){
        NearbyDetails.track(children,d);d.show();MapTheme.styleButtons(d);
    }
    static void running(Activity activity){
        HuntQueue current=SmartHunt.activeQueue();
        if(current==null||activity.isFinishing()||activity.isDestroyed())return;
        Context ui=MapTheme.wrap(activity);
        AlertDialog d=new AlertDialog.Builder(ui).setTitle("Automatic hunt queue")
            .setMessage(SmartHunt.queueText()).setNegativeButton("Close",null)
            .setPositiveButton("Stop queue",(dialog,w)->SmartHunt.stopQueue(current)).create();
        android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable update=new Runnable(){
            public void run(){
                if(!d.isShowing())return;
                if(current!=SmartHunt.activeQueue()||!current.owner.equals(AccountProfiles.currentId())){d.dismiss();return;}
                d.setMessage(SmartHunt.queueText());handler.postDelayed(this,1000);
            }
        };
        DialogLifecycle.bind(activity,d,()->handler.removeCallbacks(update));
        d.show();MapTheme.styleButtons(d);handler.post(update);
    }
    void choose(){
        if(!valid())return;
        SharedPreferences store=AccountProfiles.preferences(activity,"pgrazor-hunt-presets");
        ArrayList<String> names=new ArrayList<>(store.getAll().keySet());
        java.util.Collections.sort(names,String.CASE_INSENSITIVE_ORDER);
        if(names.isEmpty()){message("Save targeting rules under Hunt presets first.");return;}
        AlertDialog picker=new AlertDialog.Builder(ui).setTitle("Select presets in run order")
            .setMultiChoiceItems(names.toArray(new String[0]),null,(d,i,on)->{
                String name=names.get(i);
                if(!on){picks.remove(name);return;}
                try{
                    if(!valid()||!HuntPreset.validName(name))throw new IllegalArgumentException();
                    picks.put(name,HuntPreset.decode(store.getString(name,null)));
                }catch(IllegalArgumentException|ClassCastException invalid){
                    ((AlertDialog)d).getListView().setItemChecked(i,false);message("Preset unavailable.");
                }
            }).setPositiveButton("Review",null).setNegativeButton("Cancel",null).create();
        show(picker);
        picker.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(!valid())return;
            if(picks.isEmpty()){message("Select at least one preset.");return;}
            review(picker);
        });
    }
    private void review(AlertDialog picker){
        HuntQueue preview;
        try{preview=new HuntQueue(owner,picks,1,0,travel,dailies);}
        catch(IllegalArgumentException e){message(e.getMessage());return;}
        LinearLayout body=new LinearLayout(ui);body.setOrientation(LinearLayout.VERTICAL);
        int pad=Theme.dp(ui,18);body.setPadding(pad,pad,pad,pad);
        body.addView(SettingsUi.caption(ui,preview.review()));
        boolean feed=travel==SmartHunt.Travel.FEED;
        String movement=feed?"PoGoCoordinates · auto-teleport":travel==SmartHunt.Travel.LOCAL?"Stay here":travel==SmartHunt.Travel.MIXED?
            "Walk up to "+(int)NearbyController.TELEPORT_METERS+" m, otherwise teleport":
            travel==SmartHunt.Travel.WALK?"Walk":"Teleport";
        body.addView(SettingsUi.caption(ui,movement+" · Automatic catches may use balls and berries."+
            (feed?" Uses coordinate lookups. Radius searches send your starting location.":travel==SmartHunt.Travel.LOCAL?"":" Nearby feeds receive your map location.")+
            " Each preset uses its saved rules and limits. Unsaved filters and goals do not apply. A time limit advances to the next preset. Stop cancels the whole queue."));
        EditText time=field(body,"Minutes per preset (required)");
        EditText radius=field(body,feed?"Radius in metres (blank or 0 = worldwide)":"Radius from start in metres (blank = "+HuntGoal.MAX_RADIUS+")");
        if(dailies!=0){
            StringBuilder text=new StringBuilder("After the last preset reaches a goal, skip completed dailies and run");
            for(EzDailies.Step step:EzDailies.AFTER_HUNT)if((dailies&step.bit())!=0)text.append("\n• ").append(step.label);
            body.addView(SettingsUi.caption(ui,text.toString()));
        }
        ScrollView scroll=new ScrollView(ui);scroll.addView(body);
        AlertDialog confirm=new AlertDialog.Builder(ui).setTitle("Review automatic queue").setView(scroll)
            .setNegativeButton("Back",null).setPositiveButton("Start queue",null).create();
        show(confirm);MapTheme.style(body);
        confirm.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(!valid()){message("Account or hunt changed. Reopen Smart Hunt.");return;}
            if(!Control.nearbyLive()||!Control.automationReady()||!SniperAccess.signedIn(activity)){
                message("Sign in and wait for the game map.");return;
            }
            String busy=SmartHunt.conflict();
            if(!busy.isEmpty()){message("Stop "+busy+" first.");return;}
            if(travel!=SmartHunt.Travel.LOCAL){
                String block=SmartHunt.travelBlock();
                if(!block.isEmpty()){message(block);return;}
                if(travel==SmartHunt.Travel.WALK&&Control.engine.speedKmh<=0){message("Set a walking speed first.");return;}
            }
            try{
                String distance=radius.getText().toString().trim();
                HuntQueue plan=new HuntQueue(owner,picks,Integer.parseInt(time.getText().toString().trim()),
                    distance.isEmpty()?0:Integer.parseInt(distance),travel,dailies);
                if(!SmartHunt.startQueue(plan)){message("Hunt unavailable. Reopen Smart Hunt.");return;}
                confirm.dismiss();picker.dismiss();parent.dismiss();
            }catch(NumberFormatException e){message("Enter whole minutes and an optional radius.");}
            catch(IllegalArgumentException e){message(e.getMessage());}
        });
    }
    private EditText field(LinearLayout body,String label){
        body.addView(SettingsUi.caption(ui,label));
        EditText input=new EditText(ui);input.setInputType(InputType.TYPE_CLASS_NUMBER);input.setSingleLine(true);
        input.setContentDescription(label);body.addView(input,-1,-2);return input;
    }
}
