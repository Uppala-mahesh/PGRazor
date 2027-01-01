package dev.pgrazor;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.io.IOException;
import java.net.*;

final class PartyFinder {
    private static final long SESSION_MS=300000;
    private static final String NOTICE="Find other PGRazor players on the same Wi-Fi for up to five minutes, including while minimized in game. Anyone on this network can see your temporary ID and network address. No location, trainer name or party code is sent. The game requires players to be near the host. Use Social → Party Play to create or join the suggested group in game.";
    private final Handler main=new Handler(Looper.getMainLooper());
    private final String owner=AccountProfiles.currentId();
    private final PartyPeers peers=new PartyPeers();
    private volatile boolean closed;
    private AlertDialog dialog;
    private static volatile PartyFinder current;
    private volatile String detail="Starting Wi-Fi discovery…";
    static boolean running(){return current!=null;}
    static String status(){
        PartyFinder f=current;
        return f==null?"":f.detail.split("\n",2)[0];
    }
    static void stop(){
        PartyFinder f=current;
        if(f!=null){f.closed=true;current=null;}
    }
    static void show(Activity activity){
        PartyFinder existing=current;
        PartyFinder finder=existing==null?new PartyFinder():existing;
        if(finder.dialog!=null)return;
        AlertDialog d=new AlertDialog.Builder(MapTheme.wrap(activity)).setTitle("Party Play · Wi-Fi finder")
            .setMessage(existing==null?NOTICE:finder.detail)
            .setNegativeButton(existing==null?"Close":"Stop",null)
            .setPositiveButton(existing==null?"Find players":"Minimize",null).create();
        finder.dialog=d;
        DialogLifecycle.bind(activity,d,()->finder.dialog=null);
        d.show();MapTheme.styleButtons(d);
        d.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{
            if(current==finder)stop();
            d.dismiss();
        });
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            if(existing!=null||finder.closed){d.dismiss();return;}
            if(!finder.active()||current!=null){d.setMessage("Wait for game readiness and reopen the finder.");return;}
            current=finder;
            d.getButton(AlertDialog.BUTTON_POSITIVE).setText("Minimize");
            d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button->d.dismiss());
            d.getButton(AlertDialog.BUTTON_NEGATIVE).setText("Stop");
            d.setMessage(finder.detail);
            new Thread(finder::scan,"PGRazor-party").start();
        });
    }
    private boolean active(){
        return !closed&&AccountProfiles.verified()&&owner.equals(AccountProfiles.currentId())&&Control.nearbyLive();
    }
    private void display(String text){
        detail=text;
        main.post(()->{if(dialog!=null&&dialog.isShowing())dialog.setMessage(text);});
    }
    private void scan(){
        long end=SystemClock.elapsedRealtime()+SESSION_MS,next=0;
        try(DatagramSocket socket=new DatagramSocket(null)){
            InterfaceAddress local=PartyPeers.wifi();
            if(local==null){display("Connect to the same Wi-Fi as other players and reopen the finder.");return;}
            socket.setReuseAddress(true);
            socket.setBroadcast(true);
            socket.bind(new InetSocketAddress(PartyPeers.PORT));
            socket.setSoTimeout(400);
            byte[] beacon=peers.beacon();
            DatagramPacket outgoing=new DatagramPacket(beacon,beacon.length,local.getBroadcast(),PartyPeers.PORT);
            DatagramPacket incoming=new DatagramPacket(new byte[64],64);
            while(active()&&SystemClock.elapsedRealtime()<end){
                long now=SystemClock.elapsedRealtime();
                if(now>=next){
                    if(!local.equals(PartyPeers.wifi())||!active()){display("Network or session changed. Discovery stopped.");return;}
                    socket.send(outgoing);
                    display(peers.status(now)+"\n\n"+NOTICE);
                    next=now+PartyPeers.INTERVAL;
                }
                try{
                    incoming.setLength(64);
                    socket.receive(incoming);
                    if(incoming.getPort()==PartyPeers.PORT&&PartyPeers.sameSubnet(local,incoming.getAddress()))
                        peers.accept(incoming.getData(),incoming.getLength(),SystemClock.elapsedRealtime());
                }catch(SocketTimeoutException idle){}
            }
            display("Discovery ended. Reopen to find players again.");
        }catch(IOException|RuntimeException e){display("Discovery unavailable. Check local network access and Wi-Fi isolation.");}
        finally{main.post(()->{
            if(current==this)stop();
            if(dialog!=null&&dialog.isShowing()){
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setText("Close");
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            }
        });}
    }
}
