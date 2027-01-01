package dev.pgrazor;

import android.os.SystemClock;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.*;
import org.json.JSONArray;
import org.json.JSONObject;

/** A private PoGoCoordinates search for one foreground hunt stage. */
final class HuntFeed {
    private static final long REFRESH=30000, FRESH=60000;
    private static final int BATCH=100, LOOKUPS=3, MAX_ROWS=128;
    private static final ThreadPoolExecutor worker=new ThreadPoolExecutor(0,1,15,TimeUnit.SECONDS,
        new ArrayBlockingQueue<Runnable>(1),r->{Thread t=new Thread(r,"SmartHunt-feed");t.setDaemon(true);return t;});
    private final PogoFeedClient client;
    private final String owner;
    private volatile boolean closed,busy;
    private volatile List<NearbyItem> rows=Collections.emptyList();
    private volatile String note="Searching PoGoCoordinates";
    private volatile long next,received;
    private int turn,offset;

    HuntFeed(PogoFeedClient client,String owner){this.client=client;this.owner=owner;}
    void close(){closed=true;client.cancel();}
    private boolean active(){return !closed&&owner!=null&&owner.equals(AccountProfiles.currentId());}
    boolean due(long now){return !busy&&now>=next&&active();}
    String status(){return note;}
    List<NearbyItem> items(long now){
        return active()&&now>=received&&now-received<FRESH?rows:Collections.emptyList();
    }
    void refresh(BitSet allowed,HashSet<String> tried,int mask,HuntGoal goal,Hunt.Inventory bag,double lat,double lon,long now){
        if(!due(now))return;
        busy=true;next=now+REFRESH;
        try{worker.execute(()->{
            try{if(active())search(allowed,tried,mask,goal,bag,lat,lon);}
            catch(PogoFeedClient.FeedException e){
                next=SystemClock.elapsedRealtime()+Math.max(REFRESH,e.retryAfterMs);
                note=e.status==401?"Sign in again to PoGoCoordinates":e.status==429?"PoGoCoordinates lookup limit · waiting":"PoGoCoordinates unavailable · retrying";
            }catch(Exception e){note="PoGoCoordinates unavailable · retrying";}
            finally{busy=false;}
        });}catch(RejectedExecutionException full){busy=false;next=now+1000;}
    }

    private void search(BitSet allowed,HashSet<String> tried,int mask,HuntGoal goal,Hunt.Inventory bag,double lat,double lon)throws Exception{
        ArrayList<Integer> ids=new ArrayList<>();
        for(int dex=allowed.nextSetBit(1);dex>=0&&dex<=PogoFeedFilters.MAX_SPECIES_ID;dex=allowed.nextSetBit(dex+1))ids.add(dex);
        if(ids.isEmpty()){rows=Collections.emptyList();note="No eligible feed species";return;}
        JSONObject f=new PogoFeedFilters().toViewportJson();
        if(ids.size()<PogoFeedFilters.MAX_SPECIES_ID){
            int first=BATCH*Math.floorMod(turn++,(ids.size()+BATCH-1)/BATCH);
            f.put("species_filter_mode",PogoFeedFilters.MODE_ALLOWLIST);
            f.put("species_filter_list",new JSONArray(ids.subList(first,Math.min(first+BATCH,ids.size()))));
        }
        if((mask&Hunt.PERFECT)!=0)f.put("min_iv",100);
        if((mask&Hunt.ZERO)!=0)f.put("max_iv",0);
        if(goal.feedSize()!=0)f.put(goal.feedSize()==HuntGoal.XXS?"filter_xxs":"filter_xxl",true);
        if(goal.background)f.put("background_only",true);
        PogoFeedData.Snapshot snapshot=client.fetch(lat,lon,goal.radius>0?goal.radius/1000.0:Double.POSITIVE_INFINITY,PogoFeedFilters.fromJson(f));
        long now=SystemClock.elapsedRealtime();
        next=now+Math.max(REFRESH,snapshot.refreshSeconds*1000L);
        ArrayList<NearbyItem> found=new ArrayList<>();
        HashSet<String> seen=new HashSet<>();
        int count=snapshot.entries.size(),lookups=0;
        for(int i=0;i<count&&found.size()<MAX_ROWS&&active();i++){
            int index=(offset+i)%count;
            PogoFeedData.Entry e=snapshot.entries.get(index);
            if(e.kind!=PogoFeedData.Kind.POKEMON||e.dexId<=0||!allowed.get(e.dexId)||e.expiresAt<=System.currentTimeMillis())continue;
            String id=NearbyData.normalizeEncounterId(e.id.substring(e.id.indexOf(':')+1));
            if(id==null||tried.contains(id)||!seen.add(id))continue;
            PogoFeedData.Attrs a=e.attrs;
            Integer form=a.form<0?null:a.form,costume=a.costume<0?null:a.costume;
            if(!goal.targetSize(a.size)||!goal.variant(form,costume))continue;
            NearbyData.Ivs iv=NearbyData.Ivs.of(a.atkIv,a.defIv,a.staIv);
            if(iv==null&&e.hasStats&&e.iv==100)iv=NearbyData.Ivs.of(15,15,15);
            if(iv==null&&e.hasStats&&e.iv==0)iv=NearbyData.Ivs.of(0,0,0);
            NearbyData.Details details=new NearbyData.Details(NearbyData.Source.PROVIDER,null,null,iv,null,null);
            double x=e.lat,y=e.lon;
            if(!Hunt.matches(mask&~Hunt.SHINY,item(e,id,form,costume,x,y,now,details),bag,false))continue;
            if(!NearbyData.validPosition(x,y)){
                if(e.revealCode==null||e.revealCode.isEmpty()||lookups>=LOOKUPS)continue;
                lookups++;
                double[] point=client.revealOne(id,e.revealCode);
                x=point[0];y=point[1];
            }
            if(!NearbyData.validPosition(x,y)||goal.radius>0&&!goal.contains(NearbyData.distanceMeters(lat,lon,x,y)))continue;
            found.add(item(e,id,form,costume,x,y,now,details));
        }
        if(count>0)offset=(offset+LOOKUPS)%count;
        if(!active())return;
        rows=Collections.unmodifiableList(found);received=now;
        note="PoGoCoordinates · "+found.size()+" matching reports · waiting for a reachable target";
    }
    private static NearbyItem item(PogoFeedData.Entry e,String id,Integer form,Integer costume,double lat,double lon,long now,NearbyData.Details details){
        return NearbyItem.reported(new NearbyData.ProviderRecord("PoGoCoordinates",e.id,id,e.dexId,form,costume,lat,lon,
            NearbyData.Accuracy.EXACT,e.expiresAt,now,details),Collections.singletonList("PoGoCoordinates"));
    }
}
