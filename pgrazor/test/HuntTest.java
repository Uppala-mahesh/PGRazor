package dev.pgrazor;

import java.util.Arrays;
import java.util.List;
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
    static NearbyItem at(int species,String id,double lat,double lon,long expires){
        NearbyData.Details own=new NearbyData.Details(NearbyData.Source.OWN_ENCOUNTER,null,null,null,true,null);
        NearbyData.NativeRow row=new NearbyData.NativeRow(id,species,null,null,null,lat,lon,null,0,expires,own);
        return NearbyItem.loaded(new NearbyData.Row(row,NearbyData.Match.NONE,null,false));
    }
    public static void main(String[] args)throws Exception{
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
        for(int flag:new int[]{SHINY,MISSING_SHINY,ZERO,COSTUME,PERFECT,UPGRADE})
            check(!matches(ACTIVE|flag,unknown,bag),"unknown trait "+flag);
        check(matches(ACTIVE|MISSING,item(42,"4",5,false,null),bag)&&!matches(ACTIVE|MISSING,plain,bag),"absent");
        check(!new Inventory().accept(1,2,true,b)&&!new Inventory().accept(0,2,true,a),"out of order");
        check(!new Inventory().accept(0,1,true,new JSONArray("[{dex:1}]")),"incomplete stats");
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
