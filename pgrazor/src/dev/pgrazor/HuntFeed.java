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
    private volatile boolean closed,busy,limited;
    private volatile List<NearbyItem> rows=Collections.emptyList();
    private volatile String note="Searching PoGoCoordinates";
    private volatile long next,received;
    private int turn,offset,failures;
    private volatile String accessError;
    String accessError(){return accessError;}
    private void retry(long minimum){
        long backoff=REFRESH<<Math.min(failures,3);
        failures=Math.min(3,failures+1);
        limited=true;
        next=SystemClock.elapsedRealtime()+Math.max(minimum,backoff);
    }
    private HashSet<String> offered=new HashSet<>();

    HuntFeed(PogoFeedClient client,String owner){this.client=client;this.owner=owner;}
    void close(){closed=true;client.cancel();}
    private boolean active(){return !closed&&owner!=null&&owner.equals(AccountProfiles.currentId());}
    boolean due(long now){return !busy&&now>=next&&active();}
    String status(){
        String state=note;
        if(!limited)return state;
        return state+" · retry in "+Math.max(0,(next-SystemClock.elapsedRealtime()+999)/1000)+"s";
    }
    List<NearbyItem> items(long now){
        return active()&&now>=received&&now-received<FRESH?rows:Collections.emptyList();
    }
    void refresh(BitSet allowed,HashSet<String> tried,int mask,HuntGoal goal,Hunt.Inventory bag,double lat,double lon,long now){
        if(!due(now))return;
        busy=true;limited=false;next=now+REFRESH;rows=Collections.emptyList();note="Searching PoGoCoordinates";
        try{worker.execute(()->{
            try{if(active())search(allowed,tried,mask,goal,bag,lat,lon);failures=0;}
            catch(PogoFeedClient.FeedException e){
                if(e.status==401||e.status==403){
                    next=Long.MAX_VALUE;
                    note=e.status==401?"Sign in to PoGoCoordinates and restart hunt":"PoGoCoordinates denied access · check account";
                    accessError=note;
                }else{
                    retry(e.retryAfterMs);
                    note=e.status==429?"PoGoCoordinates limit":"PoGoCoordinates unavailable";
                }
            }catch(Exception e){retry(0);note="PoGoCoordinates unavailable";}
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
        if((mask&Hunt.PERFECT)!=0||goal.objectives!=null&&goal.objectives.onlyPerfect())f.put("min_iv",100);
        if((mask&Hunt.ZERO)!=0)f.put("max_iv",0);
        if(goal.feedSize()!=0)f.put(goal.feedSize()==HuntGoal.XXS?"filter_xxs":"filter_xxl",true);
        if(goal.background)f.put("background_only",true);
        PogoFeedData.Snapshot snapshot=client.fetch(lat,lon,goal.radius>0?goal.radius/1000.0:Double.POSITIVE_INFINITY,PogoFeedFilters.fromJson(f));
        long now=SystemClock.elapsedRealtime();
        next=now+Math.max(REFRESH,snapshot.refreshSeconds*1000L);
        ArrayList<NearbyItem> found=new ArrayList<>();
        HashSet<String> seen=new HashSet<>(),current=new HashSet<>();
        boolean fresh=false;
        int count=snapshot.entries.size(),lookups=0,expired=0,noVariant=0,noSize=0,outside=0,visited=0,invalid=0;
        int start=count==0?0:offset%count;
        // Prefer cached coordinates. Repeated pins may be on a visit hold, so rotate in another result.
        for(int i=0;i<2*count&&active();i++){
            boolean locked=i>=count;
            if(!locked&&found.size()>=MAX_ROWS-1){offset=(start+i)%count;i=count-1;continue;}
            if(locked&&(fresh||lookups>=LOOKUPS))break;
            int index=(start+i)%count;
            PogoFeedData.Entry e=snapshot.entries.get(index);
            if(e.kind!=PogoFeedData.Kind.POKEMON||e.dexId<=0||!allowed.get(e.dexId)
                    ||locked==NearbyData.validPosition(e.lat,e.lon))continue;
            long life=Math.min(e.expiresAt-System.currentTimeMillis(),goal.remaining(SystemClock.elapsedRealtime()));
            if(life<=SmartHunt.feedMinLife()){expired++;continue;}
            String id=NearbyData.normalizeEncounterId(e.id.substring(e.id.indexOf(':')+1));
            if(id==null){invalid++;continue;}
            if(tried.contains(id)){visited++;continue;}
            if(!seen.add(id))continue;
            PogoFeedData.Attrs a=e.attrs;
            Integer form=a.form<0?null:a.form,costume=a.costume<0?null:a.costume;
            if(goal.form>0&&form==null||(goal.costume>0||(mask&Hunt.COSTUME)!=0)&&costume==null){noVariant++;continue;}
            if(!goal.targetSize(a.size)){if(a.size<0)noSize++;continue;}
            if(!goal.variant(form,costume))continue;
            NearbyData.Ivs iv=NearbyData.Ivs.of(a.atkIv,a.defIv,a.staIv);
            if(iv==null&&e.hasStats&&e.iv==100)iv=NearbyData.Ivs.of(15,15,15);
            if(iv==null&&e.hasStats&&e.iv==0)iv=NearbyData.Ivs.of(0,0,0);
            if(goal.objectives!=null&&goal.objectives.matches(bag,e.dexId,form,true,e.hasStats&&e.iv==100
                    ||iv!=null&&iv.attack+iv.defense+iv.stamina==45)==0)continue;
            NearbyData.Details details=new NearbyData.Details(NearbyData.Source.PROVIDER,null,null,iv,null,null);
            double x=e.lat,y=e.lon;
            if(!Hunt.matches(mask&~Hunt.SHINY,item(e,id,form,costume,x,y,now,details),bag,false))continue;
            if(locked){
                if(e.revealCode==null||e.revealCode.isEmpty()){invalid++;continue;}
                lookups++;offset=(index+1)%count;
                double[] point;
                try{point=client.revealOne(id,e.revealCode);}
                catch(PogoFeedClient.FeedException error){
                    if(error.status!=404&&error.status!=410)throw error;
                    expired++;continue;
                }
                x=point[0];y=point[1];
                life=Math.min(e.expiresAt-System.currentTimeMillis(),goal.remaining(SystemClock.elapsedRealtime()));
            }
            if(!NearbyData.validPosition(x,y)){invalid++;continue;}
            if(goal.radius>0&&!goal.contains(NearbyData.distanceMeters(lat,lon,x,y))){outside++;continue;}
            long cooldown=Cooldown.remainingAt(x,y);
            if(life<=SmartHunt.feedMinLife()||cooldown>=life-SmartHunt.feedMinLife()){expired++;continue;}
            if(cooldown==0&&!offered.contains(id))fresh=true;
            current.add(id);
            found.add(item(e,id,form,costume,x,y,now,details));
            if(found.size()>=MAX_ROWS)break;
        }
        if(!active())return;
        offered=current;
        received=SystemClock.elapsedRealtime();rows=Collections.unmodifiableList(found);
        String reason=!found.isEmpty()?"checking reachability":count==0?"feed empty":
            noVariant>0?noVariant+" missing form or costume IDs":noSize>0?noSize+" missing size":
            outside>0?outside+" outside radius":expired>0?expired+" missing expiry or too short for travel":
            visited>0?visited+" already checked":invalid>0?invalid+" incomplete reports":"filters excluded reports";
        note="PoGoCoordinates · "+found.size()+" matching reports · "+reason;
    }
    private static NearbyItem item(PogoFeedData.Entry e,String id,Integer form,Integer costume,double lat,double lon,long now,NearbyData.Details details){
        return NearbyItem.reported(new NearbyData.ProviderRecord("PoGoCoordinates",e.id,id,e.dexId,form,costume,lat,lon,
            NearbyData.Accuracy.EXACT,e.expiresAt,now,details),Collections.singletonList("PoGoCoordinates"));
    }
}
