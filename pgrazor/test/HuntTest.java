package dev.pgrazor;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONArray;
import static dev.pgrazor.Hunt.*;

public final class HuntTest {
    static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    static NearbyItem item(int species,String id,int stat,Boolean shiny,Integer costume){
        NearbyData.Details own=new NearbyData.Details(NearbyData.Source.OWN_ENCOUNTER,null,null,
            NearbyData.Ivs.of(stat,stat,stat),shiny,null);
        NearbyData.NativeRow row=new NearbyData.NativeRow(id,species,null,costume,null,1,2,null,0,50000,own);
        return NearbyItem.loaded(new NearbyData.Row(row,NearbyData.Match.NONE,null,false));
    }
    static final class SavedWindow implements Hunt.Window.Storage {
        int rules;
        long started;
        int saves;
        SavedWindow(int rules,long started){this.rules=rules;this.started=started;}
        public int rules(){return rules;}
        public long started(){return started;}
        public void save(int rules,long started){this.rules=rules;this.started=started;saves++;}
    }
    static NearbyItem at(int species,String id,double lat,double lon,long expires){
        NearbyData.Details own=new NearbyData.Details(NearbyData.Source.OWN_ENCOUNTER,null,null,null,true,null);
        NearbyData.NativeRow row=new NearbyData.NativeRow(id,species,null,null,null,lat,lon,null,0,expires,own);
        return NearbyItem.loaded(new NearbyData.Row(row,NearbyData.Match.NONE,null,false));
    }
    public static void main(String[] args)throws Exception{
        Inventory contests=new Inventory();
        check(contests.accept(0,1,true,new JSONArray("[{dex:25,atk:15,def:15,hp:15,shiny:true,cp:777,size:'XXL',inContest:true},"
            +"{dex:25,atk:1,def:1,hp:1,size:'SIZE_XXL',cp:321,inContest:false},{dex:25,atk:1,def:1,hp:1,size:'XXL'},"
            +"{dex:25,atk:15,def:15,hp:15,size:'XXS',inContest:'false'},{dex:25,atk:1,def:1,hp:1,size:'XXS',inContest:false}]")),"contest rows");
        Species focus=new Species("25,415",true,"25,352");
        check(!focus.accepts(25)&&focus.accepts(415)&&focus.count()==1,"exclude wins for collection count");
        Species any=new Species("",false,"352");
        check(!any.accepts(352)&&any.accepts(25)&&!any.accepts(0),"all except excluded");
        check(new Species("25",true,"25").count()==0,"nothing eligible");
        for(String bad:new String[]{"0","25,25","-1","2001","42,"}){
            try{new Species("",false,bad);throw new AssertionError("invalid exclusion "+bad);}
            catch(IllegalArgumentException expected){}
        }
        int missingPerfect=ACTIVE|SHINY|PERFECT|SKIP_SHUNDO;
        contests.captured=10;
        check(!confirmed(missingPerfect,25,true,15,15,15,contests),"existing Shundo excluded");
        Inventory separate=new Inventory();
        check(separate.accept(0,1,true,new JSONArray("[{dex:25,atk:15,def:15,hp:15,shiny:false},"
            +"{dex:25,atk:14,def:15,hp:15,shiny:true},{dex:415,atk:15,def:15,hp:15}]")),"split shiny and perfect");
        separate.captured=12;
        int hundo=ACTIVE|PERFECT|SKIP_PERFECT;
        check(!confirmed(hundo,25,false,15,15,15,separate),"owned perfect excluded even when non-shiny");
        check(confirmed(hundo,4,false,15,15,15,separate)&&!confirmed(hundo,4,false,15,14,15,separate),"new species eligible only when perfect");
        check(confirmed(missingPerfect,25,true,15,15,15,separate),"separate shiny and perfect still eligible");
        check(!confirmed(missingPerfect,415,true,15,15,15,separate),"unknown perfect shiny is ambiguous");
        check(!confirmed(missingPerfect,25,false,15,15,15,separate)&&!confirmed(missingPerfect,25,true,14,15,15,separate),"both traits required");
        check(!matches(ACTIVE|SKIP_SHUNDO,item(25,"4",15,true,null),separate,true),"previous snapshot blocked");
        Owned pika=contests.get(25);
        check(contests.shundo==1&&pika.shundo==1&&contests.entered==1&&contests.unknownContest==2,"known flags only");
        check(pika.enteredCp.equals("777")&&pika.freeXXL==1&&pika.xxlCp.equals("321")&&pika.freeXXS==1&&pika.xxsCp.equals("?"),"individual showcase status");
        Inventory bag=new Inventory();
        JSONArray a=new JSONArray("[{dex:415,atk:11,def:11,hp:11,shiny:false},{dex:25,atk:15,def:15,hp:15,shiny:true,background:'GO',size:'XXS'}]");
        JSONArray b=new JSONArray("[{dex:415,atk:14,def:14,hp:14,shiny:false},{dex:99,atk:1,def:1,hp:1}]");
        NearbyItem bee=item(415,"1",15,true,4),plain=item(25,"2",0,false,0),unknown=item(99,"3",-1,null,null);
        check(bag.accept(0,2,false,a),"first chunk");
        check(!matches(ACTIVE|MISSING,item(42,"4",5,false,null),bag),"partial snapshot");
        check(bag.accept(1,2,true,b),"final chunk");bag.captured=12;
        check(bag.size()==3&&bag.total==4&&bag.get(415).best==42&&bag.get(25).xxs==1&&bag.get(25).background==1,"aggregate");
        check(matches(ACTIVE|DUST|PERFECT|SHINY|COSTUME|UPGRADE|LOADED,bee,bag),"and conditions");
        check(!matches(ACTIVE|UPGRADE,item(415,"5",14,null,null),bag),"equal is not an upgrade");
        check(matches(ACTIVE|ZERO,plain,bag)&&!matches(ACTIVE|SHINY,plain,bag),"zero");
        check(matches(ACTIVE|MISSING_SHINY,bee,bag)&&!matches(ACTIVE|MISSING_SHINY,plain,bag),"missing shiny");
        check(!matches(ACTIVE|MISSING,item(42,"4",5,false,null),bag,true)
            &&!matches(ACTIVE|UPGRADE,item(415,"5",15,null,null),bag,true)
            &&!matches(ACTIVE|MISSING_SHINY,bee,bag,true),"stale snapshot confirms no storage rule");
        check(matches(ACTIVE|DUST|PERFECT,bee,bag,true)&&!usesStorage(ACTIVE|DUST|PERFECT)
            &&usesStorage(ACTIVE|MISSING|UPGRADE|MISSING_SHINY),"stale snapshot does not block non-storage rules");
        for(int flag:new int[]{SHINY,MISSING_SHINY,ZERO,COSTUME,PERFECT,UPGRADE})
            check(!matches(ACTIVE|flag,unknown,bag),"unknown trait "+flag);
        check(matches(ACTIVE|MISSING,item(42,"4",5,false,null),bag)&&!matches(ACTIVE|MISSING,plain,bag),"absent");
        check(!new Inventory().accept(1,2,true,b)&&!new Inventory().accept(0,2,true,a),"out of order");
        check(!new Inventory().accept(0,1,true,new JSONArray("[{dex:1}]")),"incomplete stats");
        for(String value:new String[]{"15.7","'15'","4294967311","-0.2","null","true"}){
            Inventory invalid=new Inventory();
            check(invalid.accept(0,2,false,a),"first valid chunk");
            check(!invalid.accept(1,2,true,new JSONArray("[{dex:415,atk:"+value+",def:15,hp:15}]")),"invalid IV "+value);
            check(invalid.captured==0,"rejected scan cannot qualify");
        }
        check(!new Inventory().accept(0,1,true,new JSONArray("[{dex:4294967297,atk:1,def:2,hp:3}]")),"wrapped species");
        check(new Inventory().accept(0,1,true,new JSONArray().put(new org.json.JSONObject()
            .put("dex",415L).put("atk",14L).put("def",15L).put("hp",15L))),"in-range long integers");
        check(!new Inventory().accept(0,2,false,new JSONArray()),"empty chunk in a split read");
        Inventory tail=new Inventory();
        check(tail.accept(0,2,false,a),"first part");
        check(tail.accept(1,2,true,new JSONArray()),"tag-only final chunk");
        check(tail.size()==2&&tail.total==2,"tag-only final chunk keeps rows");
        Inventory empty=new Inventory();
        check(empty.accept(0,1,true,new JSONArray()),"egg-only storage");
        empty.captured=1;
        check(empty.size()==0&&empty.total==0,"empty collection counts");
        check(matches(ACTIVE|MISSING,item(42,"4",5,false,null),empty),"empty collection is a verified gap");
        NearbyData.Details details=new NearbyData.Details(NearbyData.Source.PROVIDER,null,null,null,true,100.0);
        NearbyItem report=NearbyItem.reported(new NearbyData.ProviderRecord("feed","record","1",415,null,null,1,2,
            null,50000,0,details),Arrays.asList("feed"));
        for(int flag:new int[]{LOADED,SHINY,PERFECT})check(!matches(ACTIVE|flag,report,null),"feed precision");
        Alerts alerts=new Alerts();
        List<NearbyItem> all=Arrays.asList(bee,report,plain);
        check(alerts.fresh(all,1000,true).size()==2,"one alert per encounter");
        check(alerts.fresh(all,12000,true).isEmpty(),"repeat");
        alerts.clear();check(alerts.fresh(all,13000,false).size()==1,"stale map ignored");
        check(alerts.fresh(all,51000,true).isEmpty(),"expired");
        NearbyItem anonymous=NearbyItem.reported(new NearbyData.ProviderRecord("feed","record",null,415,null,null,1,2,
            null,50000,0,details),Arrays.asList("feed"));
        NearbyData.Details nearDetails=new NearbyData.Details(NearbyData.Source.OWN_ENCOUNTER,null,null,
            NearbyData.Ivs.of(15,15,15),true,null);
        NearbyData.NativeRow nearRow=new NearbyData.NativeRow("6",415,null,4,null,1.00004,2.00004,null,0,50000,nearDetails);
        NearbyItem loadedNear=NearbyItem.loaded(new NearbyData.Row(nearRow,NearbyData.Match.NONE,null,false));
        Alerts transition=new Alerts();
        check(transition.fresh(Arrays.asList(anonymous),1000,true).size()==1,"anonymous feed alert");
        check(transition.fresh(Arrays.asList(loadedNear),12000,true).isEmpty(),"loaded encounter after anonymous feed alert");
        NearbyItem loadedOther=item(415,"11",15,true,4);
        check(transition.fresh(Arrays.asList(loadedOther),22000,true).size()==1,"new loaded spawn after feed alias match");
        NearbyData.NativeRow noIdRow=new NearbyData.NativeRow(null,415,null,4,null,1.00004,2.00004,null,0,50000,nearDetails);
        NearbyItem loadedNoId=NearbyItem.loaded(new NearbyData.Row(noIdRow,NearbyData.Match.NONE,null,false));
        Alerts noId=new Alerts();
        check(noId.fresh(Arrays.asList(anonymous),1000,true).size()==1,"feed alert before id-less loaded row");
        check(noId.fresh(Arrays.asList(loadedNoId),12000,true).isEmpty(),"id-less loaded encounter after anonymous feed alert");
        NearbyData.NativeRow firstRow=new NearbyData.NativeRow("7",415,null,4,null,1,2,null,0,90000,nearDetails);
        NearbyItem loadedFirst=NearbyItem.loaded(new NearbyData.Row(firstRow,NearbyData.Match.NONE,null,false));
        Alerts reverse=new Alerts();
        check(reverse.fresh(Arrays.asList(loadedFirst),1000,true).size()==1,"loaded encounter alert");
        check(reverse.fresh(Arrays.asList(anonymous),12000,true).isEmpty(),"anonymous feed after loaded encounter alert");
        NearbyItem anonymousOther=NearbyItem.reported(new NearbyData.ProviderRecord("feed","record",null,415,null,null,1.00008,2.00008,
            null,50000,0,details),Arrays.asList("feed"));
        check(reverse.fresh(Arrays.asList(anonymousOther),22000,true).size()==1,"new anonymous feed outside the place tolerance");
        NearbyData.NativeRow longRow=new NearbyData.NativeRow("10",415,null,4,null,1.00004,2.00004,null,0,90000,nearDetails);
        NearbyItem loadedLong=NearbyItem.loaded(new NearbyData.Row(longRow,NearbyData.Match.NONE,null,false));
        Alerts retained=new Alerts();
        check(retained.fresh(Arrays.asList(anonymous),1000,true).size()==1,"anonymous alert before retained id");
        check(retained.fresh(Arrays.asList(loadedLong),12000,true).isEmpty(),"loaded alias match");
        check(retained.fresh(Arrays.asList(loadedLong),60000,true).isEmpty(),"loaded id retained after feed alias expires");
        Alerts distinct=new Alerts();
        check(distinct.fresh(Arrays.asList(loadedFirst),1000,true).size()==1,"first distinct loaded alert");
        check(distinct.fresh(Arrays.asList(loadedOther),12000,true).size()==1,"second distinct loaded alert");
        NearbyItem trustedFeed=NearbyItem.reported(new NearbyData.ProviderRecord("feed","record","20",415,null,null,1,2,
            null,50000,0,details),Arrays.asList("feed"));
        Alerts trusted=new Alerts();
        check(trusted.fresh(Arrays.asList(trustedFeed),1000,true).size()==1,"trusted feed alert");
        check(trusted.fresh(Arrays.asList(loadedOther),12000,true).isEmpty(),"loaded encounter after trusted feed alert");
        check(trusted.fresh(Arrays.asList(item(415,"12",15,true,4)),22000,true).size()==1,"a second game spawn on the same spot still alerts");
        Alerts trustedReverse=new Alerts();
        check(trustedReverse.fresh(Arrays.asList(loadedOther),1000,true).size()==1,"trusted loaded alert");
        check(trustedReverse.fresh(Arrays.asList(trustedFeed),12000,true).isEmpty(),"trusted feed report after the loaded encounter alerted");
        Alerts trustedNoId=new Alerts();
        check(trustedNoId.fresh(Arrays.asList(trustedFeed),1000,true).size()==1,"trusted feed alert before id-less loaded");
        check(trustedNoId.fresh(Arrays.asList(loadedNoId),12000,true).isEmpty(),"trusted feed to id-less loaded");
        NearbyItem longFeed=NearbyItem.reported(new NearbyData.ProviderRecord("feed","record",null,415,null,null,1,2,
            null,3600000,0,details),Arrays.asList("feed"));
        NearbyData.NativeRow noEndRow=new NearbyData.NativeRow(null,415,null,4,null,1.00004,2.00004,null,0,0,nearDetails);
        NearbyItem loadedNoEnd=NearbyItem.loaded(new NearbyData.Row(noEndRow,NearbyData.Match.NONE,null,false));
        Alerts aliasExpiry=new Alerts();
        check(aliasExpiry.fresh(Arrays.asList(longFeed),1000,true).size()==1,"long feed alert");
        check(aliasExpiry.fresh(Arrays.asList(loadedNoEnd),700000,true).size()==1,"feed alias capped at ten minutes");
        NearbyData.NativeRow farRow=new NearbyData.NativeRow("30",415,null,4,null,1.0002,2.0002,null,0,50000,nearDetails);
        NearbyItem far=NearbyItem.loaded(new NearbyData.Row(farRow,NearbyData.Match.NONE,null,false));
        Alerts radius=new Alerts();
        check(radius.fresh(Arrays.asList(anonymous),1000,true).size()==1,"alias radius baseline");
        check(radius.fresh(Arrays.asList(far),12000,true).size()==1,"outside alias radius");
        NearbyData.NativeRow otherRow=new NearbyData.NativeRow("31",25,null,4,null,1,2,null,0,50000,nearDetails);
        NearbyItem otherSpecies=NearbyItem.loaded(new NearbyData.Row(otherRow,NearbyData.Match.NONE,null,false));
        check(radius.fresh(Arrays.asList(otherSpecies),22000,true).size()==1,"different species after alias");
        check(Hunt.ALL==(Hunt.ACTIVE|Hunt.LOADED|Hunt.SHINY|Hunt.COSTUME|Hunt.PERFECT|Hunt.ZERO|Hunt.DUST|Hunt.MISSING|Hunt.UPGRADE|Hunt.ALERT|Hunt.MISSING_SHINY|Hunt.SKIP_SHUNDO|Hunt.SKIP_PERFECT),"ALL covers every hunt flag");
        check(Hunt.sanitizeGoal(-3)==0&&Hunt.sanitizeGoal(42)==42&&Hunt.sanitizeGoal(99999)==Hunt.MAX_GOAL,"goal sanitize bounds");
        check(Hunt.goalLine(3,40,0,60000,60000).equals("3 caught, 40 encountered since this hunt began."),"goal line without goal keeps catches separate");
        check(Hunt.goalLine(3,40,5,60000,60000).equals("Goal: 5 caught. 3 caught, 40 encountered since this hunt began."),"goal line unmet");
        check(Hunt.goalLine(5,40,5,60000,60000).startsWith("Goal reached: 5 caught."),"goal line met");
        check(Hunt.goalLine(5,40,5,10000,60000).contains("at least 5 caught"),"goal line partial coverage is a lower bound");
        check(Hunt.sanitizeDustGoal(-1)==0&&Hunt.sanitizeDustGoal(50000)==50000&&Hunt.sanitizeDustGoal(99999999)==Hunt.MAX_DUST_GOAL,"dust goal sanitize bounds");
        check(Hunt.dustLine(1200,300,0,60000,60000).equals("1200 earned, 300 spent, 900 net since this hunt began."),"dust line separates earned spent net");
        check(Hunt.dustLine(300,1200,0,60000,60000).equals("300 earned, 1200 spent, -900 net since this hunt began."),"dust line negative net stays honest");
        check(Hunt.dustLine(1200,300,1000,60000,60000).startsWith("Dust goal reached: 1000 earned."),"dust line goal met on earned");
        check(Hunt.dustLine(900,300,1000,60000,60000).startsWith("Dust goal: 1000 earned."),"dust line goal unmet");
        check(Hunt.dustLine(1200,300,0,10000,60000).startsWith("Measured part only: "),"dust line partial coverage labelled");
        check(Hunt.sanitizeDustMinutes(-1)==0&&Hunt.sanitizeDustMinutes(30)==30&&Hunt.sanitizeDustMinutes(99999)==Hunt.MAX_DUST_MINUTES,"dust time limit sanitize bounds");
        check(Hunt.dustDeadlineLine(900,0,30,600000,600000,600000).isEmpty(),"dust deadline hidden without a goal");
        check(Hunt.dustDeadlineLine(900,1000,0,600000,600000,600000).isEmpty(),"dust deadline hidden without a limit");
        check(Hunt.dustDeadlineLine(1000,1000,30,600000,600000,600000).startsWith("Timed Stardust goal reached: 1000 earned."),"dust deadline reached by measured earned");
        check(Hunt.dustDeadlineLine(900,1000,30,60000,60000,60000).equals("Time left: 29m · Stardust goal 1000 in 30m."),"dust deadline shows remaining time");
        check(Hunt.dustDeadlineLine(900,1000,30,1800000,1800000,1800000).equals("Stardust time limit passed: 900 of 1000 earned in 30m."),"dust deadline passed with full coverage");
        check(Hunt.dustDeadlineLine(900,1000,30,1800000,600000,1800000).startsWith("Measured part only: Stardust time limit passed"),"dust deadline passed with partial coverage stays lower bound");
        SavedWindow store=new SavedWindow(0,0);
        Hunt.Window begun=Hunt.Window.apply(store,MISSING,false,0,1000);
        check(begun.rules==MISSING&&begun.startedAt==1000&&store.rules==MISSING&&store.started==1000&&store.saves==1,"start hunt window");
        Hunt.Window reopened=Hunt.Window.restore(store,5000);
        check(reopened.rules==MISSING&&reopened.startedAt==1000&&store.saves==1,"reopen keeps hunt window start");
        Hunt.Window applied=Hunt.Window.apply(store,MISSING|SHINY,true,reopened.startedAt,6000);
        check(applied.rules==(MISSING|SHINY)&&applied.startedAt==1000&&store.started==1000&&store.saves==2,"apply rules keeps hunt window start");
        SavedWindow other=new SavedWindow(MISSING,2000);
        check(Hunt.Window.restore(other,9000).startedAt==2000&&other.saves==0,"profile restores its own window start");
        check(Hunt.Window.restore(store,9500).startedAt==1000&&store.saves==2,"returning profile keeps window start");
        Hunt.Window ended=Hunt.Window.apply(store,0,true,1000,7000);
        check(ended.rules==0&&ended.startedAt==0&&store.rules==0&&store.started==0&&store.saves==3,"end hunt clears window");
        check(Hunt.Window.restore(store,8000).startedAt==0&&store.saves==3,"ended hunt stays off");
        SavedWindow legacy=new SavedWindow(MISSING,0);
        Hunt.Window fresh=Hunt.Window.restore(legacy,3000);
        check(fresh.startedAt==3000&&legacy.started==3000&&legacy.saves==1,"preset without a saved start begins now");
        SavedWindow future=new SavedWindow(MISSING,9000);
        check(Hunt.Window.restore(future,3000).startedAt==3000&&future.started==3000&&future.saves==1,"future saved start falls back to now");
        SavedWindow negative=new SavedWindow(MISSING,-5);
        check(Hunt.Window.restore(negative,3000).startedAt==3000&&negative.started==3000,"negative saved start falls back to now");
        SavedWindow widened=new SavedWindow(-1,1000);
        Hunt.Window masked=Hunt.Window.restore(widened,2000);
        check(masked.rules==ALL&&widened.rules==ALL&&widened.started==1000&&widened.saves==1,"unknown rule flags dropped without changing start");
        SavedWindow invalid=new SavedWindow(MISSING,1000);
        check(Hunt.Window.apply(invalid,SHINY,true,0,4000).startedAt==4000&&invalid.started==4000,"active apply without a start begins now");
        SavedWindow kept=new SavedWindow(MISSING|SHINY,1000);
        Hunt.Window restarted=Hunt.Window.restart(kept,50000);
        check(restarted.rules==(MISSING|SHINY)&&restarted.startedAt==50000&&kept.rules==(MISSING|SHINY)&&kept.started==50000&&kept.saves==1,"restart window keeps saved rules and begins now");
        check(Hunt.Window.restore(kept,90000).startedAt==50000&&kept.saves==1,"restarted window start persists across restore");
        SavedWindow off=new SavedWindow(0,1000);
        Hunt.Window offRestart=Hunt.Window.restart(off,50000);
        check(offRestart.rules==0&&offRestart.startedAt==0&&off.started==0,"restart window stays off without saved rules");
        SavedWindow unknownRestart=new SavedWindow(-1,1000);
        Hunt.Window knownRestart=Hunt.Window.restart(unknownRestart,60000);
        check(knownRestart.rules==ALL&&unknownRestart.rules==ALL&&unknownRestart.started==60000&&unknownRestart.saves==1,"restart window drops unknown rule flags");
        SavedWindow cancelled=new SavedWindow(MISSING|SHINY,2000);
        Hunt.Window unchanged=Hunt.Window.restore(cancelled,30000);
        check(unchanged.rules==(MISSING|SHINY)&&unchanged.startedAt==2000&&cancelled.rules==(MISSING|SHINY)&&cancelled.started==2000&&cancelled.saves==0,"cancelled restart keeps the saved window untouched");
        long windowStart=Instant.parse("2026-12-25T09:02:00Z").toEpochMilli();
        TimeZone kolkata=TimeZone.getTimeZone("Asia/Kolkata");
        check(Hunt.windowStartLine(windowStart,windowStart+60000,true,kolkata,Locale.US).equals("Goal window started Fri, Dec 25 · 14:32 (local time) · 1m elapsed."),"window start formats local 24-hour time");
        check(Hunt.windowStartLine(windowStart,windowStart+60000,false,kolkata,Locale.US).equals("Goal window started Fri, Dec 25 · 2:32 PM (local time) · 1m elapsed."),"window start formats local 12-hour time");
        check(Hunt.windowStartLine(0,windowStart,true,kolkata,Locale.US).isEmpty(),"no window hides start line");
        check(Hunt.windowStartLine(windowStart+60000,windowStart,true,kolkata,Locale.US).isEmpty(),"future window start hides start line");
        check(Hunt.windowStartLine(reopened.startedAt,6000,true,TimeZone.getTimeZone("UTC"),Locale.US).equals("Goal window started Thu, Jan 1 · 00:00 (local time) · under 1m elapsed."),"restored window start formats original saved time");
        check(Hunt.elapsedLabel(0).equals("under 1m")&&Hunt.elapsedLabel(59999).equals("under 1m"),"elapsed under a minute");
        check(Hunt.elapsedLabel(60000).equals("1m")&&Hunt.elapsedLabel(3599999).equals("59m"),"elapsed minutes round down");
        check(Hunt.elapsedLabel(3600000).equals("1h")&&Hunt.elapsedLabel(3900000).equals("1h 5m"),"elapsed hours and minutes");
        check(Hunt.elapsedLabel(172800000).equals("2d")&&Hunt.elapsedLabel(183600000).equals("2d 3h"),"elapsed days and hours");
        check(Hunt.windowStartLine(windowStart,windowStart+183600000,true,kolkata,Locale.US).endsWith(" · 2d 3h elapsed."),"window start includes elapsed duration with minute, hour and day boundaries");
        Inventory forms=new Inventory();
        JSONArray fr=new JSONArray("[{dex:26,atk:1,def:1,hp:1,form:'RAICHU_ALOLA'},{dex:26,atk:1,def:1,hp:1,form:'raichu_alola'},{dex:26,atk:1,def:1,hp:1,form:''},{dex:26,atk:1,def:1,hp:1,form:'RAICHU_NORMAL'},{dex:26,atk:1,def:1,hp:1}]");
        check(forms.accept(0,1,true,fr),"form chunk");
        check(forms.get(26).formsText().equals("RAICHU_ALOLA ×2 · default ×2 · form unknown ×1"),"form buckets: named, default, unknown");
        check(bag.get(415).formsText().equals("form unknown ×2"),"rows without a form field stay unknown");
        check(Hunt.goalLine(3,40,0,10000,60000).equals("at least 3 caught, 40 encountered since this hunt began."),"goal line no-goal partial coverage is a lower bound");
        NearbyItem.Fort kecFort=new NearbyItem.Fort(NearbyItem.Fort.Type.STOP,1,2,"feed");
        kecFort.id="stop:kec";kecFort.kecleonUntil=50000;
        check(kecFort.kecleonActive(49999)&&!kecFort.kecleonActive(50000)&&!kecFort.kecleonActive(50001),"kecleon active strictly before expiry");
        System.out.println("PASS smart hunt: inventory chunks, unknowns, traits, upgrades, identity and stale reports");
        Alerts dup=new Alerts();
        NearbyItem sighted=NearbyItem.reported(new NearbyData.ProviderRecord("feed","one",null,16,null,null,10,20,
            null,90000,1000,details),Arrays.asList("feed"));
        check(dup.fresh(Arrays.asList(sighted),1000,true).size()==1,"feed alert");
        check(dup.fresh(Arrays.asList(at(16,"9007",10,20,90000)),12100,true).isEmpty(),"same spawn seen twice");
        check(dup.fresh(Arrays.asList(sighted),13000,true).isEmpty(),"same feed report twice");
        Alerts twin=new Alerts();
        NearbyItem first=NearbyItem.reported(new NearbyData.ProviderRecord("a","77","77",16,null,null,10,20,
            null,90000,1000,details),Arrays.asList("a"));
        NearbyItem second=NearbyItem.reported(new NearbyData.ProviderRecord("b","78","78",16,null,null,10.0001,20,
            null,90000,1000,details),Arrays.asList("b"));
        check(twin.fresh(Arrays.asList(first),1000,true).size()==1,"two feeds");
        check(twin.fresh(Arrays.asList(second),12000,true).isEmpty(),"two feeds agree on one spawn");
        Alerts apart=new Alerts();
        check(apart.fresh(Arrays.asList(first,second,at(16,"9008",10,20.001,90000)),15000,true).size()==2,
            "a different place is a different alert");
        Alerts cluster=new Alerts();
        check(cluster.fresh(Arrays.asList(at(16,"9101",10,20,90000),at(16,"9102",10.00005,20,90000)),1000,true)
            .size()==2,"two game spawns of one species a few metres apart");
        check(cluster.fresh(Arrays.asList(at(16,"9101",10,20,90000),at(16,"9102",10.00005,20,90000)),12000,true)
            .isEmpty(),"neither of the two spawns repeats");
        check(new Alerts().fresh(Arrays.asList(at(16,"9009",1,2,90000)),1000,false).isEmpty()
            &&new Alerts().fresh(Arrays.asList(at(16,"9009",1,2,90000)),1000,true).size()==1,"map readiness");
        Alerts again=new Alerts();
        check(again.fresh(Arrays.asList(at(16,"9010",1,2,90000)),1000,true).size()==1,"new spawn");
        check(again.fresh(Arrays.asList(at(16,"9011",1,2,200000)),92000,true).size()==1,
            "a new spawn at the same place alerts again");
        System.out.println("PASS smart hunt: inventory chunks, unknowns, traits, upgrades, identity, duplicates and stale reports");
    }
}
