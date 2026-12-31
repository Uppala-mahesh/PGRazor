package dev.pgrazor;

import android.app.Activity;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Objects;
import org.json.JSONArray;
import org.json.JSONObject;

/** One foreground hunt. Only a fresh, local encounter ID may own the catch channel. */
final class SmartHunt {
    private static final long POLL_MS=1000, TIMEOUT_MS=360000;
    private static final int LIMIT=4096;
    private static final HashSet<String> tried=new HashSet<>();
    private static volatile boolean running;
    private static volatile String status="";
    private static String profile,name,id;
    private static int mask,caught,checked;
    private static volatile boolean automatic;
    private static boolean throwing,refreshStorage;
    private static long next,started,session,request=1L<<40;
    private static NearbyData.NativeRow target;
    private static Hunt.Inventory previous;

    static boolean running(){return running;}
    static boolean automatic(){return running&&automatic;}
    static String status(){return status;}
    private static void report(String text){
        status=text+"\n"+checked+" checked · "+caught+" caught";
    }
    static String conflict(){
        if(EzDailies.running())return "EZ Button Dailies";
        if(ShundoSniper.active())return "Shiny Sniper";
        if(ShinyScanner.enabled())return "Shiny Scanner";
        if(Control.vgpEnabled())return "Autopilot";
        if(AutoRaid.running())return "Auto-Raid";
        if(AutoRocket.running())return "Auto Rocket";
        if(AutoMax.running())return "Auto Max";
        if(AutoGym.running())return "Auto Gym";
        if(StampRally.running())return "PokéStop Tour";
        return "";
    }
    static synchronized void start(int rules,boolean auto){
        if(!running){
            tried.clear();checked=caught=0;previous=null;
            profile=AccountProfiles.currentId();
        }
        resetTarget();mask=rules;automatic=auto;running=true;
        report(auto?"Looking for local targets":"Monitoring matches");
    }
    private static void resetTarget(){target=null;throwing=false;next=0;}
    static synchronized void stop(){
        running=false;refreshStorage=false;resetTarget();previous=null;tried.clear();status="";
    }
    private static boolean current(){
        return running&&mask==Control.nearbyHunt&&Objects.equals(profile,AccountProfiles.currentId());
    }
    private static boolean within(NearbyData.NativeRow row){
        return Hunt.inRange(row,Control.currentLatitude(),Control.currentLongitude(),System.currentTimeMillis());
    }
    private static boolean storageReady(){
        if(!Hunt.usesStorage(mask))return true;
        Hunt.Inventory bag=PokemonDumpSettings.inventory();
        return bag!=null&&bag!=previous&&!PokemonDumpSettings.snapshotStale();
    }
    static synchronized void tick(Activity activity){
        long now=SystemClock.elapsedRealtime();
        if(!running||now<next)return;
        next=now+POLL_MS;
        if(!current()||!Control.nearbyLive()){stop();return;}
        NearbyFeeds feeds=NearbyFeeds.get(activity);
        if(automatic){
            String busy=conflict();
            if(!busy.isEmpty()||!SniperAccess.signedIn(activity)){
                stop();android.widget.Toast.makeText(activity,"Smart Hunt stopped · "+(busy.isEmpty()?"Sign in again":busy),android.widget.Toast.LENGTH_LONG).show();return;
            }
            if(target!=null&&now-started>TIMEOUT_MS){
                resetTarget();automatic=false;report("No catch response · monitoring only");return;
            }
            if(!Control.automationReady()){resetTarget();report(Control.automationWait());return;}
        }
        NearbyController.View view=feeds.huntView(!automatic||(mask&Hunt.ALERT)!=0);
        if(refreshStorage){
            refreshStorage=false;
            if(Hunt.usesStorage(mask)&&previous==PokemonDumpSettings.inventory())PokemonDumpSettings.scan(activity);
        }
        if(target!=null){
            if(session!=view.session){resetTarget();report("Map changed");}
            return;
        }
        if(!storageReady()){report("Read storage to refresh matches");return;}
        Hunt.Inventory bag=PokemonDumpSettings.inventory();
        boolean stale=PokemonDumpSettings.snapshotStale();
        ArrayList<NearbyItem> matches=new ArrayList<>();
        NearbyData.NativeRow nearest=null;
        double best=Double.POSITIVE_INFINITY;
        for(NearbyItem item:view.items){
            if(!item.isPokemon()||!feeds.huntSpecies(item.dexId()))continue;
            if(Hunt.matches(mask,item,bag,stale))matches.add(item);
            if(!automatic||view.state!=NearbyController.NativeState.READY||item.row==null)continue;
            NearbyData.NativeRow row=item.row.base;
            if(!within(row)||tried.contains(row.encounterId)||!Hunt.candidate(mask,item,bag))continue;
            double distance=NearbyData.distanceMeters(Control.currentLatitude(),Control.currentLongitude(),row.lat,row.lon);
            if(distance<best){best=distance;nearest=row;}
        }
        feeds.notifyMatches(view,matches);
        if(!automatic){report("Monitoring · "+matches.size()+" matches");return;}
        if(Cooldown.remaining()>0){report("Cooldown · "+((Cooldown.remaining()+999)/1000)+"s");return;}
        if(nearest==null){report(view.state==NearbyController.NativeState.READY?"Searching within "+Hunt.RANGE+" m":"Waiting for wild Pokémon");return;}
        if(tried.size()>=LIMIT){automatic=false;report("Session full · monitoring only");return;}
        target=nearest;session=view.session;id=nearest.encounterId;tried.add(id);
        request++;started=now;name=feeds.speciesName(nearest.speciesId);
        report("Checking "+name);
    }
    static synchronized String config(){
        if(target==null||!current()||!Control.automationReady()||!Control.nearby.current(session)
                ||SystemClock.elapsedRealtime()-started>TIMEOUT_MS)return null;
        if(!throwing&&(!within(target)||!storageReady()||Cooldown.remaining()>0)){
            resetTarget();report("Conditions changed · checking again");return null;
        }
        return "S1|"+request+"|"+id+"|"+(throwing?1:0)+"|1|0|0";
    }
    static synchronized boolean publish(JSONObject event){
        if(target==null||event.optLong("request")!=request)return false;
        if(!current())return true;
        String phase=event.optString("phase");
        switch(phase){
            case "shiny":case "keep":
                if(throwing)return true;
                checked++;
                JSONArray iv=event.optJSONArray("iv");
                if(iv==null||iv.length()!=3||event.optBoolean("zorua")||event.optInt("species")!=target.speciesId
                        ||!Hunt.confirmed(mask,target.speciesId,"shiny".equals(phase),iv.optInt(0,-1),iv.optInt(1,-1),iv.optInt(2,-1),PokemonDumpSettings.inventory())
                        ||config()==null||!conflict().isEmpty()){
                    report("Skipped "+name);break;
                }
                throwing=true;report("Catching "+name);return true;
            case "caught":
                if(!throwing)return true;
                caught++;report("Caught "+name);
                if(Hunt.usesStorage(mask)){previous=PokemonDumpSettings.inventory();refreshStorage=true;}
                break;
            case "checked":checked++;report("Skipped "+name);break;
            case "fled":case "missing":report(name+" got away");break;
            case "failed":case "error":
                automatic=false;report("Monitoring only · "+event.optString("message","Catch failed"));break;
            default:return true;
        }
        resetTarget();next=SystemClock.elapsedRealtime()+POLL_MS;
        return true;
    }
}
