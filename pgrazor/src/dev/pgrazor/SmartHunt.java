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
    enum Travel { LOCAL, WALK, TELEPORT, MIXED, FEED }
    private static HuntFeed feed;
    private static Moonani moonani;
    private static void releaseFeed(){if(moonani!=null){moonani.close();moonani=null;}if(feed!=null){feed.close();feed=null;}}
    private static final long ARRIVAL_MS=15000, MAP_LOAD_MS=8000, PREVIEW_MS=2000;
    static long feedMinLife(){return PREVIEW_MS+MAP_LOAD_MS;}
    private static final double PIN_METERS=20;
    private static final int KECLEON=352;
    private static final long STOP_WAIT_MS=45000;
    private static volatile boolean stops;
    static boolean huntingStops(){return running&&stops;}
    static synchronized boolean huntingObjectives(){return running&&goal.objectives!=null;}
    static synchronized boolean startObjectives(HuntGoal plan){
        if(running||!Control.automationReady()||!conflict().isEmpty()||!travelBlock().isEmpty()
                ||plan.objectives==null||!plan.medalRun()||plan.speciesCount()==0)return false;
        start(Hunt.ACTIVE,true,Travel.FEED,0,0,0,plan);
        previous=PokemonDumpSettings.inventory();refreshStorage=true;
        return true;
    }
    private static int pendingCredit;
    static synchronized boolean startCollection(HuntGoal plan,int rules){
        if(running||!Control.automationReady()||!conflict().isEmpty()||!travelBlock().isEmpty()
                ||!plan.medalRun()||plan.speciesCount()==0||!Hunt.usesStorage(rules)||(rules&Hunt.ACTIVE)==0)return false;
        start(rules,true,Travel.FEED,plan.speciesCount(),0,0,plan);
        return true;
    }
    private static final java.util.BitSet unavailable=new java.util.BitSet();
    static synchronized boolean huntingShowcases(){return running&&goal.showcase!=null;}
    static synchronized boolean startShowcase(HuntGoal plan){
        if(running||!Control.automationReady()||!conflict().isEmpty()||!travelBlock().isEmpty()
            ||plan.showcase==null||plan.feedSize()==0||plan.speciesCount()==0||!plan.medalRun())return false;
        start(Hunt.ACTIVE,true,Travel.FEED,plan.speciesCount(),0,0,plan);
        previous=PokemonDumpSettings.inventory();refreshStorage=true;
        return true;
    }
    static synchronized boolean startMedal(HuntGoal plan,int catches){
        if(running||!Control.automationReady()||!conflict().isEmpty()||!travelBlock().isEmpty()
            ||!plan.medalRun()||catches<0||catches>HuntRun.MAX_CHECKS||plan.collecting()!=(catches==0))return false;
        start(Hunt.ACTIVE,true,Travel.FEED,0,0,catches,plan);
        return true;
    }
    static synchronized boolean startStops(Travel mode){
        if(running)return false;
        start(Hunt.ACTIVE,true,mode);
        stops=true;
        report(mode==Travel.LOCAL?"Looking for loaded Kecleon":"Searching for Kecleon stops");
        return true;
    }
    static synchronized boolean atStop(){return huntingStops()&&destination!=null&&destination.fort!=null;}
    private static long stopVisit;
    static synchronized long currentStop(){return atStop()?stopVisit:0;}
    static synchronized void skipStop(long shown){
        if(shown!=0&&shown==stopVisit)skipStop();
    }
    static synchronized void skipStop(){
        if(atStop()){cancelLeg();report("Stop skipped");}
    }
    private static volatile Travel travel=Travel.LOCAL;
    private static HuntGoal goal=new HuntGoal(0,0,0,0,0,0);
    static synchronized HuntGoal goal(){return goal;}
    private static String lastReport="",lastProfile;
    static synchronized String summary(){
        return Objects.equals(lastProfile,AccountProfiles.currentId())?lastReport:"";
    }
    private static HuntRun run=new HuntRun(0,0);
    static synchronized int checkLimit(){return run.checkLimit;}
    static synchronized int catchLimit(){return run.catchLimit;}
    static synchronized boolean busy(){return target!=null;}
    private static NearbyItem destination;
    private static long movement,departAt;
    private static String pending;
    private static final java.util.BitSet completed=new java.util.BitSet();
    private static int collectionSize,ownedSkips;
    private static Hunt.Inventory reviewed;
    private static final java.util.BitSet caughtSpecies=new java.util.BitSet();
    static synchronized boolean collecting(){return running&&collectionSize>0;}
    private static long walkToken,arrived,progressAt;
    private static double closest;
    private static double originLat,originLon;
    static Travel travel(){return running&&automatic?travel:Travel.LOCAL;}
    private static final int LIMIT=HuntRun.MAX_CHECKS;
    private static final HashSet<String> tried=new HashSet<>();
    private static volatile boolean running;
    private static volatile String status="";
    private static String profile,name,id;
    private static int mask;
    private static volatile boolean automatic;
    private static boolean throwing,refreshStorage,verifiedShiny,verifiedPerfect,rare;
    private static final java.util.BitSet caughtShinies=new java.util.BitSet(),caughtPerfect=new java.util.BitSet();
    private static final java.util.BitSet caughtShundos=new java.util.BitSet();
    private static long next,started,session,request=1L<<40;
    private static NearbyData.NativeRow target;
    private static Hunt.Inventory previous;
    private static final long STORAGE_RETRY_MS=60000;
    private static long retryStorageAt,followUntil;
    private static final long BAG_RETRY_MS=15000;
    private static long outOfBalls=-1,nextBagRead;
    private static final String NO_BALLS="No Poké, Great or Ultra Balls left";

    private static HuntQueue queue;
    static synchronized boolean queued(){return queue!=null;}
    static synchronized HuntQueue activeQueue(){return queue;}
    static synchronized void stopQueue(HuntQueue expected){if(expected!=null&&queue==expected)stop();}
    static synchronized String queueText(){return queue==null?"":queue.review()+"\n"+status;}
    static synchronized boolean startQueue(HuntQueue plan){
        if(running||!plan.owner.equals(AccountProfiles.currentId())||!Control.automationReady()||!conflict().isEmpty())return false;
        queue=plan;beginStage(SystemClock.elapsedRealtime());return true;
    }
    private static void beginStage(long now){
        HuntQueue.Stage stage=queue.current();
        HuntPreset p=stage.preset;
        HuntGoal nextGoal=queue.goal(now);
        if(!queue.more())nextGoal.dailies=queue.dailies;
        run=new HuntRun(0,0);followUntil=retryStorageAt=0;
        refreshStorage=Hunt.usesStorage(p.mask);
        if(refreshStorage)previous=PokemonDumpSettings.inventory();
        start(p.mask,true,queue.mode(),p.each?stage.species.count():0,p.checks,p.catches,nextGoal);
    }
    static boolean running(){return running;}
    static boolean automatic(){return running&&automatic;}
    static String status(){return status;}
    private static void report(String text){
        status=(queue==null?"":queue.title()+" · ")+text+(automatic&&goal.dailies!=0?" · Next: "+Integer.bitCount(goal.dailies)+" daily tasks":"")+"\n"+run.progress()+goal.status(SystemClock.elapsedRealtime())+collectionProgress();
    }
    static String conflict(){return conflict(false);}
    static String conflict(boolean ownsSpins){
        if(MultiAccount.running())return "Multi-account session";
        if(EzDailies.running())return "EZ Button Dailies";
        if(ShundoSniper.active())return "Shiny Sniper";
        if(ShinyScanner.enabled())return "Shiny Scanner";
        if(!ownsSpins&&Control.otherAutopilot())return "Autopilot";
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
        start(rules,auto,mode,speciesGoal,0,0);
    }
    static synchronized void start(int rules,boolean auto,Travel mode,int speciesGoal,int checks,int catches){
        start(rules,auto,mode,speciesGoal,checks,catches,new HuntGoal(SystemClock.elapsedRealtime(),0,0,0,0,0));
    }
    static synchronized void start(int rules,boolean auto,Travel mode,int speciesGoal,int checks,int catches,HuntGoal nextGoal){
        Control.endHuntSpin();
        stops=false;stopWindows.clear();cancelLeg();releaseFeed();
        goal=nextGoal;
        run.limits(checks,catches);
        completed.clear();unavailable.clear();ownedSkips=0;reviewed=null;
        collectionSize=auto?speciesGoal:0;
        movement=Control.engine.routeGeneration();
        travel=auto?mode:Travel.LOCAL;
        if(!running||!automatic){originLat=Control.currentLatitude();originLon=Control.currentLongitude();}
        if(!running){
            tried.clear();caughtSpecies.clear();caughtShundos.clear();caughtShinies.clear();caughtPerfect.clear();previous=null;
            profile=AccountProfiles.currentId();
        }
        if(auto&&Hunt.usesStorage(rules)&&(!running||!automatic||!Hunt.usesStorage(mask)||!storageReady())){
            previous=PokemonDumpSettings.inventory();refreshStorage=true;
        }
        resetTarget();mask=rules;automatic=auto;running=true;
        report(!auto?"Monitoring matches":travel==Travel.LOCAL?"Looking for local targets":"Checking feeds");
    }
    private static void resetTarget(){target=null;throwing=verifiedShiny=verifiedPerfect=rare=false;next=0;}
    static synchronized void stop(){
        if(running){
            lastProfile=profile;
            lastReport=(queue==null?"":queue.history()+queue.title()+" · ")+run.progress()+collectionProgress()+goal.status(SystemClock.elapsedRealtime())+" · "+run.size()+" destinations";
        }
        if(queue!=null)queue.clearRecovery();
        Control.endHuntSpin();outOfBalls=-1;nextBagRead=0;
        stopWindows.clear();releaseFeed();reviewed=null;queue=null;goal=new HuntGoal(0,0,0,0,0,0);
        cancelLeg();run=new HuntRun(0,0);running=false;stops=false;refreshStorage=false;retryStorageAt=followUntil=0;resetTarget();previous=null;tried.clear();status="";
    }
    private static boolean current(){
        return running&&(stops||queue!=null||goal.medalRun()||mask==Control.nearbyHunt)&&Objects.equals(profile,AccountProfiles.currentId());
    }
    private static boolean accepts(NearbyItem item){
        if(!automatic||stops)return true;
        if(goal.radius>0&&!goal.contains(NearbyData.distanceMeters(originLat,originLon,item.lat,item.lon)))return false;
        if(goal.objectives!=null){
            Integer form=item.row==null?item.feed.form:item.row.base.form;
            NearbyData.Ivs iv=item.ivs();
            if(goal.objectives.matches(reviewed,item.dexId(),form,true,item.row!=null
                    ||iv!=null&&iv.attack+iv.defense+iv.stamina==45)==0)return false;
            if(item.row!=null&&destination!=null&&destination.feed!=null&&destination.feed.form!=null
                    &&!destination.feed.form.equals(form))return false;
        }
        return item.row==null?goal.variant(item.feed.form,item.feed.costume):goal.variant(item.row.base.form,item.row.base.costume);
    }
    private static boolean within(NearbyData.NativeRow row){
        return Hunt.inRange(row,Control.currentLatitude(),Control.currentLongitude(),System.currentTimeMillis());
    }
    private static boolean storageReady(){
        if(!Hunt.usesStorage(mask)&&goal.showcase==null&&goal.objectives==null)return true;
        Hunt.Inventory bag=PokemonDumpSettings.inventory();
        if((goal.showcase!=null||goal.objectives!=null)&&bag!=null){
            long age=System.currentTimeMillis()-bag.captured;
            if(age<0||age>=HuntGoal.FRESH_MS||target!=null&&reviewed!=bag)return false;
        }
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
    private static boolean selected(NearbyFeeds feeds,int dex){
        if(goal.objectives!=null)return goal.objectives.wants(dex);
        if(goal.medalRun())return goal.targetSpecies(dex);
        return queue==null?feeds.huntSpecies(dex):queue.current().species.accepts(dex);
    }
    private static void reviewCollection(NearbyFeeds feeds,Hunt.Inventory bag){
        if(collectionSize==0||reviewed==bag||bag==null||bag.captured==0||
                (mask&(Hunt.MISSING|Hunt.MISSING_SHINY|Hunt.SKIP_PERFECT|Hunt.SKIP_SHUNDO))==0)return;
        reviewed=bag;ownedSkips=0;
        for(int dex=1;dex<=NearbyData.MAX_SPECIES;dex++){
            if(completed.get(dex)||!selected(feeds,dex))continue;
            Hunt.Owned owned=bag.get(dex);
            if((mask&Hunt.MISSING)!=0&&(caughtSpecies.get(dex)||owned!=null)
                ||(mask&Hunt.MISSING_SHINY)!=0&&(caughtShinies.get(dex)||owned!=null&&owned.shiny>0)
                ||(mask&Hunt.SKIP_PERFECT)!=0&&(caughtPerfect.get(dex)||owned!=null&&owned.perfect>0)
                ||(mask&Hunt.SKIP_SHUNDO)!=0&&(caughtShundos.get(dex)||owned!=null&&owned.shundo>0))ownedSkips++;
        }
    }
    private static String collectionProgress(){
        return collectionSize==0?"":" · "+completed.cardinality()+"/"+(collectionSize-ownedSkips)+" species"
            +(ownedSkips==0?"":" · "+ownedSkips+" already owned");
    }
    private static boolean wanted(NearbyFeeds feeds,int dex){
        return stops?dex==KECLEON:selected(feeds,dex)&&!unavailable.get(dex)
            &&((mask&Hunt.MISSING)==0||!caughtSpecies.get(dex))
            &&((mask&Hunt.SKIP_SHUNDO)==0||!caughtShundos.get(dex))
            &&((mask&Hunt.SKIP_PERFECT)==0||!caughtPerfect.get(dex))
            &&((mask&Hunt.MISSING_SHINY)==0||!caughtShinies.get(dex));
    }
    private static String encounter(NearbyItem item){
        if(item.fort!=null)return null;
        return item.row!=null?item.row.base.encounterId:item.feed.encounterId;
    }
    private static final java.util.HashMap<String,Long> stopWindows=new java.util.HashMap<>();
    private static void visit(NearbyItem item,long wall){
        if(item.fort!=null){
            stopVisit++;
            String key=stopKey(item);
            Long until=stopWindows.get(key);
            if(until==null||until<=wall)stopWindows.put(key,item.fort.kecleonUntil);
        }
        if(goal.medalRun())run.visit(pin(item),encounter(item),item.endsAt(wall));
        else run.visit(pin(item));
    }
    private static String stopKey(NearbyItem item){
        String id=item.fort.stopId();
        return id.isEmpty()?"point:"+item.lat+","+item.lon:"stop:"+id;
    }
    private static String stopPin(NearbyItem item,long wall){
        String key=stopKey(item);
        Long until=stopWindows.get(key);
        return key+"@"+(until!=null&&until>wall?until:item.fort.kecleonUntil);
    }
    private static String pin(NearbyItem item){
        if(goal.medalRun()&&item.feed!=null)return "encounter:"+encounter(item);
        if(item.fort!=null)return stopPin(item,System.currentTimeMillis());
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
            cancelLeg();report("Target expired or changed");return true;
        }
        if(left>Hunt.RANGE||left>PIN_METERS&&walkToken!=0&&Control.engine.walking){
            if(walkToken==0||Control.engine.activeRouteToken()!=walkToken){
                if(queue!=null||travel==Travel.FEED){stop();return true;}
                cancelLeg();goal.dailies=0;travel=Travel.LOCAL;report("Movement changed · local only");return true;
            }
            long budget=Math.min(remaining,goal.remaining(now))-MAP_LOAD_MS;
            if(duration(left)>=budget||Cooldown.remainingAt(destination.lat,destination.lon)>=budget){
                cancelLeg();report("Not enough time to reach target");return true;
            }
            if(left<closest){closest=left;progressAt=now;}
            else if(now-progressAt>=ARRIVAL_MS){
                run.empty(pin(destination),now);cancelLeg();report("Walk stalled · searching for another target");return true;
            }
            report("Walking to "+name+" · "+Math.round(left)+" m");return true;
        }
        if(arrived==0)arrived=now;
        if(stop){
            long wait=Math.min(remaining,STOP_WAIT_MS-(now-arrived));
            if(wait<=0)return false;
            report("Tap Kecleon off "+name+" · "+((wait+999)/1000)+"s");
            return false;
        }
        if(now-arrived>=ARRIVAL_MS){run.empty(pin(destination),now);cancelLeg();report("Spawn unavailable · searching");return true;}
        report("Waiting for "+name+" on the game map");
        return false;
    }
    /** Bound pairwise checks on the UI thread. Larger feeds retain single-target ranking. */
    private static final int FARM_LIMIT=128;
    private static final class FarmPin {
        final NearbyItem item;
        final long eta,cooldown,expiry;
        final double meters;
        final int bonus;
        FarmPin(NearbyItem item,long eta,long cooldown,long expiry,double meters){
            this.item=item;this.eta=eta;this.cooldown=cooldown;this.expiry=expiry;this.meters=meters;
            bonus=goal.priority(item.dexId());
        }
    }
    private static void travelNext(NearbyFeeds feeds,NearbyController.View view,Hunt.Inventory bag,long now){
        if(view.state!=NearbyController.NativeState.READY&&view.state!=NearbyController.NativeState.EMPTY){
            pending=null;report("Waiting for the game map");return;
        }
        if(goal.medalRun()){
            if(!run.space(now,tried)){pending=null;report("Waiting for old feed reports to expire");return;}
        }else if(run.size()>=LIMIT||tried.size()>=LIMIT){
            if(travel==Travel.FEED){stop();return;}
            travel=Travel.LOCAL;report("Travel limit reached");return;
        }
        double lat=Control.currentLatitude(),lon=Control.currentLongitude(),best=Double.POSITIVE_INFINITY;
        NearbyItem pick=null;
        long wait=Long.MAX_VALUE,clock=SystemClock.elapsedRealtime();
        int fewest=Integer.MAX_VALUE;
        double priority=-1,density=-1;
        long bestSlack=Long.MIN_VALUE,earliest=Long.MAX_VALUE;
        int area=1;
        boolean farming=!stops&&goal.needsStats()&&collectionSize==0;
        ArrayList<FarmPin> pins=farming?new ArrayList<>():null;
        HashSet<String> locations=farming?new HashSet<>():null,ids=farming?new HashSet<>():null;
        boolean direct=travel==Travel.FEED;
        if(direct&&stops){
            if(moonani==null)moonani=new Moonani();
        }else if(direct){
            if(feed==null)feed=new HuntFeed(feeds.huntClient(),profile);
            if(feed.due(clock)){
                java.util.BitSet eligible=new java.util.BitSet();
                for(int dex=1;dex<=PogoFeedFilters.MAX_SPECIES_ID;dex++)
                    if(wanted(feeds,dex)&&!completed.get(dex)&&((mask&Hunt.DUST)==0||CatchDust.bonus(dex)>0))eligible.set(dex);
                feed.refresh(eligible,new HashSet<>(tried),mask,goal,bag,originLat,originLon,clock);
            }
        }
        for(NearbyItem item:direct?(stops?moonani.items(clock):feed.items(clock)):view.items){
            boolean stop=stops&&item.fort!=null&&item.fort.type==NearbyItem.Fort.Type.STOP&&item.fort.kecleonActive(now);
            if(!stop){
                if(!item.isPokemon()||item.dexId()<=0||!wanted(feeds,item.dexId())||completed.get(item.dexId())||!accepts(item))continue;
                if(farming&&item.feed!=null&&item.feed.accuracy!=NearbyData.Accuracy.EXACT)continue;
                if(item.row!=null&&(item.row.base.accuracy!=NearbyData.Accuracy.EXACT||!Hunt.candidate(mask,item,bag)))continue;
                if(!Hunt.matches(mask&~Hunt.SHINY,item,bag,false))continue;
            }
            if(!NearbyData.validPosition(item.lat,item.lon))continue;
            double meters=NearbyData.distanceMeters(lat,lon,item.lat,item.lon);
            if((!direct&&!stop&&meters<=Hunt.RANGE)||!Double.isFinite(meters)
                ||!direct&&NearbyData.distanceMeters(originLat,originLon,item.lat,item.lon)>NearbyController.RADIUS_KM*1000)continue;
            long expiry=stop?item.fort.kecleonUntil:item.endsAt(now);
            long budget=Math.min(expiry-now,goal.remaining(clock))-MAP_LOAD_MS;
            if(budget<=0||tried.contains(encounter(item)))continue;
            int attempts=run.attempts(stop?stopPin(item,now):pin(item),clock);
            if(attempts<0||attempts>fewest)continue;
            long eta=meters>Hunt.RANGE&&walk(meters)?duration(meters):0;
            if(eta>=budget)continue;
            long cooldown=Cooldown.remainingAt(item.lat,item.lon);
            if(cooldown>=budget)continue;
            if(cooldown>eta){wait=Math.min(wait,cooldown-eta);continue;}
            if(farming&&attempts==0&&pins.size()<=FARM_LIMIT){
                String id=encounter(item);
                if((id==null||!ids.contains(id))&&locations.add(pin(item))){
                    if(id!=null)ids.add(id);
                    pins.add(new FarmPin(item,eta,cooldown,expiry,meters));
                }
            }
            double rank=stop?0:goal.priority(item.dexId())/(double)(MAP_LOAD_MS+eta);
            double rate=farming?1.0/(MAP_LOAD_MS+eta):0;
            long slack=budget-eta;
            if(attempts==fewest){
                if(rank<priority)continue;
                if(rank==priority){
                    if(rate<density)continue;
                    if(rate==density&&(slack<bestSlack||slack==bestSlack&&(meters>best||meters==best&&expiry>=earliest)))continue;
                }
            }
            fewest=attempts;priority=rank;density=rate;bestSlack=slack;best=meters;earliest=expiry;pick=item;
        }
        if(farming&&pins.size()>1&&pins.size()<=FARM_LIMIT){
            for(FarmPin anchor:pins){
                int count=1,bonus=anchor.bonus;
                for(FarmPin other:pins){
                    if(other==anchor||other.cooldown>anchor.eta||other.expiry-now<=anchor.eta+MAP_LOAD_MS)continue;
                    if(NearbyData.distanceMeters(anchor.item.lat,anchor.item.lon,other.item.lat,other.item.lon)>Hunt.RANGE)continue;
                    count++;bonus+=other.bonus;
                }
                if(count==1)continue;
                double rank=bonus/(double)(MAP_LOAD_MS+anchor.eta);
                double rate=count/(double)(MAP_LOAD_MS+anchor.eta);
                long slack=Math.min(anchor.expiry-now,goal.remaining(clock))-MAP_LOAD_MS-anchor.eta;
                if(rank<priority||rank==priority&&(rate<density||rate==density&&(slack<bestSlack||slack==bestSlack&&anchor.meters>=best)))continue;
                pick=anchor.item;priority=rank;density=rate;bestSlack=slack;area=count;best=anchor.meters;
            }
        }
        if(pick==null){
            pending=null;
            report(wait!=Long.MAX_VALUE?"Travel cooldown · "+((wait+999)/1000)+"s":direct?(stops?moonani.status():feed.status()):stops?"Searching for Kecleon stops nearby":"Searching for reachable matches · "+view.providerRecords+" feed reports");
            return;
        }
        if(!current()||!Control.nearby.current(view.session)||!storageReady()||!travelBlock().isEmpty()||Control.catchScreenVisible()){pending=null;report("Waiting for the map");return;}
        name=pick.fort==null?feeds.speciesName(pick.dexId()):pick.fort.name.isEmpty()?"the PokéStop":pick.fort.name;
        if(area>1)name+=" · "+area+" nearby matches";
        if(direct&&!stops){
            name+=" · PoGoCoordinates";
            if(best<=Hunt.RANGE){
                pending=null;destination=pick;visit(pick,now);arrived=clock;
                report("Checking "+name+" on the map");return;
            }
        }
        if(pick.fort!=null&&best<=Hunt.RANGE){
            pending=null;destination=pick;visit(pick,now);arrived=SystemClock.elapsedRealtime();
            report("Tap Kecleon off "+name);return;
        }
        String key=pick.fort!=null?stopKey(pick):pin(pick)+"/"+encounter(pick);
        if(!key.equals(pending)||clock>departAt+POLL_MS*2){pending=key;departAt=clock+PREVIEW_MS;}
        if(clock<departAt){
            report((walk(best)?"Walk to ":"Teleport to ")+name+" · "+Math.round(best)+" m · "+((departAt-clock+999)/1000)+"s");
            return;
        }
        pending=null;destination=pick;visit(pick,now);
        if(walk(best)){
            synchronized(Control.engine){
                Control.engine.walkRoute(new double[][]{{pick.lat,pick.lon}});
                movement=walkToken=Control.engine.activeRouteToken();
                closest=best;progressAt=clock;
            }
            report("Walking to "+name+" · "+Math.round(best)+" m");
        }else{
            Control.teleport(pick.lat,pick.lon);movement=Control.engine.routeGeneration();
            report("Teleported to "+name+" · waiting for map");
        }
    }
    private static void interrupted(String reason){
        boolean uncertain=throwing;
        resetTarget();
        if(uncertain){
            automatic=false;travel=Travel.LOCAL;
            report("Catch result unknown · monitoring only");
        }else report(reason);
    }
    private static void finish(Activity activity,String reason,long now){
        int tasks=automatic?goal.dailies:0;
        boolean advance=automatic&&queue!=null&&queue.more();
        boolean ready=(tasks!=0||advance)&&Control.automationMapReady()&&!Control.catchScreenVisible();
        if((tasks!=0||advance)&&!ready){
            cancelLeg();
            if(followUntil==0)followUntil=now+ARRIVAL_MS;
            if(now<followUntil){report(reason+" · waiting for map");return;}
        }
        if(advance&&ready&&queue.advance(reason+" · "+run.progress()+collectionProgress())){
            beginStage(now);return;
        }
        String owner=profile;
        stop();
        if(advance)lastReport+=" · Queue cancelled, map unavailable";
        if(tasks!=0){
            String result="Map unavailable · dailies skipped";
            if(ready)try{
                result=EzDailies.afterHunt(owner,tasks)?"Dailies started":"Dailies already complete";
            }catch(IllegalArgumentException|IllegalStateException refused){result="Dailies skipped · "+refused.getMessage();}
            lastReport+=" · "+result;
        }
        android.widget.Toast.makeText(activity,reason+" · "+summary(),android.widget.Toast.LENGTH_LONG).show();
    }
    static synchronized void tick(Activity activity){
        long now=SystemClock.elapsedRealtime();
        if(!running||now<next)return;
        next=now+POLL_MS;
        if(!current()||!Control.nearbyLive()){stop();return;}
        if(goal.medalRun()&&!automatic){
            String kind=goal.objectives!=null?"Collection hunt":goal.showcase==null?"Medal hunt":"Showcase hunt";
            String detail=status;
            stop();lastReport+=" · "+kind+" interrupted";
            android.widget.Toast.makeText(activity,kind+" stopped · "+detail,android.widget.Toast.LENGTH_LONG).show();return;
        }
        if(queue!=null&&!automatic){
            stop();lastReport+=" · Automatic catching interrupted, queue cancelled";
            android.widget.Toast.makeText(activity,"Automatic catching interrupted, queue cancelled",android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        if(automatic&&!throwing&&goal.expired(now)&&(queue==null||!queue.more()||!Control.automationReady())){
            stop();android.widget.Toast.makeText(activity,"Time limit reached · "+summary(),android.widget.Toast.LENGTH_LONG).show();return;
        }
        NearbyFeeds feeds=NearbyFeeds.get(activity);
        if(stops&&travel!=Travel.LOCAL&&travel!=Travel.FEED&&!feeds.kecleonReady()){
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
            if(!Control.automationReady()){cancelLeg();interrupted(Control.automationWait());return;}
        }
        if(travel()!=Travel.LOCAL&&(movement!=Control.engine.routeGeneration()||!travelBlock().isEmpty())){
            if(queue!=null||travel==Travel.FEED){stop();return;}
            cancelLeg();goal.dailies=0;travel=Travel.LOCAL;report("Movement changed · local only");return;
        }
        if(automatic&&!throwing&&queue!=null&&queue.more()&&goal.expired(now)){
            resetTarget();finish(activity,"Stage timed out",now);return;
        }
        if(feed!=null&&feed.accessError()!=null){
            String reason=feed.accessError();
            stop();lastReport+=" · "+reason;
            android.widget.Toast.makeText(activity,reason,android.widget.Toast.LENGTH_LONG).show();return;
        }
        if(automatic&&outOfBalls>=0){
            if(!Control.ballsAvailableAfter(outOfBalls)){
                if(now>=nextBagRead){Control.requestItemCatalog();nextBagRead=now+BAG_RETRY_MS;}
                report(Control.requestHuntSpin(profile)?"Out of balls · spinning stops in reach":"Out of balls · paused until restocked");return;
            }
            Control.endHuntSpin();outOfBalls=-1;nextBagRead=0;
        }
        if(automatic&&target==null){
            boolean fresh=!goal.needsStats()||SessionStats.updateGoal(goal,now);
            if(goal.reached()||run.finished()){
                String why=goal.medalRun()?"Catch target reached · check medal in game":goal.medalReached()?"Collector target reached":goal.reached()?"Stardust goal reached":"Hunt finished";
                finish(activity,why,now);return;
            }
            if(collectionSize>0&&completed.cardinality()+ownedSkips>=collectionSize){
                finish(activity,"Collection hunt finished",now);return;
            }
            if(!fresh){cancelLeg();report(goal.collecting()?"Waiting for current game counters":"Waiting for a fresh Stardust reading");return;}
        }
        NearbyController.View view=feeds.huntView(travel()!=Travel.FEED&&(travel()!=Travel.LOCAL||!automatic||(mask&Hunt.ALERT)!=0));
        if(refreshStorage){
            if((goal.objectives!=null||Hunt.usesStorage(mask)||collectionSize>0)&&previous==PokemonDumpSettings.inventory()
                    &&!PokemonDumpSettings.ensureScan(activity)){
                cancelLeg();report("Waiting for storage export");return;
            }
            refreshStorage=false;retryStorageAt=now+STORAGE_RETRY_MS;
        }

        if(target!=null){
            if(session!=view.session)interrupted("Map changed");
            return;
        }
        if(!storageReady()){
            cancelLeg();
            if(automatic&&now>=retryStorageAt){
                if(!PokemonDumpSettings.ensureScan(activity)){report("Waiting for storage export");return;}
                retryStorageAt=now+STORAGE_RETRY_MS;
            }
            String state=PokemonDumpSettings.scanStatus();
            report(!state.isEmpty()?state:automatic?"Waiting for fresh storage":"Read storage to refresh matches");return;
        }
        Hunt.Inventory bag=PokemonDumpSettings.inventory();
        boolean stale=PokemonDumpSettings.snapshotStale();
        if(automatic&&goal.objectives!=null&&reviewed!=bag){
            if(stale||bag==null){cancelLeg();return;}
            cancelLeg();reviewed=bag;
            goal.objectives.refresh(bag);
            if(goal.objectives.open==0){
                finish(activity,goal.objectives.unknown>0?"No verified targets · check storage or form support":"Collection goals met",now);
                return;
            }
        }
        if(automatic&&collectionSize>0&&!stale){
            if(goal.showcase!=null&&reviewed!=bag){
                if(destination!=null)cancelLeg();
                pending=null;
                java.util.BitSet available=goal.showcase.get();
                if(available==null){cancelLeg();stop();lastReport+=" · Showcase storage unavailable";return;}
                reviewed=bag;unavailable.clear();
                for(int dex=1;dex<=PogoFeedFilters.MAX_SPECIES_ID;dex++)
                    if(goal.targetSpecies(dex)&&!completed.get(dex)&&!available.get(dex))unavailable.set(dex);
                ownedSkips=unavailable.cardinality();
                if(ownedSkips>0)releaseFeed();
            }
            reviewCollection(feeds,bag);
            if(completed.cardinality()+ownedSkips>=collectionSize){
                finish(activity,"Collection hunt finished",now);return;
            }
        }
        if(automatic&&travel==Travel.FEED&&destination==null){
            travelNext(feeds,view,bag,System.currentTimeMillis());return;
        }
        if(pursuing(feeds,now,System.currentTimeMillis()))return;
        ArrayList<NearbyItem> matches=new ArrayList<>();
        NearbyData.NativeRow nearest=null;
        double best=Double.POSITIVE_INFINITY;int rank=-1;
        for(NearbyItem item:view.items){
            if(!item.isPokemon()||item.dexId()<=0||!wanted(feeds,item.dexId())||completed.get(item.dexId())||!accepts(item))continue;
            if(Hunt.matches(mask,item,bag,stale))matches.add(item);
            if(!automatic||view.state!=NearbyController.NativeState.READY||item.row==null)continue;
            NearbyData.NativeRow row=item.row.base;
            if(!sameSpawn(item)||!within(row)||tried.contains(row.encounterId)||!Hunt.candidate(mask,item,bag))continue;
            double distance=NearbyData.distanceMeters(Control.currentLatitude(),Control.currentLongitude(),row.lat,row.lon);
            int score=goal.priority(item.dexId());
            if(score>rank||score==rank&&distance<best){rank=score;best=distance;nearest=row;}
        }
        if(atStop()&&now-arrived>=STOP_WAIT_MS&&(nearest==null||Cooldown.remaining()>0)){
            run.empty(pin(destination),now);cancelLeg();report("No available Kecleon · searching");return;
        }
        if(!stops&&(mask&Hunt.ALERT)!=0)feeds.notifyMatches(view,matches);
        if(!automatic){report("Monitoring · "+matches.size()+" matches");return;}
        if(Cooldown.remaining()>0){pending=null;report("Cooldown · "+((Cooldown.remaining()+999)/1000)+"s");return;}
        if(nearest==null&&stops&&travel==Travel.LOCAL){report("Looking for loaded Kecleon");return;}
        if(nearest==null&&travel!=Travel.LOCAL){
            if(destination==null)travelNext(feeds,view,bag,System.currentTimeMillis());
            return;
        }
        if(nearest==null){report(view.state==NearbyController.NativeState.READY?"Searching within "+Hunt.RANGE+" m":"Waiting for wild Pokémon");return;}
        if(tried.size()>=LIMIT){automatic=false;report("Session full · monitoring only");return;}
        cancelLeg();target=nearest;session=view.session;id=nearest.encounterId;tried.add(id);
        request++;started=now;name=feeds.speciesName(nearest.speciesId);
        report("Checking "+name);
    }
    static synchronized String config(){
        if(target==null||!current()||!Control.automationReady()||!Control.nearby.current(session)
                ||SystemClock.elapsedRealtime()-started>TIMEOUT_MS)return null;
        if(!throwing&&(goal.expired(SystemClock.elapsedRealtime())||goal.needsStats()&&
                (!SessionStats.updateGoal(goal,SystemClock.elapsedRealtime())||goal.reached()))){
            resetTarget();report("Checking run limits");return null;
        }
        if(!throwing&&(!within(target)||!storageReady()||Cooldown.remaining()>0)){
            resetTarget();report("Conditions changed · checking again");return null;
        }
        return "S1|"+request+"|"+id+"|"+(throwing?1:0)+"|1|0|"+(goal.background?1:0)+(throwing?goal.berries(rare):"");
    }
    static synchronized boolean publish(JSONObject event){
        if(target==null||event.optLong("request")!=request)return false;
        if(!current())return true;
        String phase=event.optString("phase");
        switch(phase){
            case "shiny":case "keep":
                if(throwing)return true;
                run.checked();
                JSONArray iv=event.optJSONArray("iv");
                if(iv==null||iv.length()!=3||event.optBoolean("zorua")||event.optInt("species")!=target.speciesId
                        ||!goal.acceptsTraits(event.opt("background"),event.opt("mighty"))
                        ||!Hunt.confirmed(mask,target.speciesId,"shiny".equals(phase),iv.optInt(0,-1),iv.optInt(1,-1),iv.optInt(2,-1),PokemonDumpSettings.inventory())
                        ||config()==null||!conflict().isEmpty()){
                    report("Skipped "+name);break;
                }
                boolean perfect=iv.optInt(0)==15&&iv.optInt(1)==15&&iv.optInt(2)==15;
                verifiedShiny="shiny".equals(phase);verifiedPerfect=perfect;
                if(goal.objectives!=null){
                    pendingCredit=goal.objectives.matches(reviewed,target.speciesId,target.form,verifiedShiny,perfect);
                    if(pendingCredit==0){report("No missing goal matched");break;}
                }
                rare=perfect||"shiny".equals(phase)||Boolean.TRUE.equals(event.opt("background"))||Boolean.TRUE.equals(event.opt("mighty"));
                throwing=true;report("Catching "+name);return true;
            case "caught":
                if(!throwing)return true;
                caughtSpecies.set(target.speciesId);
                if(verifiedShiny)caughtShinies.set(target.speciesId);
                if(verifiedPerfect)caughtPerfect.set(target.speciesId);
                if(verifiedShiny&&verifiedPerfect)caughtShundos.set(target.speciesId);
                if(collectionSize>0)completed.set(target.speciesId);
                if(goal.objectives!=null)goal.objectives.caught(target.speciesId,pendingCredit);
                run.caught();goal.caught();report("Caught "+name);
                if(goal.objectives!=null||Hunt.usesStorage(mask)||collectionSize>0){previous=PokemonDumpSettings.inventory();refreshStorage=true;}
                break;
            case "checked":if(throwing)return true;run.checked();report("Skipped "+name);break;
            case "fled":case "missing":report(name+" got away");break;
            case "failed":case "error":
                if("failed".equals(phase)&&NO_BALLS.equals(event.optString("message"))){
                    outOfBalls=SystemClock.elapsedRealtime();nextBagRead=0;
                    cancelLeg();releaseFeed();report("Out of balls · paused until restocked");break;
                }
                automatic=false;report("Monitoring only · "+event.optString("message","Catch failed"));break;
            default:return true;
        }
        resetTarget();next=SystemClock.elapsedRealtime()+POLL_MS;
        return true;
    }
}
