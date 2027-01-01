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
    private final SharedPreferences recovery;
    private static final class Checkpoint implements HuntQueue.Recovery {
        private final SharedPreferences prefs;
        Checkpoint(SharedPreferences prefs){this.prefs=prefs;}
        public void clear(){prefs.edit().clear().apply();}
        public void save(HuntQueue plan){
            SharedPreferences.Editor write=prefs.edit().clear().putString("owner",plan.owner)
                .putString("mode",plan.travel.name()).putInt("minutes",plan.minutes).putInt("radius",plan.radius);
            int count=0;
            for(java.util.Map.Entry<String,HuntPreset> entry:plan.remaining().entrySet()){
                write.putString("name"+count,entry.getKey()).putString("stage"+count,entry.getValue().encode());
                count++;
            }
            write.putInt("count",count).apply();
        }
    }
    private final int dailies;
    private final LinkedHashMap<String,HuntPreset> picks=new LinkedHashMap<>();

    HuntQueueDialog(Activity activity,AlertDialog parent,List<AlertDialog> children,String owner,SmartHunt.Travel travel,int dailies){
        this.activity=activity;this.ui=MapTheme.wrap(activity);this.parent=parent;
        this.children=children;this.owner=owner;this.travel=travel;this.dailies=dailies;
        recovery=AccountProfiles.preferences(activity,"pgrazor-queue-recovery");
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
        if(!recovery.contains("count")){chooseNew();return;}
        show(new AlertDialog.Builder(ui).setTitle("Interrupted hunt queue")
            .setMessage("Restart the interrupted preset from the beginning, then continue with remaining presets. Prior completed stages are skipped. Run counts, timers and search origin reset. Previously attempted targets can repeat. Review travel and follow-up tasks before starting.")
            .setPositiveButton("Review restart",(d,w)->restart())
            .setNegativeButton("Cancel",null)
            .setNeutralButton("Discard",(d,w)->{if(valid()){new Checkpoint(recovery).clear();chooseNew();}}).create());
    }
    private void restart(){
        if(!valid())return;
        try{
            int count=recovery.getInt("count",0);
            if(count<1||count>HuntPreset.MAX_COUNT||!owner.equals(recovery.getString("owner",null)))throw new IllegalArgumentException();
            picks.clear();
            for(int i=0;i<count;i++){
                String name=recovery.getString("name"+i,null);
                if(!HuntPreset.validName(name)||picks.put(name,HuntPreset.decode(recovery.getString("stage"+i,null)))!=null)
                    throw new IllegalArgumentException();
            }
            int minutes=recovery.getInt("minutes",0),radius=recovery.getInt("radius",-1);
            if(minutes<1||minutes>Hunt.MAX_DUST_MINUTES/count||radius<0||radius>HuntGoal.MAX_RADIUS)throw new IllegalArgumentException();
            review(null,SmartHunt.Travel.valueOf(recovery.getString("mode","")),minutes,radius);
        }catch(IllegalArgumentException|ClassCastException e){message("Checkpoint unavailable. Discard it to create a new queue.");}
    }
    private void chooseNew(){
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
            review(picker,travel,0,0);
        });
    }
    private void review(AlertDialog picker,SmartHunt.Travel fallback,int savedMinutes,int savedRadius){
        int[] levels=null;
        for(HuntPreset p:picks.values())if(p.options!=null&&p.options.collector){
            try{
                for(MedalCatalog.Medal m:MedalCatalog.load(activity).medals)
                    if(m.exact()&&"caught".equals(m.metric)){levels=m.tiers;break;}
            }catch(Exception error){message("Collector thresholds unavailable.");return;}
            break;
        }
        final int[] tiers=levels;
        HuntQueue preview;
        try{preview=new HuntQueue(owner,picks,1,0,fallback,dailies,tiers);}
        catch(IllegalArgumentException e){message(e.getMessage());return;}
        LinearLayout body=new LinearLayout(ui);body.setOrientation(LinearLayout.VERTICAL);
        int pad=Theme.dp(ui,18);body.setPadding(pad,pad,pad,pad);
        body.addView(SettingsUi.caption(ui,preview.review()));
        boolean feed=preview.uses(SmartHunt.Travel.FEED);
        boolean regional=preview.uses(SmartHunt.Travel.WALK)||preview.uses(SmartHunt.Travel.MIXED)||preview.uses(SmartHunt.Travel.TELEPORT);
        body.addView(SettingsUi.caption(ui,"Automatic catches may use balls and berries."+
            (feed?" Feed stages use coordinate lookups. Radius searches send your starting location.":"")+
            (regional?" Regional feeds receive your map location.":"")+
            " Each preset uses the movement shown above. The smaller of the preset and queue limits applies. Only the current follow-up selection applies after the final stage. Stop cancels the queue."));
        EditText time=field(body,"Minutes per preset (required)");
        EditText radius=field(body,feed?"Radius in metres (blank or 0 = worldwide)":"Radius from start in metres (blank = "+HuntGoal.MAX_RADIUS+")");
        if(savedMinutes>0)time.setText(String.valueOf(savedMinutes));
        if(savedRadius>0)radius.setText(String.valueOf(savedRadius));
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
            if(feed&&!LiveFeedSession.pogoCoordinates(activity).signedIn()){
                message("Sign in to PoGoCoordinates, then return to start.");PogoFeedDialog.show(activity);return;
            }
            if(preview.moves()){
                String block=SmartHunt.travelBlock();
                if(!block.isEmpty()){message(block);return;}
                if((preview.uses(SmartHunt.Travel.WALK)||preview.uses(SmartHunt.Travel.MIXED))&&Control.engine.speedKmh<=0){message("Set a walking speed first.");return;}
            }
            try{
                String distance=radius.getText().toString().trim();
                HuntQueue plan=new HuntQueue(owner,picks,Integer.parseInt(time.getText().toString().trim()),
                    distance.isEmpty()?0:Integer.parseInt(distance),fallback,dailies,tiers);
                if(!SmartHunt.startQueue(plan)){message("Hunt unavailable. Reopen Smart Hunt.");return;}
                if(SmartHunt.activeQueue()==plan)plan.track(new Checkpoint(recovery));
                confirm.dismiss();if(picker!=null)picker.dismiss();parent.dismiss();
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
