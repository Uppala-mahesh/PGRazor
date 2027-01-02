package dev.pgrazor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;
import static dev.pgrazor.DefenderPanel.*;

final class PartyDirectory {
    private static final ExecutorService worker=Executors.newSingleThreadExecutor();
    private static final long REFRESH=30000;
    private final Activity activity;
    private final Context ui;
    private final String owner=AccountProfiles.currentId();
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Handler expiry=new Handler(Looper.getMainLooper());
    private final LinearLayout rows;
    private final TextView status;
    private final EditText entry;
    private final AlertDialog dialog;
    private volatile boolean closed;
    private boolean busy;
    private long next;
    static void show(Activity activity){
        if(PartyFinder.running()){PartyFinder.show(activity);return;}
        new PartyDirectory(activity).open();
    }
    private PartyDirectory(Activity a){
        activity=a;ui=Theme.wrap(a);
        LinearLayout body=column(ui);
        int pad=Theme.dp(ui,16);body.setPadding(pad,pad,pad,pad);
        text(body).setText("Host a party in Social, then enter its code. Players must be near the host in game. Listings are unverified.");
        entry=new EditText(ui);entry.setSingleLine(true);entry.setHint("Party code · 9 digits");
        entry.setInputType(InputType.TYPE_CLASS_NUMBER);
        entry.setFilters(new InputFilter[]{new InputFilter.LengthFilter(16)});
        entry.setSaveEnabled(false);body.addView(entry);
        button(body,"Share code and game location",this::review);
        button(body,"Remove my listing",()->request("remove",null));
        button(body,"Open invite from clipboard",this::paste);
        button(body,"Wi-Fi finder · anonymous groups",()->{dialogClose();PartyFinder.show(activity);});
        status=text(body);
        button(body,"Refresh parties",()->request("list",null));
        rows=column(ui);body.addView(rows);
        dialog=Theme.builder(ui).setTitle("Party Play").setView(Theme.scrollable(body))
            .setNegativeButton("Close",null).create();
        dialog.setOnShowListener(d->{Theme.style(body);Theme.chrome(dialog);});
    }
    private void dialogClose(){dialog.dismiss();}
    private boolean current(){return !closed&&owner!=null&&owner.equals(AccountProfiles.currentId())&&AccountProfiles.verified();}
    private void open(){
        DialogLifecycle.bind(activity,dialog,()->{closed=true;handler.removeCallbacksAndMessages(null);expiry.removeCallbacksAndMessages(null);});
        dialog.show();
        handler.post(new Runnable(){
            public void run(){
                if(!current()){dialog.dismiss();return;}
                if(!busy&&SystemClock.elapsedRealtime()>=next)request("list",null);
                handler.postDelayed(this,1000);
            }
        });
    }
    private void paste(){
        if(!current())return;
        PartyInvite invite=null;
        try{
            ClipboardManager clipboard=(ClipboardManager)activity.getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData data=clipboard.getPrimaryClip();
            if(data!=null&&data.getItemCount()==1&&data.getItemAt(0).getText()!=null)
                invite=PartyInvite.parse(data.getItemAt(0).getText().toString());
        }catch(RuntimeException ignored){}
        if(invite==null){toast("Copy a full PGRazor Party Play invite first.");return;}
        PartyInvite host=invite;
        AlertDialog review=Theme.builder(ui).setTitle("Open shared invite?")
            .setMessage(host.label()+"\n\nAnyone can send an invite. The code may have expired. This replaces your clipboard with the code and opens the map.")
            .setNegativeButton("Cancel",null).setPositiveButton("Open map",(v,w)->openHost(host)).create();
        DialogLifecycle.bind(activity,review,null);review.show();Theme.chrome(review);
    }
    private void openHost(PartyInvite invite){
        if(!current())return;
        ClipboardManager clipboard=(ClipboardManager)activity.getSystemService(Context.CLIPBOARD_SERVICE);
        try{clipboard.setPrimaryClip(ClipData.newPlainText("Party code",invite.code));}
        catch(RuntimeException e){toast("Could not copy the code");return;}
        dialog.dismiss();
        WorldMapDialog.showPin(activity,invite.lat,invite.lon,"Party Play host");
    }
    private void review(){
        if(!current()||!Control.desiredEnabled()||!Control.nearbyLive()||!Control.motionAllowed()){
            toast("Enable location controls and wait for the game map.");return;
        }
        final PartyInvite invite;
        try{invite=new PartyInvite(entry.getText().toString(),Control.currentLatitude(),Control.currentLongitude());}
        catch(IllegalArgumentException e){entry.setError(e.getMessage());return;}
        AlertDialog d=Theme.builder(ui).setTitle("Share this invite?")
            .setMessage(invite.label()+"\n\nPublish to all signed-in PGRazor Live members for five minutes. This replaces your previous listing. The location stays fixed. Remove it when full.\n\nShare via another app sends the same code and coordinates to recipients you choose. Those messages do not expire automatically.")
            .setNegativeButton("Cancel",null)
            .setNeutralButton("Share via…",(v,w)->{
                if(!current())return;
                Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,invite.message());
                try{activity.startActivity(Intent.createChooser(send,"Share Party Play invite"));}
                catch(RuntimeException e){toast("No sharing app available");}
            })
            .setPositiveButton("Publish",(v,w)->{
                if(!current()||!Control.desiredEnabled()||!Control.nearbyLive()
                    ||invite.lat!=Control.currentLatitude()||invite.lon!=Control.currentLongitude()){
                    toast("Location changed. Review the invite again.");return;
                }
                request("publish",invite);
            }).create();
        DialogLifecycle.bind(activity,d,null);d.show();Theme.chrome(d);
    }
    private void toast(String value){Toast.makeText(activity,value,Toast.LENGTH_LONG).show();}
    private void request(String action,PartyInvite invite){
        if(!current())return;
        if(busy){toast("Wait for the current request to finish");return;}
        next=SystemClock.elapsedRealtime()+REFRESH;
        if(!SniperAccess.signedIn(activity)){
            rows.removeAllViews();status.setText("Sign in to Discord to use the Live directory.");
            button(rows,"Discord sign-in",()->SniperAccess.signIn(activity));return;
        }
        busy=true;
        status.setText("list".equals(action)?"Refreshing parties…":"Updating your listing…");
        long start=SystemClock.elapsedRealtime();
        worker.execute(()->{
            try{
                if(!current())return;
                JSONObject body=new JSONObject();
                if(invite!=null)body.put("code",invite.code).put("lat",invite.lat).put("lon",invite.lon);
                JSONObject response=new JSONObject(SniperAccess.call(activity.getApplicationContext(),"/v1/parties/"+action,body.toString()));
                JSONArray list=response.getJSONArray("parties");
                if(!response.getBoolean("ok")||list.length()>100)throw new IllegalArgumentException();
                handler.post(()->{
                    if(!current())return;
                    busy=false;
                    if(invite!=null)entry.setText("");
                    render(list,start);
                    if(!"list".equals(action))toast(invite==null?"Listing removed":"Published for five minutes");
                });
            }catch(Exception e){
                handler.post(()->{
                    if(!current())return;
                    busy=false;rows.removeAllViews();
                    boolean missing=e instanceof SniperAccess.Status&&((SniperAccess.Status)e).code==404;
                    if(missing)next=Long.MAX_VALUE;
                    status.setText(missing?"Party directory unavailable on Live. Use Share via… instead.":
                        "list".equals(action)?"Could not refresh parties. Check sign-in and connection.":
                        "Update unconfirmed. Refresh to check your listing.");
                });
            }
        });
    }
    private void render(JSONArray list,long start){
        expiry.removeCallbacksAndMessages(null);rows.removeAllViews();
        for(int i=0;i<list.length();i++){
            JSONObject o=list.optJSONObject(i);
            if(o==null)continue;
            long remaining=o.optLong("remaining",0);
            if(remaining<=0||remaining>PartyInvite.LIFE)continue;
            long expires=start+remaining;
            if(expires<=SystemClock.elapsedRealtime())continue;
            PartyInvite invite;
            try{invite=new PartyInvite(o.optString("code",""),o.optDouble("lat"),o.optDouble("lon"));}
            catch(IllegalArgumentException invalid){continue;}
            LinearLayout row=column(ui);rows.addView(row);
            text(row).setText((o.optBoolean("mine")?"Your party · ":"")+invite.label());
            button(row,"Copy code and open host on map",()->{
                if(!current()||!SniperAccess.signedIn(activity)||SystemClock.elapsedRealtime()>=expires){
                    toast("Refresh to check this listing");return;
                }
                openHost(invite);
            });
            Theme.style(row);
            expiry.postDelayed(()->rows.removeView(row),expires-SystemClock.elapsedRealtime());
        }
        status.setText(rows.getChildCount()==0?"No active listings":"Latest parties · refreshes every 30 seconds");
    }
}
