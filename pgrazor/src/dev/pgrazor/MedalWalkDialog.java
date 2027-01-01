package dev.pgrazor;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.SystemClock;
import android.widget.Toast;

final class MedalWalkDialog {
    private static AutoWalkDynamic.Medal displayed;

    static boolean hunting(){return SmartHunt.running()&&SmartHunt.goal().medalRun();}
    static boolean running(){return AutoWalkDynamic.medal()!=null||hunting();}
    static String status(){
        AutoWalkDynamic.Medal m=AutoWalkDynamic.medal();
        if(m==null)return hunting()?SmartHunt.status():"";
        return m.status()+(m.counter==SessionStatsHistory.HATCHED&&Control.autoIncubate()?" · "+Control.incubatorStatus():"");
    }
    static void show(Activity activity){
        AutoWalkDynamic.Medal m=AutoWalkDynamic.medal();
        if(hunting()){HuntDialog.show(activity);return;}
        if(m==null){CollectionIntelligenceDialog.showMedals(activity);return;}
        AlertDialog d=Theme.builder(Theme.wrap(activity)).setTitle("Medal walk")
            .setMessage(status()).setNegativeButton("Close",null)
            .setPositiveButton("Stop walk",(dialog,w)->AutoWalkDynamic.stopMedal(m,"Stopped")).create();
        android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable update=new Runnable(){
            public void run(){
                if(!d.isShowing())return;
                if(m!=AutoWalkDynamic.medal()||!m.owner.equals(AccountProfiles.currentId())){d.dismiss();return;}
                d.setMessage(status());handler.postDelayed(this,1000);
            }
        };
        DialogLifecycle.bind(activity,d,()->handler.removeCallbacks(update));
        d.show();Theme.chrome(d);handler.post(update);
    }
    static String start(String title,int counter,int target){
        if(SmartHunt.running())return "Stop Smart Hunt first";
        String conflict=SmartHunt.conflict();
        if(!conflict.isEmpty())return "Stop "+conflict+" first";
        String block=SmartHunt.travelBlock();
        if(!block.isEmpty())return block;
        if(!Control.automationReady())return "Wait for game readiness";
        if(Control.engine.speedKmh<=0)return "Set a walking speed first";
        if(counter==SessionStatsHistory.STOPS){
            if(!Control.medalSpinReady())return "Check Autopilot readiness and spin limits";
            if(Cooldown.remaining()>0)return "Wait for cooldown before spinning";
        }
        if(counter==SessionStatsHistory.HATCHED&&!Control.incubatorAvailable())return "Wait for incubator support";
        try{
            AutoWalkDynamic.Medal next=new AutoWalkDynamic.Medal(title,counter,target);
            AutoWalkDynamic.startMedal(next);
            displayed=next;
            return "";
        }catch(IllegalArgumentException e){return e.getMessage();}
    }
    static void tick(Activity activity){
        AutoWalkDynamic.Medal m=displayed;
        if(m==null)return;
        if(m==AutoWalkDynamic.medal()){
            long now=SystemClock.elapsedRealtime();
            String conflict=SmartHunt.conflict(Control.medalSpin());
            if(SmartHunt.running()||!conflict.isEmpty()||Control.gameRoutesRunning()||Control.recorder.active())
                AutoWalkDynamic.stopMedal(m,"Another automation started");
            else if(!Control.automationReady()||Control.engine.speedKmh<=0)
                AutoWalkDynamic.stopMedal(m,"Walking unavailable");
            else if(m.counter==SessionStatsHistory.STOPS&&(!Control.medalSpinReady()||Cooldown.remaining()>0))
                AutoWalkDynamic.stopMedal(m,"Spin limit or cooldown");
            else if(m.counter==SessionStatsHistory.HATCHED&&!Control.incubatorAvailable())
                AutoWalkDynamic.stopMedal(m,"Incubator unavailable");
            else AutoWalkDynamic.observe(m,now,SessionStats.freshCounter(m.counter,m.started,now));
        }
        if(m!=AutoWalkDynamic.medal()){
            displayed=null;
            if(m.owner.equals(AccountProfiles.currentId())&&!m.result.isEmpty())
                Toast.makeText(activity,m.result,Toast.LENGTH_LONG).show();
        }
    }
    static void close(){
        AutoWalkDynamic.stopMedal(displayed,"Stopped");
        displayed=null;
    }
}
