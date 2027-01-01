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
    enum Travel { LOCAL, WALK, TELEPORT, MIXED }
    private static final long ARRIVAL_MS=15000, MAP_LOAD_MS=8000, PREVIEW_MS=2000;
    private static final double PIN_METERS=20;
    private static final int KECLEON=352;
    private static final long STOP_WAIT_MS=45000;
    private static final KecleonReasons reasons=new KecleonReasons();
    private static volatile boolean stops;
    static boolean huntingStops(){return running&&stops;}
    static synchronized boolean startStops(Travel mode){
        if(running)return false;
        start(Hunt.ACTIVE,true,mode);
        stops=true;
        report(mode==Travel.LOCAL?"Looking for loaded Kecleon":"Searching for Kecleon stops");
        return true;
    }
    static synchronized boolean atStop(){return huntingStops()&&destination!=null&&destination.fort!=null;}
    static synchronized void skipStop(){
        if(atStop()){
            noteStop(destination,KecleonReasons.Reason.SKIPPED);
            KecleonOutcomeStore.remember(stopIdentity(destination),destination.fort.kecleonUntil,KecleonOutcomes.Outcome.SKIPPED);
            cancelLeg();report("Stop skipped");
        }
    }
    private static volatile Travel travel=Travel.LOCAL;
    private static final HashSet<String> visited=new HashSet<>();
    private static NearbyItem destination;
    private static long movement,departAt;
    private static String pending;
    private static final java.util.BitSet completed=new java.util.BitSet();
    private static int collectionSize;
    static synchronized boolean collecting(){return running&&collectionSize>0;}
    private static long walkToken,arrived;
    private static double originLat,originLon;
    private static String targetStop="",targetStopName="";
    private static long targetStopExpiry;
    static Travel travel(){return running&&automatic?travel:Travel.LOCAL;}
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
    static String overlayStatus(){
        String text=status;
        int line=text.indexOf('\n');
        return line<0?text:text.substring(0,line);
    }
    static synchronized String details(){
        String detail=reasons.detail();
        return status.isEmpty()?detail:status+"\n\n"+detail;
    }
    private static void report(String text){
        status=text+"\n"+checked+" checked · "+caught+" caught"+(collectionSize>0?" · "+completed.cardinality()+"/"+collectionSize+" species":"");
    }
    private static String stopLabel(NearbyItem item){
        if(item==null||item.fort==null)return "Kecleon";
        return item.fort.name==null||item.fort.name.isEmpty()?"the PokéStop":item.fort.name;
    }
    private static void noteStop(NearbyItem item,KecleonReasons.Reason reason){
        if(!stops||reason==null||item==null||item.fort==null||item.fort.type!=NearbyItem.Fort.Type.STOP
                ||item.fort.kecleonUntil<=0)return;
        reasons.record(pin(item),stopLabel(item),reason);
    }
    private static void noteTarget(KecleonReasons.Reason reason){
        if(!stops||reason==null||targetStop==null||targetStop.isEmpty()||targetStopExpiry<=0)return;
        reasons.record("stop:"+targetStop+"@"+targetStopExpiry,
            targetStopName.isEmpty()?"the PokéStop":targetStopName,reason);
    }
    private static KecleonReasons.Reason reasonFor(KecleonOutcomes.Outcome outcome){
        if(outcome==null)return KecleonReasons.Reason.FAILED;
        switch(outcome){
            case CAUGHT:return KecleonReasons.Reason.CAUGHT;
            case NO_SPAWN:return KecleonReasons.Reason.NO_SPAWN;
            case WRONG_SPECIES:return KecleonReasons.Reason.WRONG_SPECIES;
            case SKIPPED:return KecleonReasons.Reason.SKIPPED;
            case FAILED:default:return KecleonReasons.Reason.FAILED;
        }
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
        start(rules,auto,Travel.LOCAL);
    }
    static synchronized void start(int rules,boolean auto,Travel mode){
        start(rules,auto,mode,0);
    }
    static synchronized void start(int rules,boolean auto,Travel mode,int speciesGoal){
        stops=false;cancelLeg();visited.clear();
        completed.clear();
        collectionSize=auto?speciesGoal:0;
        movement=Control.engine.routeGeneration();
        travel=auto?mode:Travel.LOCAL;
        originLat=Control.currentLatitude();originLon=Control.currentLongitude();
        if(!running){
            tried.clear();checked=caught=0;previous=null;
            profile=AccountProfiles.currentId();
            reasons.clear();
        }
        resetTarget();mask=rules;automatic=auto;running=true;
        report(!auto?"Monitoring matches":travel==Travel.LOCAL?"Looking for local targets":"Checking feeds");
    }
    private static void resetTarget(){target=null;throwing=false;next=0;targetStop="";targetStopExpiry=0;targetStopName="";}
    static synchronized void stop(){
        cancelLeg();visited.clear();running=false;stops=false;refreshStorage=false;resetTarget();previous=null;tried.clear();status="";
    }
    private static boolean current(){
        return running&&(stops||mask==Control.nearbyHunt)&&Objects.equals(profile,AccountProfiles.currentId());
    }
    private static boolean within(NearbyData.NativeRow row){
        return Hunt.inRange(row,Control.currentLatitude(),Control.currentLongitude(),System.currentTimeMillis());
    }
    private static boolean storageReady(){
        if(!Hunt.usesStorage(mask))return true;
        Hunt.Inventory bag=PokemonDumpSettings.inventory();
        return bag!=null&&bag!=previous&&!PokemonDumpSettings.snapshotStale();
    }
    static String travelBlock(){
        if(!Control.motionAllowed()||!NearbyData.validPosition(Control.currentLatitude(),Control.currentLongitude()))return "Enable location controls and wait for the map";
        if(Control.automationPlanning()||Control.gameRoutesRunning()||Control.recorder.active()||AutoWalkDynamic.running()||OneShotAutomation.incenseRunning()
            ||Control.engine.walking&&(walkToken==0||Control.engine.activeRouteToken()!=walkToken))return "Stop your walk, Route or recording first";
        return "";
    }
    private static void cancelLeg(){
        if(Control.engine.stopRoute(walkToken))movement=Control.engine.routeGeneration();
        pending=null;
        walkToken=arrived=0;destination=null;
    }
    private static boolean wanted(NearbyFeeds feeds,int dex){
        return stops?dex==KECLEON:feeds.huntSpecies(dex);
    }
    private static String encounter(NearbyItem item){
        if(item.fort!=null)return null;
        return item.row!=null?item.row.base.encounterId:item.feed.encounterId;
    }
    private static String stopIdentity(NearbyItem item){
        String id=item.fort.stopId();
        return id.isEmpty()?item.key():id;
    }
    private static String pin(NearbyItem item){
        if(item.fort!=null)return "stop:"+stopIdentity(item)+"@"+item.fort.kecleonUntil;
        return item.dexId()+"@"+Math.round(item.lat*100000)+","+Math.round(item.lon*100000);
    }
    private static boolean sameSpawn(NearbyItem item){
        if(destination==null)return true;
        if(atStop())return item.dexId()==KECLEON&&NearbyData.distanceMeters(item.lat,item.lon,destination.lat,destination.lon)<=Hunt.RANGE;
        String expected=encounter(destination);
        return item.dexId()==destination.dexId()&&(expected==null||expected.equals(encounter(item)))
            &&NearbyData.distanceMeters(item.lat,item.lon,destination.lat,destination.lon)<=PIN_METERS;
    }
    private static boolean walk(double meters){
        return travel==Travel.WALK||travel==Travel.MIXED&&meters<=NearbyController.TELEPORT_METERS;
    }
    private static long duration(double meters){
        double speed=Control.engine.speedKmh;
        return speed>0&&Double.isFinite(speed)?(long)Math.ceil(meters*3600/speed):Long.MAX_VALUE;
    }
    private static boolean pursuing(NearbyFeeds feeds,long now,long wall){
        if(destination==null)return false;
        double left=NearbyData.distanceMeters(Control.currentLatitude(),Control.currentLongitude(),destination.lat,destination.lon);
        boolean stop=atStop();
        long remaining=(stop?destination.fort.kecleonUntil:destination.endsAt(wall))-wall;
        if(remaining<=0||!stop&&!wanted(feeds,destination.dexId())){
            if(stop&&remaining<=0)noteStop(destination,KecleonReasons.Reason.EXPIRED);
            cancelLeg();report("Target expired or changed");return true;
        }
        if(left>Hunt.RANGE||left>PIN_METERS&&walkToken!=0&&Control.engine.walking){
            if(walkToken==0||Control.engine.activeRouteToken()!=walkToken){
                cancelLeg();travel=Travel.LOCAL;report("Movement changed · local only");return true;
            }
            if(duration(left)>=remaining||Cooldown.remainingAt(destination.lat,destination.lon)>=remaining){
                if(stop)noteStop(destination,duration(left)>=remaining?KecleonReasons.Reason.EXPIRED:KecleonReasons.Reason.COOLDOWN);
                cancelLeg();report("Cannot reach before expiry");return true;
            }
            report("Walking to "+name+" · "+Math.round(left)+" m");return true;
        }
        if(arrived==0)arrived=now;
        if(stop){
            long wait=Math.min(remaining,STOP_WAIT_MS-(now-arrived));
            if(wait<=0){
                noteStop(destination,KecleonReasons.Reason.NO_SPAWN);
                KecleonOutcomeStore.remember(stopIdentity(destination),destination.fort.kecleonUntil,KecleonOutcomes.Outcome.NO_SPAWN);
                cancelLeg();report("No Kecleon loaded · searching");return true;
            }
            report("Tap Kecleon off "+name+" · "+((wait+999)/1000)+"s");
            return false;
        }
        if(now-arrived>=ARRIVAL_MS){cancelLeg();report("Spawn unavailable · searching");return true;}
        report("Waiting for "+name+" on the game map");
        return false;
    }
    private static void travelNext(NearbyFeeds feeds,NearbyController.View view,Hunt.Inventory bag,long now){
        if(view.state!=NearbyController.NativeState.READY&&view.state!=NearbyController.NativeState.EMPTY){
            pending=null;report("Waiting for the game map");return;
        }
        if(visited.size()>=LIMIT||tried.size()>=LIMIT){travel=Travel.LOCAL;report("Travel limit reached");return;}
        double lat=Control.currentLatitude(),lon=Control.currentLongitude(),best=Double.POSITIVE_INFINITY;
        NearbyItem pick=null;
        long wait=Long.MAX_VALUE;
        for(NearbyItem item:view.items){
            boolean stopReport=stops&&item.fort!=null&&item.fort.type==NearbyItem.Fort.Type.STOP;
            boolean stop=stopReport&&item.fort.kecleonActive(now);
            if(stopReport&&!stop&&item.fort.kecleonUntil>0)noteStop(item,KecleonReasons.Reason.EXPIRED);
            if(!stop){
                if(!item.isPokemon()||item.dexId()<=0||!wanted(feeds,item.dexId())||completed.get(item.dexId()))continue;
                if(item.row!=null&&(item.row.base.accuracy!=NearbyData.Accuracy.EXACT||!Hunt.candidate(mask,item,bag)))continue;
                if(!Hunt.matches(mask&~Hunt.SHINY,item,bag,false))continue;
            }
            if(!NearbyData.validPosition(item.lat,item.lon))continue;
            double meters=NearbyData.distanceMeters(lat,lon,item.lat,item.lon);
            if((!stop&&meters<=Hunt.RANGE)||meters>=best||!Double.isFinite(meters)
                ||NearbyData.distanceMeters(originLat,originLon,item.lat,item.lon)>NearbyController.RADIUS_KM*1000)continue;
            if(tried.contains(encounter(item))||visited.contains(pin(item)))continue;
            long budget=(stop?item.fort.kecleonUntil:item.endsAt(now))-now-MAP_LOAD_MS;
            if(budget<=0){if(stop)noteStop(item,KecleonReasons.Reason.EXPIRED);continue;}
            if(stop&&KecleonOutcomeStore.remembered(stopIdentity(item),item.fort.kecleonUntil)){
                KecleonOutcomes.Entry known=KecleonOutcomeStore.find(stopIdentity(item),item.fort.kecleonUntil);
                noteStop(item,reasonFor(known==null?null:known.outcome));
                continue;
            }
            long eta=meters>Hunt.RANGE&&walk(meters)?duration(meters):0;
            if(eta>=budget){if(stop)noteStop(item,KecleonReasons.Reason.EXPIRED);continue;}
            long cooldown=Cooldown.remainingAt(item.lat,item.lon);
            if(cooldown>=budget){if(stop)noteStop(item,KecleonReasons.Reason.COOLDOWN);continue;}
            if(cooldown>eta){
                if(stop)noteStop(item,KecleonReasons.Reason.COOLDOWN);
                wait=Math.min(wait,cooldown-eta);continue;
            }
            best=meters;pick=item;
        }
        if(pick==null){
            pending=null;
            report(wait!=Long.MAX_VALUE?"Travel cooldown · "+((wait+999)/1000)+"s":stops?"Searching for Kecleon stops nearby":"Searching for reachable matches · "+view.providerRecords+" feed reports");
            return;
        }
        if(!current()||!Control.nearby.current(view.session)||!storageReady()||!travelBlock().isEmpty()||Control.catchScreenVisible()){pending=null;report("Waiting for the map");return;}
        name=pick.fort==null?feeds.speciesName(pick.dexId()):pick.fort.name.isEmpty()?"the PokéStop":pick.fort.name;
        if(pick.fort!=null&&best<=Hunt.RANGE){
            pending=null;destination=pick;visited.add(pin(pick));arrived=SystemClock.elapsedRealtime();
            report("Tap Kecleon off "+name);return;
        }
        String key=pin(pick)+"/"+encounter(pick);
        long clock=SystemClock.elapsedRealtime();
        if(!key.equals(pending)||clock>departAt+POLL_MS*2){pending=key;departAt=clock+PREVIEW_MS;}
        if(clock<departAt){
            report((walk(best)?"Walk to ":"Teleport to ")+name+" · "+Math.round(best)+" m · "+((departAt-clock+999)/1000)+"s");
            return;
        }
        pending=null;destination=pick;visited.add(pin(pick));
        if(walk(best)){
            synchronized(Control.engine){
                Control.engine.walkRoute(new double[][]{{pick.lat,pick.lon}});
                movement=walkToken=Control.engine.activeRouteToken();
            }
            report("Walking to "+name+" · "+Math.round(best)+" m");
        }else{
            Control.teleport(pick.lat,pick.lon);movement=Control.engine.routeGeneration();
            report("Teleported to "+name+" · waiting for map");
        }
    }
    static synchronized void tick(Activity activity){
        long now=SystemClock.elapsedRealtime();
        if(!running||now<next)return;
        next=now+POLL_MS;
        if(!current()||!Control.nearbyLive()){stop();return;}
        NearbyFeeds feeds=NearbyFeeds.get(activity);
        if(stops&&travel!=Travel.LOCAL&&!feeds.kecleonReady()){
            cancelLeg();travel=Travel.LOCAL;report("LivePokeMap signed out · local only");return;
        }
        if(automatic){
            String busy=conflict();
            if(!busy.isEmpty()||!SniperAccess.signedIn(activity)){
                stop();android.widget.Toast.makeText(activity,"Smart Hunt stopped · "+(busy.isEmpty()?"Sign in again":busy),android.widget.Toast.LENGTH_LONG).show();return;
            }
            if(target!=null&&now-started>TIMEOUT_MS){
                resetTarget();automatic=false;report("No catch response · monitoring only");return;
            }
            if(!Control.automationReady()){cancelLeg();resetTarget();report(Control.automationWait());return;}
        }
        if(travel()!=Travel.LOCAL&&(movement!=Control.engine.routeGeneration()||!travelBlock().isEmpty())){
            cancelLeg();travel=Travel.LOCAL;report("Movement changed · local only");return;
        }
        NearbyController.View view=feeds.huntView(travel()!=Travel.LOCAL||!automatic||(mask&Hunt.ALERT)!=0);
        if(refreshStorage){
            refreshStorage=false;
            if((Hunt.usesStorage(mask)||collectionSize>0)&&previous==PokemonDumpSettings.inventory())PokemonDumpSettings.scan(activity);
        }
        if(collectionSize>0&&completed.cardinality()>=collectionSize){
            stop();android.widget.Toast.makeText(activity,"Collection hunt finished",android.widget.Toast.LENGTH_LONG).show();return;
        }
        if(target!=null){
            if(session!=view.session){resetTarget();report("Map changed");}
            return;
        }
        if(!storageReady()){cancelLeg();report("Read storage to refresh matches");return;}
        Hunt.Inventory bag=PokemonDumpSettings.inventory();
        boolean stale=PokemonDumpSettings.snapshotStale();
        if(pursuing(feeds,now,System.currentTimeMillis()))return;
        ArrayList<NearbyItem> matches=new ArrayList<>();
        NearbyData.NativeRow nearest=null;
        double best=Double.POSITIVE_INFINITY;
        for(NearbyItem item:view.items){
            if(!item.isPokemon()||item.dexId()<=0||!wanted(feeds,item.dexId())||completed.get(item.dexId()))continue;
            if(Hunt.matches(mask,item,bag,stale))matches.add(item);
            if(!automatic||view.state!=NearbyController.NativeState.READY||item.row==null)continue;
            NearbyData.NativeRow row=item.row.base;
            if(!sameSpawn(item)||!within(row)||tried.contains(row.encounterId)||!Hunt.candidate(mask,item,bag))continue;
            double distance=NearbyData.distanceMeters(Control.currentLatitude(),Control.currentLongitude(),row.lat,row.lon);
            if(distance<best){best=distance;nearest=row;}
        }
        if(!stops)feeds.notifyMatches(view,matches);
        if(!automatic){report("Monitoring · "+matches.size()+" matches");return;}
        if(Cooldown.remaining()>0){pending=null;report("Cooldown · "+((Cooldown.remaining()+999)/1000)+"s");return;}
        if(nearest==null&&stops&&travel==Travel.LOCAL){report("Looking for loaded Kecleon");return;}
        if(nearest==null&&travel!=Travel.LOCAL){
            if(destination==null)travelNext(feeds,view,bag,System.currentTimeMillis());
            return;
        }
        if(nearest==null){report(view.state==NearbyController.NativeState.READY?"Searching within "+Hunt.RANGE+" m":"Waiting for wild Pokémon");return;}
        if(tried.size()>=LIMIT){automatic=false;report("Session full · monitoring only");return;}
        String stopTarget="",stopTargetName="";long stopUntil=0;
        if(destination!=null&&destination.fort!=null){
            stopTarget=stopIdentity(destination);stopUntil=destination.fort.kecleonUntil;
            stopTargetName=stopLabel(destination);
        }
        cancelLeg();target=nearest;session=view.session;id=nearest.encounterId;tried.add(id);
        targetStop=stopTarget;targetStopExpiry=stopUntil;SmartHunt.targetStopName=stopTargetName;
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
    private static void rememberTarget(KecleonOutcomes.Outcome outcome){
        if(targetStop!=null&&!targetStop.isEmpty()&&targetStopExpiry>0){
            KecleonOutcomeStore.remember(targetStop,targetStopExpiry,outcome);
            noteTarget(reasonFor(outcome));
        }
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
                boolean wrongSpecies=event.has("species")&&event.optInt("species")!=target.speciesId;
                if(iv==null||iv.length()!=3||event.optBoolean("zorua")||wrongSpecies
                        ||!Hunt.confirmed(mask,target.speciesId,"shiny".equals(phase),iv.optInt(0,-1),iv.optInt(1,-1),iv.optInt(2,-1),PokemonDumpSettings.inventory())
                        ||config()==null||!conflict().isEmpty()){
                    rememberTarget(wrongSpecies?KecleonOutcomes.Outcome.WRONG_SPECIES:KecleonOutcomes.Outcome.FAILED);
                    report("Skipped "+name);break;
                }
                throwing=true;report("Catching "+name);return true;
            case "caught":
                if(!throwing)return true;
                if(collectionSize>0)completed.set(target.speciesId);
                caught++;report("Caught "+name);
                rememberTarget(KecleonOutcomes.Outcome.CAUGHT);
                if(Hunt.usesStorage(mask)||collectionSize>0){previous=PokemonDumpSettings.inventory();refreshStorage=true;}
                break;
            case "checked":checked++;report("Skipped "+name);rememberTarget(KecleonOutcomes.Outcome.FAILED);break;
            case "fled":case "missing":report(name+" got away");rememberTarget(KecleonOutcomes.Outcome.FAILED);break;
            case "failed":case "error":
                automatic=false;report("Monitoring only · "+event.optString("message","Catch failed"));rememberTarget(KecleonOutcomes.Outcome.FAILED);break;
            default:return true;
        }
        resetTarget();next=SystemClock.elapsedRealtime()+POLL_MS;
        return true;
    }
}
