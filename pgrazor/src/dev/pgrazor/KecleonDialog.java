package dev.pgrazor;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.Toast;

final class KecleonDialog {
    static void show(Activity activity){
        if(activity.isFinishing()||activity.isDestroyed())return;
        NearbyFeeds feeds=NearbyFeeds.get(activity);
        AlertDialog.Builder builder=Theme.builder(Theme.wrap(activity)).setTitle("Kecleon").setNegativeButton("Close",null);
        if(SmartHunt.huntingStops()){
            builder.setMessage(SmartHunt.status()).setPositiveButton("Stop",(d,w)->{
                if(SmartHunt.huntingStops())SmartHunt.stop();
            }).setNeutralButton("Details",(d,w)->showDetails(activity));
            if(SmartHunt.atStop())builder.setNegativeButton("Skip stop",(d,w)->SmartHunt.skipStop());
            else builder.setNegativeButton("Close",null);
        }else if(SmartHunt.running()){
            builder.setMessage("Stop Smart Hunt before starting Kecleon.");
        }else if(!SniperAccess.signedIn(activity)){
            builder.setMessage(SniperAccess.NEEDS_SIGN_IN).setPositiveButton("Sign in",(d,w)->SniperAccess.signIn(activity));
        }else{
            boolean live=feeds.kecleonReady();
            String[] options=live?new String[]{"Stay here","Walk","Teleport","Walk up to 300 m, teleport farther"}:new String[]{"Stay here"};
            SmartHunt.Travel[] modes=SmartHunt.Travel.values();
            builder.setTitle("Kecleon · choose travel").setSingleChoiceItems(options,0,null)
                .setPositiveButton("Continue",(d,w)->{
                    int index=((AlertDialog)d).getListView().getCheckedItemPosition();
                    if(index>=0&&index<options.length)confirm(activity,modes[index]);
                });
            if(!live)builder.setNeutralButton("LivePokeMap sign-in",(d,w)->LiveFeedDialog.show(activity));
        }
        display(activity,builder);
    }
    private static void showDetails(Activity activity){
        if(activity.isFinishing()||activity.isDestroyed())return;
        AlertDialog.Builder builder=Theme.builder(Theme.wrap(activity)).setTitle("Kecleon details")
            .setMessage(SmartHunt.details()).setNegativeButton("Close",null);
        if(SmartHunt.atStop())builder.setPositiveButton("Skip stop",(d,w)->SmartHunt.skipStop());
        display(activity,builder);
    }
    private static void confirm(Activity activity,SmartHunt.Travel mode){
        boolean travel=mode!=SmartHunt.Travel.LOCAL;
        String info=travel?"Nearby feeds receive your map location. Visit reported stops within 2 km of your start. Each stop waits up to 45 seconds.":"Stay here and catch loaded Kecleon within "+Hunt.RANGE+" m.";
        display(activity,Theme.builder(Theme.wrap(activity)).setTitle("Start Kecleon?")
            .setMessage(info+"\n\nOpen the PokéStop, tap Kecleon until it jumps off, then return to the map. No spin needed. Catching can use balls and berries.")
            .setNegativeButton("Cancel",null).setPositiveButton("Start",(d,w)->{
                String busy=SmartHunt.conflict();
                String error=SmartHunt.running()?"Stop the current hunt first.":!busy.isEmpty()?"Stop "+busy+" first.":
                    !SniperAccess.signedIn(activity)?"Sign in again.":!Control.automationReady()?"Wait for game readiness.":
                    travel&&!NearbyFeeds.get(activity).kecleonReady()?"Sign in to LivePokeMap.":
                    mode==SmartHunt.Travel.WALK&&Control.engine.speedKmh<=0?"Set a walking speed first.":
                    travel?SmartHunt.travelBlock():"";
                if(error.isEmpty())SmartHunt.startStops(mode);
                else Toast.makeText(activity,error,Toast.LENGTH_LONG).show();
            }));
    }
    private static void display(Activity activity,AlertDialog.Builder builder){
        AlertDialog dialog=builder.create();
        DialogLifecycle.bind(activity,dialog,()->{});
        dialog.show();Theme.chrome(dialog);
    }
}
