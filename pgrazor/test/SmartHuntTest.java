package dev.pgrazor;

import android.os.SystemClock;
import java.util.List;
import org.json.JSONObject;

/** Drives the real controller and hunt through game snapshots and correlated encounter responses. */
public final class SmartHuntTest {
    static long seq;
    static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    static void snapshot(String rows){
        Control.nearby.touch();
        check(Control.nearby.accept("{session:"+Control.nearby.session()+",seq:"+(++seq)+",status:'ready',rows:["+rows+"]}"),"snapshot");
    }
    static void tick(){SystemClock.now+=1100;SmartHunt.tick(null);}
    static void start(int rules,boolean auto){
        SmartHunt.stop();Control.nearbyHunt=Hunt.ACTIVE|rules;SmartHunt.start(Control.nearbyHunt,auto);
    }
    static JSONObject event(long request,String phase)throws Exception{
        return new JSONObject().put("request",request).put("phase",phase).put("species",25)
            .put("iv",new org.json.JSONArray("[15,15,15]"));
    }
    static long request(){
        String config=SmartHunt.config();
        check(config!=null&&config.endsWith("|88|0|1|0|0"),"check exact nearest eligible ID before spending: "+config);
        return Long.parseLong(config.split("[|]")[1]);
    }
    public static void main(String[] args)throws Exception{
        String local="{species:25,id:'88',lat:1.0001,lon:2}";
        start(Hunt.PERFECT,true);
        snapshot("{species:25,lat:1,lon:2},{species:9,id:'99',lat:1,lon:2},{species:25,id:'25',lat:1.01,lon:2},"+
            "{species:25,id:'72',lat:1.0004,lon:2},"+local);
        tick();long req=request();
        check(!SmartHunt.publish(event(req-1,"keep")),"stale response ignored");request();
        SmartHunt.publish(event(req,"shiny").put("iv",new org.json.JSONArray("[15,15,14]")));
        check(SmartHunt.config()==null,"a shiny never bypasses perfect IVs");
        snapshot(local);tick();check(SmartHunt.config()==null,"no repeat after mismatch");
        start(Hunt.SHINY,true);snapshot(local);tick();req=request();
        SmartHunt.publish(event(req,"keep"));check(SmartHunt.config()==null,"ordinary catch blocked");
        start(Hunt.SHINY,true);snapshot(local);tick();req=request();
        SmartHunt.publish(event(req,"shiny"));check(SmartHunt.config().endsWith("|88|1|1|0|0"),"confirmed match throws");
        SmartHunt.publish(event(req,"caught"));SmartHunt.publish(event(req,"caught"));
        check(SmartHunt.status().contains("1 caught"),"one confirmed outcome");
        start(Hunt.MISSING,true);snapshot(local);tick();check(SmartHunt.config()==null,"missing snapshot");
        PokemonDumpSettings.bag=new Hunt.Inventory();PokemonDumpSettings.bag.captured=1;
        tick();req=request();SmartHunt.publish(event(req,"keep"));SmartHunt.publish(event(req,"caught"));
        tick();tick();check(PokemonDumpSettings.scans==1&&SmartHunt.config()==null,"refresh once before reusing storage");
        start(0,true);snapshot(local);Cooldown.wait=5000;tick();check(SmartHunt.config()==null,"cooldown");
        Cooldown.wait=0;tick();req=request();AccountProfiles.id="other";
        check(SmartHunt.config()==null,"profile changed");tick();check(!SmartHunt.running(),"account stop");
        start(0,false);snapshot(local);tick();check(SmartHunt.config()==null,"monitor only");
        start(0,true);snapshot(local);tick();req=request();SmartHunt.stop();
        check(!SmartHunt.publish(event(req,"shiny"))&&SmartHunt.config()==null,"stopped before throw");
        start(0,true);snapshot(local);tick();req=request();Control.ready=false;
        check(SmartHunt.config()==null,"readiness lost");tick();Control.ready=true;
        start(0,true);snapshot(local);SystemClock.now+=NearbyController.NATIVE_FRESH_MS;tick();
        check(SmartHunt.config()==null,"no stale map catch");
        System.out.println("PASS Smart Hunt encounter selection, validation, confirmed catches, stop and recovery");
    }
}
class AccountProfiles {static String id="test";static String currentId(){return id;}}
class Cooldown {static long wait;static long remaining(){return wait;}}
class Control {
    static boolean ready=true;
    static int nearbyHunt;
    static final NearbyController nearby=new NearbyController(new NearbyController.Clock(){
        public long monotonicMs(){return SystemClock.now;}
        public long unixMs(){return System.currentTimeMillis();}
    });
    static double currentLatitude(){return 1;}
    static double currentLongitude(){return 2;}
    static boolean automationReady(){return ready;}
    static boolean nearbyLive(){return true;}
    static boolean vgpEnabled(){return false;}
    static String automationWait(){return "Waiting";}
}
class NearbyFeeds {
    static NearbyFeeds get(Object a){return new NearbyFeeds();}
    NearbyController.View huntView(boolean reports){Control.nearby.touch();return Control.nearby.view(1,2);}
    boolean huntSpecies(int dex){return dex==25;}
    String speciesName(int dex){return "Pikachu";}
    void notifyMatches(NearbyController.View v,List<NearbyItem> items){}
}
class SniperAccess {static boolean signedIn(Object a){return true;}}
class PokemonDumpSettings {
    static Hunt.Inventory inventory(){return bag;}
    static Hunt.Inventory bag;static int scans;
    static void scan(Object a){scans++;}
    static boolean snapshotStale(){return false;}
}
class ShundoSniper {static boolean active(){return false;}}
class ShinyScanner {static boolean enabled(){return false;}}
class AutoRaid {static boolean running(){return false;}}
class AutoRocket extends AutoRaid {}
class EzDailies extends AutoRaid {}
class AutoGym extends AutoRaid {}
class AutoMax extends AutoRaid {}
class StampRally extends AutoRaid {}
