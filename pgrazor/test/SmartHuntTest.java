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
        check(Control.nearby.accept("{session:"+Control.nearby.session()+",seq:"+(++seq)+",status:'"+(rows.isEmpty()?"empty":"ready")+"',rows:["+rows+"]}"),"snapshot");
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
    static void feed(double lat,long life){feed(lat,life,"88");}
    static void feed(double lat,long life,String encounter){
        NearbyData.ProviderRecord report=new NearbyData.ProviderRecord("Test","report",encounter,25,null,null,lat,2,
            NearbyData.Accuracy.EXACT,System.currentTimeMillis()+life,SystemClock.now,null);
        check(Control.nearby.acceptProvider(new NearbyData.ProviderSnapshot("Test",Control.nearby.session(),
            SystemClock.now,Control.currentLatitude(),2,2,null,java.util.Collections.singletonList(report))),"feed accepted");
    }
    static void depart(){tick();tick();tick();}
    static void runTravel(SmartHunt.Travel mode){
        SmartHunt.stop();Control.engine.stop();Control.engine.position(1,2);
        Control.nearby.clearProvider();Control.nearbyHunt=Hunt.ACTIVE|Hunt.SHINY;
        SmartHunt.start(Control.nearbyHunt,true,mode);
        snapshot("");feed(1.002,300000);
    }
    static void travel()throws Exception{
        runTravel(SmartHunt.Travel.LOCAL);tick();check(Control.jumps==0&&!Control.engine.walking,"local stays put");
        runTravel(SmartHunt.Travel.TELEPORT);
        Cooldown.away=600000;tick();check(Control.jumps==0,"cooldown exceeds lifetime");
        Cooldown.away=0;feed(1.002,1000);tick();check(Control.jumps==0,"expires before arrival");
        snapshot("");feed(1.002,300000);tick();check(Control.jumps==0&&SmartHunt.status().contains("Teleport"),"preview before moving");
        tick();tick();
        check(Control.jumps==1&&Control.currentLatitude()==1.002&&SmartHunt.config()==null,"feed directs movement only");
        snapshot("{species:25,id:'89',lat:1.002,lon:2}");tick();
        check(SmartHunt.config()==null,"wrong encounter at same pin");
        snapshot("{species:25,id:'88',lat:1.002,lon:2}");tick();
        long req=request();SmartHunt.publish(event(req,"shiny"));SmartHunt.publish(event(req,"caught"));
        tick();check(Control.jumps==1&&SmartHunt.config()==null,"no repeat");
        runTravel(SmartHunt.Travel.MIXED);depart();
        check(Control.engine.walking&&Control.engine.targetLatitude==1.002,"walk short leg");
        SmartHunt.stop();check(!Control.engine.walking,"stop releases own walk");
        runTravel(SmartHunt.Travel.WALK);depart();
        for(int i=0;i<700;i++)Control.engine.step(.25);
        check(!Control.engine.walking&&Math.abs(Control.currentLatitude()-1.002)<.00001,"walk arrived");
        snapshot("{species:25,id:'88',lat:1.002,lon:2}");tick();request();
        runTravel(SmartHunt.Travel.WALK);feed(1.002,30000);tick();check(!Control.engine.walking,"walk too slow");
        feed(1.002,300000);depart();Control.engine.walkTo(1.003,2);tick();
        check(Control.engine.walking&&Control.engine.targetLatitude==1.003,"replacement walk survives");
        runTravel(SmartHunt.Travel.MIXED);feed(1.01,300000);depart();
        check(Control.jumps==2,"mixed jumps farther");
        runTravel(SmartHunt.Travel.TELEPORT);tick();Control.nearby.clearProvider();tick();tick();
        check(Control.jumps==2,"withdrawn report cancels travel");
        runTravel(SmartHunt.Travel.TELEPORT);tick();Control.engine.input(1,0);tick();tick();
        check(Control.jumps==2&&SmartHunt.travel()==SmartHunt.Travel.LOCAL,"manual movement cancels travel");
        runTravel(SmartHunt.Travel.LOCAL);SmartHunt.start(Control.nearbyHunt,true,SmartHunt.Travel.LOCAL,1);
        snapshot("{species:25,id:'88',lat:1.0001,lon:2}");tick();req=request();
        SmartHunt.publish(event(req,"shiny"));SmartHunt.publish(event(req,"caught"));tick();
        check(!SmartHunt.running(),"collection stops on confirmed goal");
        runTravel(SmartHunt.Travel.TELEPORT);feed(1.012,300000,null);depart();
        check(Control.jumps==3,"reports without an encounter ID can guide travel");
        snapshot("{species:25,id:'88',lat:1.012,lon:2}");tick();req=request();
        SmartHunt.publish(event(req,"checked"));
        snapshot("");feed(1.022,300000,null);depart();
        check(Control.jumps==3,"second leg cannot drift outside original radius");
        snapshot("");feed(1.015,300000,null);depart();
        check(Control.jumps==4,"another reachable sighting starts the next leg automatically");
        runTravel(SmartHunt.Travel.TELEPORT);tick();SmartHunt.stop();tick();tick();
        check(Control.jumps==4,"stop during countdown cancels departure");
        SmartHunt.stop();
    }
    static void stockPause()throws Exception{
        SmartHunt.stop();Control.engine.position(1,2);
        start(0,true);snapshot("{species:25,id:'88',lat:1,lon:2}");tick();
        long req=request();SmartHunt.publish(event(req,"keep"));
        SmartHunt.publish(event(req,"failed").put("message","No Poké, Great or Ultra Balls left"));
        snapshot("{species:25,id:'188',lat:1,lon:2}");tick();tick();
        check(SmartHunt.automatic()&&SmartHunt.config()==null&&Control.bagReads==1&&Control.spinning,"pause, throttle inventory and do not throw");
        Control.restock=SystemClock.now;tick();
        check(!Control.spinning&&SmartHunt.config()!=null&&SmartHunt.config().contains("|188|"),"fresh stock resumes matching");
        SmartHunt.stop();
    }
    static void longRuns()throws Exception{
        HuntRun run=new HuntRun(0,0);
        java.util.HashSet<String> tried=new java.util.HashSet<>();
        for(int i=0;i<HuntRun.MAX_CHECKS;i++){
            String id="id"+i;
            run.visit(id,id,2000+i);tried.add(id);run.caught();
        }
        check(!run.space(1999,tried),"keep active reports at capacity");
        check(run.space(2000,tried)&&!tried.contains("id0")&&tried.contains("id1"),"only expired reports retire");
        run.visit("next","next",9999);
        check(run.size()==4097&&run.progress().contains("4096 caught"),"continue past 4096 without losing counts");
        SmartHunt.stop();Control.engine.position(1,2);
        java.util.BitSet targets=new java.util.BitSet();targets.set(7);
        HuntGoal goal=new HuntGoal(SystemClock.now,0,0,0,0,0);
        goal.medal("Storage",targets,0);
        check(SmartHunt.startCollection(goal,Hunt.ACTIVE|Hunt.MISSING),"direct collection start");
        Hunt.Inventory inventory=new Hunt.Inventory();
        check(inventory.accept(0,1,true,new org.json.JSONArray("[{dex:7,atk:1,def:1,hp:1}]")),"owned target");
        inventory.captured=14;PokemonDumpSettings.bag=inventory;
        snapshot("");tick();
        check(!SmartHunt.running()&&SmartHunt.summary().contains("1 already owned"),"no lookup when storage already covers collection");
    }
    static void objectives()throws Exception{
        SmartHunt.stop();
        Hunt.Inventory bag=new Hunt.Inventory();
        check(bag.accept(0,1,true,new org.json.JSONArray("[{dex:25,atk:15,def:15,hp:15,shiny:false,form:null},{dex:1,atk:0,def:0,hp:0,shiny:true,form:'ONE_OLD'}]")),"goal inventory");
        bag.readForms(new JSONObject().put("77","PIKACHU_NEW").put("2","ONE_OLD").put("3","ONE_NEW"));
        bag.captured=System.currentTimeMillis();
        Hunt.Objectives all=new Hunt.Objectives();
        all.add(25,Hunt.Objectives.SPARKLE);
        all.add(25,Hunt.Objectives.SPARKLE);
        all.add(25,Hunt.Objectives.SHUNDO);
        all.add(25,Hunt.Objectives.ALTERNATE);
        all.add(1,Hunt.Objectives.NEW_FORM);
        all.refresh(bag);
        check(all.open==4&&all.overlap==1&&all.targets.cardinality()==2,"deduplicate overlapping goals");
        check(all.matches(bag,1,2,false,false)==0&&all.matches(bag,1,3,false,false)!=0,"distinct alternate forms");
        check(all.matches(bag,25,0,false,false)==0&&all.matches(bag,25,999,false,false)==0,"unknown or ordinary forms cannot qualify");
        check(all.matches(bag,25,77,false,false)==Hunt.Objectives.ALTERNATE,"ordinary alternate independent of shiny rule");
        check(all.matches(bag,25,null,true,false)==Hunt.Objectives.SPARKLE,"shiny alone does not complete shundo");
        all.caught(1,Hunt.Objectives.NEW_FORM);
        Control.engine.position(1,2);
        HuntGoal plan=new HuntGoal(SystemClock.now,0,0,0,0,0);
        plan.medal("Saved collection goals",all.targets,0);plan.objectives=all;
        PogoFeedClient.form=77;
        check(SmartHunt.startObjectives(plan),"start combined goals");
        PokemonDumpSettings.bag=bag;
        for(int i=0;i<100&&Control.currentLatitude()!=1.06;i++){snapshot("");tick();Thread.sleep(10);}
        check(Control.currentLatitude()==1.06,"feed travel for alternate form");
        snapshot("{species:25,id:'99',form:2,lat:1.06,lon:2}");tick();
        check(SmartHunt.config()==null,"mismatched form rejected");
        snapshot("{species:25,id:'99',form:77,lat:1.06,lon:2}");tick();
        check(SmartHunt.config()!=null,"matching feed and map form");
        long req=Long.parseLong(SmartHunt.config().split("[|]")[1]);
        SmartHunt.publish(event(req,"shiny"));SmartHunt.publish(event(req,"caught"));SmartHunt.publish(event(req,"caught"));
        check(all.earned==4,"one catch credited to three goals exactly once");
        PokemonDumpSettings.bag=new Hunt.Inventory();PokemonDumpSettings.bag.captured=System.currentTimeMillis();
        snapshot("");tick();
        check(!SmartHunt.running()&&all.open==0,"completed goals cannot repeat with delayed inventory");
        PogoFeedClient.form=0;PokemonDumpSettings.bag=null;
    }
    static void medals()throws Exception{
        SmartHunt.stop();Control.engine.position(1,2);
        Control.nearbyHunt=Hunt.MISSING;
        java.util.BitSet species=new java.util.BitSet();
        species.set(25);
        HuntGoal fan=new HuntGoal(SystemClock.now,0,0,0,0,0);
        fan.medal("Pikachu Fan · Bronze",species,0);
        int[] saved={2};
        fan.checkpoint(2,n->saved[0]=n);
        species.clear();
        check(fan.targetSpecies(25)&&!fan.targetSpecies(2),"independent medal targets");
        check(SmartHunt.startMedal(fan,1)&&!SmartHunt.startMedal(fan,1),"single medal run");
        for(int i=0;i<100&&Control.currentLatitude()!=1.06;i++){snapshot("");tick();Thread.sleep(10);}
        check(PogoFeedClient.query.getSpeciesList().equals(java.util.Collections.singletonList(25)),"feed uses only medal species");
        snapshot("{species:25,id:'99',lat:1.06,lon:2}");tick();
        check(SmartHunt.config()!=null&&SmartHunt.config().contains("|99|0|"),"confirm medal encounter ID");
        long req=Long.parseLong(SmartHunt.config().split("[|]")[1]);
        SmartHunt.publish(event(req,"keep"));tick();
        check(SmartHunt.running()&&SmartHunt.status().contains("Pikachu Fan"),"encounter alone never credits medal");
        check(saved[0]==2,"no medal progress on a throw");
        SmartHunt.publish(event(req,"caught"));SmartHunt.publish(event(req,"caught"));tick();
        check(saved[0]==3,"one saved increment for one confirmed catch");
        check(!SmartHunt.running()&&Control.nearbyHunt==Hunt.MISSING,"stop on confirmed goal, keep saved rules");
        int before=Control.jumps;
        HuntGoal show=new HuntGoal(SystemClock.now,0,0,0,0,0);
        species.set(25);show.medal("Showcases",species,HuntGoal.XXL);species.clear();
        show.showcase=java.util.BitSet::new;
        check(SmartHunt.startShowcase(show),"start size run");
        snapshot("");tick();
        check(SmartHunt.running()&&Control.jumps==before,"wait for live inventory");
        PokemonDumpSettings.bag=new Hunt.Inventory();PokemonDumpSettings.bag.captured=System.currentTimeMillis()-HuntGoal.FRESH_MS;
        snapshot("");tick();
        check(SmartHunt.running()&&Control.jumps==before,"expired inventory does not authorize a trip");
        PokemonDumpSettings.bag=new Hunt.Inventory();PokemonDumpSettings.bag.captured=System.currentTimeMillis();
        snapshot("");tick();
        check(!SmartHunt.running()&&Control.jumps==before,"updated inventory cancels obsolete size run");
        Control.engine.position(1,2);
        species.set(25);species.set(1);
        show.medal("Showcases",species,HuntGoal.XXL);
        show.showcase=()->(java.util.BitSet)species.clone();
        PogoFeedClient.feedSize=HuntGoal.XXL;
        check(SmartHunt.startShowcase(show)&&SmartHunt.huntingShowcases(),"multi-species size hunt");
        PokemonDumpSettings.bag=new Hunt.Inventory();PokemonDumpSettings.bag.captured=System.currentTimeMillis();
        for(int i=0;i<100&&Control.currentLatitude()!=1.06;i++){snapshot("");tick();Thread.sleep(10);}
        check(Control.currentLatitude()==1.06&&PogoFeedClient.query.isFilterXxl(),"size report starts travel");
        snapshot("{species:25,id:'99',lat:1.06,lon:2}");tick();
        check(SmartHunt.config()!=null,"size hunt confirms local arrival");
        req=Long.parseLong(SmartHunt.config().split("[|]")[1]);
        SmartHunt.publish(event(req,"keep"));SmartHunt.publish(event(req,"caught"));
        snapshot("");tick();
        check(SmartHunt.running()&&SmartHunt.config()==null,"rescan after catch");
        species.clear(1);
        PokemonDumpSettings.bag=new Hunt.Inventory();PokemonDumpSettings.bag.captured=System.currentTimeMillis();
        snapshot("");tick();
        check(!SmartHunt.running(),"skip new spare and do not repeat caught species");
        PogoFeedClient.feedSize=0;species.clear();PokemonDumpSettings.bag=null;
        for(int size:new int[]{1,5}){
            HuntGoal plan=new HuntGoal(SystemClock.now,0,0,0,0,0);
            plan.medal("size medal",species,size);
            check(plan.targetSize(size)&&!plan.targetSize(6-size)&&!plan.targetSize(-1),"size must match");
            int reveals=PogoFeedClient.reveals;
            check(SmartHunt.startMedal(plan,1),"size hunt");
            for(int i=0;i<100&&!SmartHunt.status().contains("0 matching reports");i++){snapshot("");tick();Thread.sleep(10);}
            check(PogoFeedClient.query.isFilterXxs()==(size==1)&&PogoFeedClient.query.isFilterXxl()==(size==5)
                &&PogoFeedClient.reveals==reveals,"unknown size skipped before lookup");
            SmartHunt.stop();
        }
        HuntGoal collector=new HuntGoal(SystemClock.now,0,0,0,0,0);
        collector.medal("Collector · Gold",species,0);
        collector.collector(new int[]{2000});
        check(collector.observeCaught(SystemClock.now,SystemClock.now,499),"fresh collector sample");
        collector.caught();
        check(!collector.reached(),"do not stop at Silver for a Gold target");
        check(collector.observeCaught(SystemClock.now,SystemClock.now,2000)&&collector.reached(),"selected tier reached");
    }
    static void moonani()throws Exception{
        long date=java.time.Instant.parse("2027-01-01T13:05:00Z").toEpochMilli();
        String page="Server Time: <b>2027-01-01 20:05:00</b><th>Quest</th>";
        String row="<tr><!--<td>2</td><td>hidden</td>--><td>Icon</td><td>352</td><td>Kecleon</td>"
            +"<td><button data-clipboard-text=\"1.060000,2.000000\"></button></td>"
            +"<td>2027-01-01 19:35:00</td><td>2027-01-01 20:35:00</td><td>sg</td></tr>";
        List<NearbyItem> parsed=Moonani.parse(page+row+row+row.replace("1.060000","95.000000")
            +row.replace("1.060000","1.100000").replace("20:35","20:00")
            +row.replace("1.060000","1.200000").replace("19:35","20:30")
            +row.replace("1.060000","1.300000").replace("Kecleon","Quest"),date,date);
        check(parsed.size()==1&&parsed.get(0).fort.kecleonUntil==date+1800000,"Moonani server time, active stops and deduplication");
        try{Moonani.parse(page+row,date,date+300000);throw new AssertionError("stale page");}
        catch(java.io.IOException expected){}
        long now=System.currentTimeMillis();
        java.text.SimpleDateFormat fmt=new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss",java.util.Locale.US);
        fmt.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
        byte[] html=(page.replace("2027-01-01 20:05:00",fmt.format(now))
            +row.replace("2027-01-01 19:35:00",fmt.format(now-60000)).replace("2027-01-01 20:35:00",fmt.format(now+60000)))
            .getBytes("UTF-8");
        java.net.URL.setURLStreamHandlerFactory(protocol->!"https".equals(protocol)?null:new java.net.URLStreamHandler(){
            protected java.net.URLConnection openConnection(java.net.URL url){
                return new java.net.HttpURLConnection(url){
                    public boolean usingProxy(){return false;}
                    public void connect(){}
                    public void disconnect(){}
                    public int getResponseCode(){return url.toString().equals("https://moonani.com/PokeList/quest.php")?200:404;}
                    public long getDate(){return now;}
                    public java.io.InputStream getInputStream(){return new java.io.ByteArrayInputStream(html);}
                };
            }
        });
        Control.engine.position(1,2);Control.nearby.clearProvider();
        int jumps=Control.jumps;
        Cooldown.away=120000;
        check(SmartHunt.startStops(SmartHunt.Travel.FEED),"start Moonani");
        for(int i=0;i<100&&!SmartHunt.status().contains("reachable stop");i++){
            snapshot("");tick();Thread.sleep(10);
        }
        check(SmartHunt.status().contains("reachable stop")&&Control.jumps==jumps,"Moonani cooldown beyond expiry blocks travel");
        Cooldown.away=0;
        for(int i=0;i<100&&!SmartHunt.atStop();i++){
            snapshot("{species:352,id:'42',lat:1,lon:2}");tick();Thread.sleep(10);
        }
        check(Control.jumps==jumps+1&&SmartHunt.atStop()&&SmartHunt.config()==null,"Moonani worldwide stop outranks local spawn");
        snapshot("");tick();
        check(SmartHunt.status().contains("Tap Kecleon off Moonani"),"ask for release at Moonani stop");
        SmartHunt.skipStop();depart();
        check(!SmartHunt.atStop()&&Control.jumps==jumps+1,"skipped Moonani report stays skipped");
        SmartHunt.stop();
    }
    static void kecleon()throws Exception{
        SmartHunt.stop();Control.engine.stop();Control.engine.position(1,2);Control.nearby.clearProvider();
        Control.nearbyHunt=Hunt.MISSING;int before=Control.jumps;
        check(SmartHunt.startStops(SmartHunt.Travel.TELEPORT),"start stop hunt");
        snapshot("{species:25,id:'12',lat:1,lon:2}");
        NearbyItem.Fort stop=new NearbyItem.Fort(NearbyItem.Fort.Type.STOP,1.002,2,"LivePokeMap");
        stop.id="stop:1";stop.name="Park";stop.kecleonUntil=System.currentTimeMillis()+600000;
        Control.nearby.acceptProvider(new NearbyData.ProviderSnapshot("LivePokeMap",Control.nearby.session(),
            SystemClock.now,1,2,2,null,java.util.Collections.emptyList(),java.util.Collections.singletonList(stop)));
        depart();
        check(Control.jumps==before+1&&SmartHunt.atStop()&&SmartHunt.config()==null,"travel without throwing at a stop");
        snapshot("{species:25,id:'88',lat:1.002,lon:2}");tick();
        check(SmartHunt.config()==null&&SmartHunt.status().contains("Tap Kecleon"),"ignore unrelated encounters");
        SystemClock.now+=46000;
        snapshot("{species:352,id:'88',lat:1.002,lon:2}");tick();
        check(SmartHunt.config()!=null,"released Kecleon on first tick back takes priority over stop timeout");
        long req=request();
        SmartHunt.publish(event(req,"keep").put("species",352));
        check(SmartHunt.config().endsWith("|88|1|1|0|0"),"verified Kecleon throw");
        SmartHunt.publish(event(req,"caught"));tick();
        check(SmartHunt.status().contains("1 caught")&&!SmartHunt.atStop(),"no repeat stop");
        SmartHunt.stop();check(Control.nearbyHunt==Hunt.MISSING,"preserve hunt filters");
        SmartHunt.startStops(SmartHunt.Travel.WALK);
        snapshot("");
        check(Control.nearby.acceptProvider(new NearbyData.ProviderSnapshot("LivePokeMap",Control.nearby.session(),
            SystemClock.now,1,2,2,null,java.util.Collections.emptyList(),java.util.Collections.singletonList(stop))),"refresh after release");
        tick();check(SmartHunt.atStop()&&!Control.engine.walking,"stop already within reach");
        long skipped=SmartHunt.currentStop();
        SmartHunt.skipStop(skipped);
        stop.kecleonUntil+=1500;
        check(Control.nearby.acceptProvider(new NearbyData.ProviderSnapshot("LivePokeMap",Control.nearby.session(),
            SystemClock.now,1,2,2,null,java.util.Collections.emptyList(),java.util.Collections.singletonList(stop))),"updated expiry");
        tick();check(!SmartHunt.atStop(),"expiry correction cannot revive a skipped stop");
        SmartHunt.stop();SmartHunt.startStops(SmartHunt.Travel.WALK);
        snapshot("");tick();SmartHunt.skipStop(skipped);
        check(SmartHunt.atStop(),"old dialog cannot skip a new visit");
        SystemClock.now+=46000;snapshot("");tick();
        check(!SmartHunt.atStop()&&SmartHunt.config()==null,"empty stop times out without a throw");
        for(int attempt=1;attempt<=HuntRun.MAX_VISITS;attempt++){
            SystemClock.now+=HuntRun.RETRY_MS-3000;snapshot("");
            check(Control.nearby.acceptProvider(new NearbyData.ProviderSnapshot("LivePokeMap",Control.nearby.session(),
                SystemClock.now,1,2,2,null,java.util.Collections.emptyList(),java.util.Collections.singletonList(stop))),"fresh live stop");
            tick();check(!SmartHunt.atStop(),"fresh feed cannot bypass delay");
            tick();tick();
            check(SmartHunt.atStop()==(attempt<HuntRun.MAX_VISITS),"stop retry limit");
            SystemClock.now+=46000;snapshot("");tick();
        }
        SmartHunt.stop();SmartHunt.startStops(SmartHunt.Travel.TELEPORT);
        stop.kecleonUntil=System.currentTimeMillis()-1;
        snapshot("");Control.nearby.acceptProvider(new NearbyData.ProviderSnapshot("LivePokeMap",Control.nearby.session(),
            SystemClock.now,1,2,2,null,java.util.Collections.emptyList(),java.util.Collections.singletonList(stop)));
        depart();check(!SmartHunt.atStop()&&Control.jumps==before+1,"expired report ignored");
        SmartHunt.stop();
    }
    static void limits(String local)throws Exception{
        Control.engine.position(1,2);Control.nearby.clearProvider();
        start(Hunt.SHINY,true);
        SmartHunt.start(Control.nearbyHunt,true,SmartHunt.Travel.LOCAL,0,1,0);
        snapshot(local);tick();long req=request();
        SmartHunt.publish(event(req,"shiny"));SmartHunt.publish(event(req,"shiny"));
        SmartHunt.publish(event(req,"checked"));tick();
        check(SmartHunt.busy()&&SmartHunt.status().contains("1/1 checked"),"last check can still throw once");
        SmartHunt.publish(event(req,"caught"));tick();
        check(!SmartHunt.running()&&SmartHunt.checkLimit()==0,"check limit stops after final throw");
        start(Hunt.SHINY,true);
        SmartHunt.start(Control.nearbyHunt,true,SmartHunt.Travel.LOCAL,0,0,1);
        snapshot(local);tick();req=request();SmartHunt.publish(event(req,"keep"));
        tick();check(SmartHunt.running(),"rejected encounter does not count as a catch");
        snapshot(local.replace("88","89"));tick();
        req=Long.parseLong(SmartHunt.config().split("[|]")[1]);
        SmartHunt.publish(event(req,"shiny"));SmartHunt.publish(event(req,"caught"));
        check(!SmartHunt.publish(event(req,"caught")),"duplicate ignored");
        SmartHunt.goal().dailies=1;Control.mapReady=false;tick();
        check(SmartHunt.running()&&SmartHunt.config()==null&&EzDailies.starts==0,"wait for map before handoff");
        Control.mapReady=true;tick();tick();
        check(EzDailies.starts==1&&SmartHunt.summary().contains("Dailies started"),"hand off exactly once");
        start(Hunt.SHINY,true);SmartHunt.goal().dailies=1;SmartHunt.stop();tick();
        check(EzDailies.starts==1,"manual stop cancels handoff");
        tick();check(!SmartHunt.running(),"confirmed catch ends run");
        start(Hunt.SHINY,true);
        SmartHunt.start(Control.nearbyHunt,true,SmartHunt.Travel.LOCAL,0,1,0);
        snapshot(local);tick();SmartHunt.publish(event(request(),"checked"));tick();
        check(!SmartHunt.running(),"skipped check ends run");
    }
    static void priority(){
        runTravel(SmartHunt.Travel.TELEPORT);depart();
        snapshot("");tick();SystemClock.now+=16000;snapshot("");tick();
        SystemClock.now+=HuntRun.RETRY_MS;Control.engine.position(1,2);snapshot("");
        long expiry=System.currentTimeMillis()+300000;
        NearbyData.ProviderRecord retry=new NearbyData.ProviderRecord("Test","report","88",25,null,null,1.002,2,
            NearbyData.Accuracy.EXACT,expiry,SystemClock.now,null);
        NearbyData.ProviderRecord fresh=new NearbyData.ProviderRecord("Test","other","89",25,null,null,1.004,2,
            NearbyData.Accuracy.EXACT,expiry,SystemClock.now,null);
        check(Control.nearby.acceptProvider(new NearbyData.ProviderSnapshot("Test",Control.nearby.session(),
            SystemClock.now,1,2,2,null,java.util.Arrays.asList(retry,fresh))),"retry candidates accepted");
        depart();check(Control.currentLatitude()==1.004,"prefer a fresh reachable target over an empty pin");
        SmartHunt.stop();
    }
    static void expirySlack(){
        runTravel(SmartHunt.Travel.TELEPORT);
        long now=System.currentTimeMillis();
        NearbyData.ProviderRecord near=new NearbyData.ProviderRecord("Test","near","88",25,null,null,1.002,2,
            NearbyData.Accuracy.EXACT,now+30000,SystemClock.now,null);
        NearbyData.ProviderRecord far=new NearbyData.ProviderRecord("Test","far","89",25,null,null,1.004,2,
            NearbyData.Accuracy.EXACT,now+300000,SystemClock.now,null);
        check(Control.nearby.acceptProvider(new NearbyData.ProviderSnapshot("Test",Control.nearby.session(),
            SystemClock.now,1,2,2,null,java.util.Arrays.asList(near,far))),"slack candidates accepted");
        depart();check(Control.currentLatitude()==1.004,"prefer more remaining time after travel");
        SmartHunt.stop();
        runTravel(SmartHunt.Travel.TELEPORT);
        now=System.currentTimeMillis();
        near=new NearbyData.ProviderRecord("Test","near","88",25,null,null,1.002,2,
            NearbyData.Accuracy.EXACT,now+300000,SystemClock.now,null);
        far=new NearbyData.ProviderRecord("Test","far","89",25,null,null,1.004,2,
            NearbyData.Accuracy.EXACT,now+300000,SystemClock.now,null);
        check(Control.nearby.acceptProvider(new NearbyData.ProviderSnapshot("Test",Control.nearby.session(),
            SystemClock.now,1,2,2,null,java.util.Arrays.asList(near,far))),"equal slack candidates accepted");
        depart();check(Control.currentLatitude()==1.002,"shorter distance breaks equal slack");
        SmartHunt.stop();
        runTravel(SmartHunt.Travel.TELEPORT);
        now=System.currentTimeMillis();
        near=new NearbyData.ProviderRecord("Test","near","88",25,null,null,1.002,2,
            NearbyData.Accuracy.EXACT,now+1000,SystemClock.now,null);
        far=new NearbyData.ProviderRecord("Test","far","89",25,null,null,1.004,2,
            NearbyData.Accuracy.EXACT,now+300000,SystemClock.now,null);
        check(Control.nearby.acceptProvider(new NearbyData.ProviderSnapshot("Test",Control.nearby.session(),
            SystemClock.now,1,2,2,null,java.util.Arrays.asList(near,far))),"expiring candidates accepted");
        depart();check(Control.currentLatitude()==1.004,"nearer expiring report never wins");
        SmartHunt.stop();
    }
    static void farming(){
        runTravel(SmartHunt.Travel.WALK);
        SmartHunt.start(Control.nearbyHunt,true,SmartHunt.Travel.WALK,0,0,0,new HuntGoal(SystemClock.now,0,1,0,0,0));
        depart();check(!Control.engine.walking,"do not depart if run ends before arrival");
        runTravel(SmartHunt.Travel.WALK);depart();
        SystemClock.now+=16000;Control.engine.step(.25);snapshot("");tick();
        check(Control.engine.walking,"a progressing walk survives the stall window");
        SystemClock.now+=16000;snapshot("");tick();
        check(!Control.engine.walking&&SmartHunt.status().contains("stalled"),"release stalled walk");
        snapshot("");feed(1.002,300000);depart();
        check(!Control.engine.walking,"stalled pin backs off");
        snapshot("");feed(1.003,300000,"89");depart();
        check(Control.engine.walking&&Control.engine.targetLatitude==1.003,"automatic recovery chooses a new pin "+SmartHunt.status());
        SmartHunt.stop();
        runTravel(SmartHunt.Travel.WALK);
        SessionStats.earned=400;
        SmartHunt.start(Control.nearbyHunt,true,SmartHunt.Travel.WALK,0,0,0,new HuntGoal(SystemClock.now,0,0,100,0,0));
        long expiry=System.currentTimeMillis()+1200000;
        NearbyData.ProviderRecord far=new NearbyData.ProviderRecord("Test","far","88",415,null,null,1.011,2,
            NearbyData.Accuracy.EXACT,expiry,SystemClock.now,null);
        NearbyData.ProviderRecord close=new NearbyData.ProviderRecord("Test","close","89",2,null,null,1.001,2,
            NearbyData.Accuracy.EXACT,expiry,SystemClock.now,null);
        check(Control.nearby.acceptProvider(new NearbyData.ProviderSnapshot("Test",Control.nearby.session(),
            SystemClock.now,1,2,2,null,java.util.Arrays.asList(far,close))),"dust candidates accepted");
        depart();check(Control.engine.walking&&Control.engine.targetLatitude==1.001,"prefer more bonus dust per travel time");
        SmartHunt.stop();SessionStats.earned=Double.NaN;
    }
    static NearbyData.ProviderRecord pin(String id,double lat,long lifetime,NearbyData.Accuracy accuracy){
        return new NearbyData.ProviderRecord("Test","pin"+id,id,2,null,null,lat,2,accuracy,
            System.currentTimeMillis()+lifetime,SystemClock.now,null);
    }
    static void cluster(){
        for(int i=0;i<5;i++){
            runTravel(SmartHunt.Travel.TELEPORT);
            SessionStats.earned=0;
            SmartHunt.start(Control.nearbyHunt,true,SmartHunt.Travel.TELEPORT,0,0,0,new HuntGoal(SystemClock.now,i==3?470:0,0,100,0,0));
            NearbyData.ProviderRecord single=pin("88",1.002,60000,NearbyData.Accuracy.EXACT);
            NearbyData.ProviderRecord anchor=pin("89",1.004,60000,NearbyData.Accuracy.EXACT);
            NearbyData.ProviderRecord extra=pin(i==4?"89":"90",1.0045,i==1?1000:60000,
                i==2?NearbyData.Accuracy.CELL_APPROXIMATE:NearbyData.Accuracy.EXACT);
            check(Control.nearby.acceptProvider(new NearbyData.ProviderSnapshot("Test",Control.nearby.session(),
                SystemClock.now,1,2,2,null,java.util.Arrays.asList(single,anchor,extra))),"area candidates accepted");
            tick();
            check(SmartHunt.status().contains("2 nearby matches")==(i==0),"only eligible distinct pins contribute "+i);
            tick();tick();
            check(Control.currentLatitude()==(i==0?1.004:1.002)&&SmartHunt.config()==null,"travel to an actual report, never catch a feed "+i);
            SmartHunt.stop();
        }
        SessionStats.earned=Double.NaN;
    }
    static void delayedStorage(String local)throws Exception{
        Control.engine.position(1,2);Control.nearby.clearProvider();
        for(int rule:new int[]{Hunt.PERFECT|Hunt.SKIP_PERFECT,Hunt.SHINY|Hunt.MISSING_SHINY}){
            start(rule,true);
            PokemonDumpSettings.bag=new Hunt.Inventory();PokemonDumpSettings.bag.captured=8;
            snapshot(local);tick();long id=request();
            SmartHunt.publish(event(id,(rule&Hunt.SHINY)!=0?"shiny":"keep"));SmartHunt.publish(event(id,"caught"));
            PokemonDumpSettings.bag=new Hunt.Inventory();PokemonDumpSettings.bag.captured=9;
            snapshot(local.replace("88","89"));tick();
            check(SmartHunt.config()==null,"confirmed collection catch wins over lagging inventory");
        }
        start(Hunt.SHINY|Hunt.PERFECT|Hunt.SKIP_SHUNDO,true);
        PokemonDumpSettings.bag=new Hunt.Inventory();PokemonDumpSettings.bag.captured=10;
        snapshot(local);tick();long req=request();
        SmartHunt.publish(event(req,"shiny"));SmartHunt.publish(event(req,"caught"));
        PokemonDumpSettings.bag=new Hunt.Inventory();PokemonDumpSettings.bag.captured=11;
        snapshot(local.replace("88","89"));tick();
        check(SmartHunt.config()==null,"confirmed Shundo excluded while the refreshed inventory lags");
        SmartHunt.start(Control.nearbyHunt,true);tick();
        check(SmartHunt.config()==null,"apply keeps confirmed Shundos");
        start(Hunt.SHINY|Hunt.PERFECT|Hunt.SKIP_SHUNDO,true);
        snapshot(local);tick();check(SmartHunt.config()==null,"new session waits for fresh storage");
        int scans=PokemonDumpSettings.scans;
        SystemClock.now+=60000;PokemonDumpSettings.exporting=true;snapshot(local);tick();
        check(PokemonDumpSettings.scans==scans&&SmartHunt.config()==null,"retry waits for export");
        PokemonDumpSettings.exporting=false;tick();tick();
        check(PokemonDumpSettings.scans==scans+1&&SmartHunt.config()==null,"automatic retry waits for replacement inventory");
        PokemonDumpSettings.bag=new Hunt.Inventory();PokemonDumpSettings.bag.captured=12;
        tick();request();
        SmartHunt.stop();
    }
    static void traits(String local)throws Exception{
        Control.engine.position(1,2);Control.nearby.clearProvider();
        for(int i=0;i<4;i++){
            start(0,true);
            HuntGoal filter=new HuntGoal(SystemClock.now,0,0,0,0,0);
            filter.mighty=filter.background=i<3;filter.adaptiveBerries=true;
            SmartHunt.start(Control.nearbyHunt,true,SmartHunt.Travel.LOCAL,0,0,0,filter);
            snapshot(local);tick();
            String config=SmartHunt.config();
            check(config.endsWith(i<3?"|0|1|0|1":"|0|1|0|0"),"background gate on initial request");
            long req=Long.parseLong(config.split("[|]")[1]);
            JSONObject result=event(req,"keep").put("iv",new org.json.JSONArray("[1,2,3]"));
            if(i==1)result.put("background","true").put("mighty",true);
            if(i==2)result.put("background",true).put("mighty",true);
            SmartHunt.publish(result);
            if(i<2)check(SmartHunt.config()==null,"missing or malformed evidence skips without spending");
            else check(SmartHunt.config().endsWith(i==2?"|1|1|0|1|B=706,701":"|1|1|0|0|B=708,705"),"automatic berry priority");
            SmartHunt.stop();
        }
    }
    static void goals(String local)throws Exception{
        HuntGoal medal=new HuntGoal(10,0,0,0,0,0);
        medal.collector(new int[]{30,500,2000,50000});
        check(!medal.observeCaught(10,9,28)&&medal.observeCaught(11,11,28),"current account reading");
        medal.caught();
        check(medal.observeCaught(12,12,29)&&!medal.reached(),"lifetime update cannot double count catch");
        medal.caught();check(medal.reached(),"stop on confirmed final catch before delayed reading");
        check(!medal.observeCaught(13,13,27),"counter rollback");
        MultiAccount.active=true;check(!SmartHunt.conflict().isEmpty(),"avoid account switch");MultiAccount.active=false;
        HuntGoal bounds=new HuntGoal(0,100,1,100,3,5);
        check(bounds.contains(100)&&!bounds.contains(101)&&!bounds.contains(Double.NaN),"bounded area");
        check(bounds.variant(3,5)&&!bounds.variant(null,5)&&!bounds.variant(3,4),"exact variant");
        check(!bounds.expired(59999)&&bounds.expired(60000),"deadline boundary");
        check(!bounds.observe(150000,1,200)&&!bounds.observe(2,2,Double.NaN),"stale or missing balance");
        check(bounds.observe(5,5,500)&&!bounds.reached()&&!bounds.observe(6,6,400),"baseline and rollback");
        check(bounds.observe(7,7,600)&&bounds.reached()&&bounds.priority(415)>bounds.priority(25),"measured gain");
        runTravel(SmartHunt.Travel.TELEPORT);
        SmartHunt.start(Control.nearbyHunt,true,SmartHunt.Travel.TELEPORT,0,0,0,new HuntGoal(SystemClock.now,100,1,0,0,0));
        int jumps=Control.jumps;depart();check(jumps==Control.jumps,"outside user radius");
        Control.ready=false;SystemClock.now+=60000;tick();check(!SmartHunt.running(),"timer stops while waiting for readiness");
        Control.ready=true;
        start(Hunt.SHINY,true);
        SmartHunt.start(Control.nearbyHunt,true,SmartHunt.Travel.LOCAL,0,0,0,new HuntGoal(SystemClock.now,0,0,100,0,0));
        snapshot(local);tick();check(SmartHunt.config()==null,"wait for baseline");
        SessionStats.earned=400;tick();long req=request();
        SmartHunt.publish(event(req,"shiny"));SessionStats.earned=500;
        SmartHunt.publish(event(req,"caught"));tick();
        check(!SmartHunt.running()&&SmartHunt.summary().contains("100/100 dust"),"goal ends before next catch");
    }
    static void presets(){
        HuntPreset original=new HuntPreset("25,415","25",true,true,Hunt.ACTIVE|Hunt.SHINY|Hunt.PERFECT|Hunt.SKIP_SHUNDO,40,1);
        HuntPreset loaded=HuntPreset.decode(original.encode());
        check(loaded.mask==original.mask&&loaded.each&&loaded.focus&&loaded.checks==40&&loaded.catches==1
            &&loaded.targets.equals("25,415")&&loaded.excluded.equals("25"),"preset round trip");
        check(HuntPreset.decode("1|1|0|0|0|0||").excluded.isEmpty(),"unrestricted preset");
        check(HuntPreset.validName("Weekend ✨")&&!HuntPreset.validName(" ")&&!HuntPreset.validName("two\nlines"),"preset names");
        for(String bad:new String[]{"","2|1|0|0|0|0||","1|1|2|0|0|0||","1|1|0|1|0|0||","1|1|1|0|0|0|25|25",
                "1|1|0|0|1|2||","1|1|0|0|0|4097||","1|8193|0|0|0|0||","1|49|0|0|0|0||","1|1|0|0|0|0||25,25"}){
            try{HuntPreset.decode(bad);throw new AssertionError("invalid preset "+bad);}
            catch(IllegalArgumentException expected){}
        }
    }
    static void collectionFinish(String local)throws Exception{
        SmartHunt.stop();Control.engine.position(1,2);Control.nearby.clearProvider();
        java.util.LinkedHashMap<String,HuntPreset> stages=new java.util.LinkedHashMap<>();
        stages.put("Missing",new HuntPreset("25,415","",true,true,Hunt.ACTIVE|Hunt.PERFECT|Hunt.SKIP_PERFECT,0,0));
        check(SmartHunt.startQueue(new HuntQueue(AccountProfiles.id,stages,1,0,SmartHunt.Travel.LOCAL,0)),"collection queue");
        Hunt.Inventory bag=new Hunt.Inventory();
        check(bag.accept(0,1,true,new org.json.JSONArray("[{dex:415,atk:15,def:15,hp:15}]")),"stored perfect");
        bag.captured=15;PokemonDumpSettings.bag=bag;
        snapshot(local);tick();long id=request();
        check(SmartHunt.status().contains("1 already owned")&&SmartHunt.status().contains("0 caught"),"owned species skipped without catch credit");
        SmartHunt.publish(event(id,"keep"));SmartHunt.publish(event(id,"caught"));
        PokemonDumpSettings.exporting=true;tick();PokemonDumpSettings.exporting=false;
        check(!SmartHunt.running()&&SmartHunt.summary().contains("1 caught"),"final catch finishes without waiting for export");
        stages.clear();stages.put("Unknown",new HuntPreset("415","",true,true,Hunt.ACTIVE|Hunt.SKIP_SHUNDO,0,0));
        PokemonDumpSettings.bag=null;
        check(SmartHunt.startQueue(new HuntQueue(AccountProfiles.id,stages,1,0,SmartHunt.Travel.LOCAL,0)),"ambiguous queue");
        PokemonDumpSettings.bag=bag;tick();
        check(SmartHunt.running()&&SmartHunt.config()==null,"unknown shiny status never confirms ownership");
        SmartHunt.stop();
    }
    static void directFeed(String local)throws Exception{
        int jumps=Control.jumps;
        runTravel(SmartHunt.Travel.FEED);
        snapshot(local);tick();
        for(int i=0;i<100&&!SmartHunt.status().contains("Teleport");i++){
            Thread.sleep(10);snapshot(local);tick();
            check(SmartHunt.config()==null,"local spawn cannot interrupt feed search");
        }
        check(PogoFeedClient.worldwide&&PogoFeedClient.query.getSpeciesList().contains(25)&&PogoFeedClient.reveals==1,"targeted feed lookup");
        check(SmartHunt.status().contains("PoGoCoordinates")&&Control.jumps==jumps,"feed preview");
        tick();tick();
        check(Control.jumps==jumps+1&&Control.currentLatitude()==1.06,"travel beyond regional radius");
        snapshot("{species:25,id:'88',lat:1.06,lon:2}");tick();
        check(SmartHunt.config()==null,"unrelated local ID never selected");
        snapshot("{species:25,id:'99',lat:1.06,lon:2}");tick();
        check(SmartHunt.config()!=null&&SmartHunt.config().contains("|99|0|"),"verified feed encounter");
        SmartHunt.stop();
        Control.engine.position(1,2);
        SmartHunt.start(Control.nearbyHunt,true,SmartHunt.Travel.FEED,0,0,0,new HuntGoal(SystemClock.now,500,0,0,0,0));
        snapshot(local);tick();
        for(int i=0;i<100&&!SmartHunt.status().contains("0 matching reports");i++){
            Thread.sleep(10);snapshot(local);tick();
        }
        check(!PogoFeedClient.worldwide&&SmartHunt.status().contains("0 matching reports"),"out-of-radius coordinate rejected after reveal");
        depart();check(Control.jumps==jumps+1&&SmartHunt.config()==null,"no fallback to local catch or regional reports");
        for(int failure:new int[]{401,403,429,503}){
            PogoFeedClient.failure=failure;
            runTravel(SmartHunt.Travel.FEED);
            for(int i=0;i<100&&SmartHunt.running()&&!SmartHunt.status().contains("retry in");i++){
                snapshot(local);tick();Thread.sleep(10);
            }
            if(failure==401||failure==403)check(!SmartHunt.running()&&SmartHunt.summary().contains("PoGoCoordinates"),"stop on denied feed");
            else check(SmartHunt.running()&&SmartHunt.status().contains("retry in"),"automatic feed retry");
            check(Control.jumps==jumps+1&&SmartHunt.config()==null,"failed feed cannot jump or catch locally");
            SmartHunt.stop();
        }
        PogoFeedClient.failure=0;
        SmartHunt.stop();
    }
    static void queues(String local)throws Exception{
        SmartHunt.stop();Control.engine.position(1,2);Control.nearby.clearProvider();
        int original=Control.nearbyHunt,starts=EzDailies.starts;
        java.util.LinkedHashMap<String,HuntPreset> stages=new java.util.LinkedHashMap<>();
        stages.put("Absent",new HuntPreset("7","",true,false,Hunt.ACTIVE,0,1));
        stages.put("Pikachu",new HuntPreset("25","",true,true,Hunt.ACTIVE,0,0));
        HuntQueue plan=new HuntQueue(AccountProfiles.id,stages,1,0,SmartHunt.Travel.LOCAL,1);
        stages.clear();
        check(SmartHunt.startQueue(plan),"start preset queue");
        snapshot(local);tick();check(SmartHunt.config()==null&&SmartHunt.status().contains("1/2"),"first stage uses saved species");
        SystemClock.now+=60000;tick();snapshot(local);tick();
        check(SmartHunt.status().contains("2/2")&&Control.nearbyHunt==original,"timeout advances without changing saved rules");
        long id=request();SmartHunt.publish(event(id,"keep"));SmartHunt.publish(event(id,"caught"));tick();tick();
        check(!SmartHunt.running()&&EzDailies.starts==starts+1&&SmartHunt.summary().contains("Stage timed out"),"one-per-species hands off once");
        stages.put("One",new HuntPreset("25","",true,false,Hunt.ACTIVE,1,0));
        stages.put("Two",new HuntPreset("25","",true,false,Hunt.ACTIVE,1,0));
        HuntQueue second=new HuntQueue(AccountProfiles.id,stages,2,0,SmartHunt.Travel.LOCAL,1);
        check(SmartHunt.startQueue(second),"start second queue");
        SmartHunt.stopQueue(plan);snapshot(local);tick();id=request();
        SmartHunt.publish(event(id,"checked"));tick();snapshot(local);tick();
        check(SmartHunt.queued()&&SmartHunt.config()==null&&SmartHunt.status().contains("2/2"),"completed stage never rechecks encounter");
        String owner=AccountProfiles.id;AccountProfiles.id="rotated";tick();AccountProfiles.id=owner;
        check(!SmartHunt.queued()&&EzDailies.starts==starts+1,"profile switch discards queue");
        check(SmartHunt.startQueue(new HuntQueue(owner,stages,2,0,SmartHunt.Travel.LOCAL,1)),"queue for failure");
        snapshot(local);tick();id=request();SmartHunt.publish(event(id,"failed"));tick();
        check(!SmartHunt.running()&&EzDailies.starts==starts+1,"uncertain response cancels subsequent work");
        stages.put("Unlimited",new HuntPreset("","",false,false,Hunt.ACTIVE,0,0));
        try{new HuntQueue(owner,stages,1,0,SmartHunt.Travel.TELEPORT,0);throw new AssertionError("unrestricted travel");}
        catch(IllegalArgumentException expected){}
        try{new HuntQueue(owner,stages,0,0,SmartHunt.Travel.LOCAL,0);throw new AssertionError("no stage deadline");}
        catch(IllegalArgumentException expected){}
    }
    static void retries(){
        HuntRun run=new HuntRun(0,0);
        check(HuntRun.RETRY_MS>NearbyController.PROVIDER_FRESH_MS,"requires refreshed provider");
        run.visit("skip");
        check(run.attempts("skip",999999)<0,"never replay explicit skip");
        long now=1000;
        for(int i=0;i<HuntRun.MAX_VISITS;i++){
            check(run.attempts("empty",now)==i,"retry count");
            run.visit("empty");run.empty("empty",now);now+=HuntRun.RETRY_MS;
            check(run.attempts("empty",now-1)<0,"backoff");
        }
        check(run.attempts("empty",now)<0&&run.attempts("new",now)==0,"cap attempts per report");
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
        PokemonDumpSettings.exporting=true;
        start(Hunt.MISSING,true);snapshot(local);tick();
        check(SmartHunt.config()==null&&PokemonDumpSettings.scans==0,"export is not interrupted");
        PokemonDumpSettings.exporting=false;tick();tick();
        check(SmartHunt.config()==null&&PokemonDumpSettings.scans==1,"one initial read, no throw until complete");
        PokemonDumpSettings.bag=new Hunt.Inventory();PokemonDumpSettings.bag.captured=1;
        tick();req=request();SmartHunt.publish(event(req,"keep"));SmartHunt.publish(event(req,"caught"));
        tick();tick();check(PokemonDumpSettings.scans==2&&SmartHunt.config()==null,"refresh once before reusing storage");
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
        start(Hunt.SHINY,true);snapshot(local);tick();req=request();
        SmartHunt.publish(event(req,"shiny"));Control.ready=false;tick();Control.ready=true;
        snapshot(local.replace("88","89"));tick();
        check(!SmartHunt.automatic()&&SmartHunt.config()==null,"readiness loss during throw must not authorize another catch");
        travel();kecleon();limits(local);retries();priority();expirySlack();farming();cluster();presets();delayedStorage(local);goals(local);traits(local);queues(local);collectionFinish(local);directFeed(local);longRuns();medals();moonani();stockPause();objectives();
        System.out.println("PASS Smart Hunt encounter selection, validation, confirmed catches, stop and recovery");
    }
}
class AccountProfiles {static String id="test";static String currentId(){return id;}}
class Cooldown {static long wait,away;static long remainingAt(double x,double y){return away;}static long remaining(){return wait;}}
class Control {
    static long restock=-1;
    static int bagReads;
    static void requestItemCatalog(){bagReads++;}
    static boolean ballsAvailableAfter(long at){return restock>at;}
    static final MotionEngine engine=new MotionEngine();
    static {engine.position(1,2);}
    static int jumps;
    static final AutoRaid recorder=new AutoRaid();
    static boolean automationPlanning(){return false;}
    static boolean motionAllowed(){return true;}
    static boolean gameRoutesRunning(){return false;}
    static boolean catchScreenVisible(){return false;}
    static void teleport(double lat,double lon){jumps++;engine.position(lat,lon);engine.stop();}
    static boolean ready=true;
    static int nearbyHunt;
    static final NearbyController nearby=new NearbyController(new NearbyController.Clock(){
        public long monotonicMs(){return SystemClock.now;}
        public long unixMs(){return System.currentTimeMillis();}
    });
    static double currentLatitude(){return engine.latitude;}
    static double currentLongitude(){return engine.longitude;}
    static boolean mapReady=true;
    static boolean automationMapReady(){return mapReady;}
    static boolean automationReady(){return ready;}
    static boolean nearbyLive(){return true;}
    static boolean spinning;
    static boolean requestHuntSpin(String owner){return spinning=true;}
    static void endHuntSpin(){spinning=false;}
    static boolean otherAutopilot(){return false;}
    static boolean vgpEnabled(){return spinning;}
    static String automationWait(){return "Waiting";}
}
class PogoFeedClient {
    static class FeedException extends Exception {int status;long retryAfterMs;}
    static volatile int reveals,failure,feedSize,form;
    static volatile boolean worldwide;
    static volatile PogoFeedFilters query;
    void cancel(){}
    PogoFeedData.Snapshot fetch(double x,double y,double radius,PogoFeedFilters f)throws Exception{
        if(failure!=0){FeedException e=new FeedException();e.status=failure;throw e;}
        worldwide=Double.isInfinite(radius);query=f;
        long now=System.currentTimeMillis();
        return PogoFeedData.parse(new org.json.JSONArray("[{dex_id:25,encounter_id:'77',reveal_code:'bad'},"
            +"{dex_id:25,encounter_id:'99',reveal_code:'pin',"+(form==0?"":"form:"+form+",")+(feedSize==0?"":"size:"+feedSize+",")+"despawn_ms:"+(now+300000)+"}]"),now);
    }
    double[] revealOne(String id,String code)throws Exception{
        if(!id.equals("99")||!code.equals("pin"))throw new AssertionError("unknown expiry spent lookup");
        reveals++;return new double[]{1.06,2};
    }
}
class NearbyFeeds {
    PogoFeedClient huntClient(){return new PogoFeedClient();}
    boolean kecleonReady(){return SmartHunt.travel()!=SmartHunt.Travel.FEED;}
    static NearbyFeeds get(Object a){return new NearbyFeeds();}
    NearbyController.View huntView(boolean reports){Control.nearby.touch();return Control.nearby.view(Control.currentLatitude(),Control.currentLongitude());}
    boolean huntSpecies(int dex){return dex==25||dex==2||dex==415;}
    String speciesName(int dex){return "Pikachu";}
    void notifyMatches(NearbyController.View v,List<NearbyItem> items){}
}
class SniperAccess {static boolean signedIn(Object a){return true;}}
class PokemonDumpSettings {
    static Hunt.Inventory inventory(){return bag;}
    static Hunt.Inventory bag;static int scans;
    static boolean exporting;
    static boolean ensureScan(Object a){if(exporting)return false;scans++;return true;}
    static String scanStatus(){return "Waiting for storage";}
    static boolean snapshotStale(){return false;}
}
class ShundoSniper {static boolean active(){return false;}}
class ShinyScanner {static boolean enabled(){return false;}}
class AutoWalkDynamic extends AutoRaid {}
class OneShotAutomation {static boolean incenseRunning(){return false;}}
class AutoRaid {boolean active(){return false;}static boolean running(){return false;}}
class AutoRocket extends AutoRaid {}
class EzDailies extends AutoRaid {
    static int starts;
    static boolean afterHunt(String profile,int steps){
        if(!profile.equals(AccountProfiles.id)||steps!=1||SmartHunt.running())throw new AssertionError("unsafe handoff");
        starts++;return true;
    }
}
class AutoGym extends AutoRaid {}
class AutoMax extends AutoRaid {}
class StampRally extends AutoRaid {}

class SessionStats {
    static double earned=Double.NaN;
    static boolean updateGoal(HuntGoal goal,long now){return goal.observe(now,now,earned);}
}

class MultiAccount {
    static boolean active;
    static boolean running(){return active;}
}
