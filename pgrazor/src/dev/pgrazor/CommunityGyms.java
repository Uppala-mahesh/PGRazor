package dev.pgrazor;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONException;
import org.json.JSONObject;

final class CommunityGyms {
    static final String[] TEAMS={"Choose your team","Mystic","Valor","Instinct"};
    static final int[] COLORS={0,0xff236bd2,0xffd33747,0xffe6a400};
    static final int FULL_MINUTES=500;
    static final ExecutorService worker=Executors.newSingleThreadExecutor();
    private static long nextScan;
    static final long SCAN_MS=120000L,RETRY_MS=15000L;
    private static final DefenderRefresh defenderMap=new DefenderRefresh();
    private static String scanProfile;
    final GymBattleRequest gym;
    final int team;

    CommunityGyms(JSONObject row,long now) throws JSONException {
        if(row.has("gym")||!row.has("key"))throw new IllegalArgumentException();
        gym=new GymBattleRequest(row,now);
        team=team(row.getString("team"));
        if(team==0||gym.species>10000)throw new IllegalArgumentException();
    }
    static int team(String name){
        for(int i=1;i<TEAMS.length;i++)if(TEAMS[i].equals(name))return i;
        return 0;
    }
    boolean sameRequest(CommunityGyms other){
        return gym.key.equals(other.gym.key)&&team==other.team&&gym.species==other.gym.species
            &&gym.lat==other.gym.lat&&gym.lon==other.gym.lon&&gym.reported==other.gym.reported
            &&gym.placed==other.gym.placed&&gym.expires==other.gym.expires;
    }
    static java.util.ArrayList<CommunityGyms> filter(org.json.JSONArray rows,String own,double lat,double lon,
                                                    int km,int minutes,int dex,long now){
        java.util.ArrayList<CommunityGyms> pins=new java.util.ArrayList<>();
        java.util.HashSet<String> seen=new java.util.HashSet<>();
        int ownTeam=team(own);
        if(ownTeam==0||!CooldownState.valid(lat,lon))return pins;
        for(int i=0;i<Math.min(GymBattleRequest.LIMIT,rows.length());i++){
            try{
                CommunityGyms pin=new CommunityGyms(rows.getJSONObject(i),now);
                GymBattleRequest g=pin.gym;
                if(pin.team!=ownTeam&&(dex==0||dex==g.species)&&CooldownState.distance(lat,lon,g.lat,g.lon)<=km
                    &&(minutes==0||g.placed>0&&now-g.placed>=minutes*60000L)&&seen.add(g.key))pins.add(pin);
            }catch(IllegalArgumentException|JSONException invalid){}
        }
        pins.sort(java.util.Comparator.comparingDouble(pin->CooldownState.distance(lat,lon,pin.gym.lat,pin.gym.lon)));
        return pins;
    }
    boolean mature(long now){return gym.placed>0&&now-gym.placed>=FULL_MINUTES*60000L;}
    String title(long now){
        return (mature(now)?"★ ":"")+TEAMS[team]+" · "+ShundoSniper.speciesName(gym.species,"#"+gym.species)
            +" · "+DefenderStore.age(gym.placed,1,now)+(gym.name.isEmpty()?"":" · "+gym.name);
    }
    static SharedPreferences prefs(Context c){return AccountProfiles.preferences(c,"community-gyms-v1");}
    static JSONObject call(Context c,String action,JSONObject body) throws Exception {
        return new JSONObject(SniperAccess.call(c,"/v1/community-gyms/"+action,body.toString()));
    }
    static boolean matches(JSONObject a,JSONObject b){
        return b!=null&&a.optString("gym").equals(b.optString("gym"))&&a.optInt("species")==b.optInt("species")
            &&a.optLong("at")==b.optLong("at")&&Double.compare(a.optDouble("lat"),b.optDouble("lat"))==0
            &&Double.compare(a.optDouble("lon"),b.optDouble("lon"))==0;
    }
    static void publish(Context c,String id,JSONObject row,long install,String team) throws Exception {
        SharedPreferences prefs=prefs(c);
        long now=System.currentTimeMillis();
        GymBattleRequest current=DefenderStore.request(c,id,install,now);
        if(!matches(row,DefenderStore.open(c).rows().optJSONObject(id)))throw new IllegalArgumentException("Defender changed. Refresh first.");
        String slot="post."+id;
        if(prefs.contains(slot))throw new IllegalArgumentException("Remove the previous listing in Community Gym Finder first.");
        GymBattleRequest post=current.share(GymBattleRequest.TTL,true,GymBattleRequest.newCancellation());
        JSONObject saved=new JSONObject(row.toString()).put("key",post.key).put("until",post.expires).put("pending",true);
        if(!prefs.edit().putString(slot,saved.toString()).commit())throw new IOException();
        try{
            if(!call(c,"publish",post.json().put("team",team)).getBoolean("ok"))throw new IOException();
            prefs.edit().putString(slot,saved.put("pending",false).toString()).apply();
        }catch(SniperAccess.Status e){
            if(e.code>=400&&e.code<500)prefs.edit().remove(slot).apply();
            throw e;
        }catch(SniperAccess.Denied e){prefs.edit().remove(slot).apply();throw e;}
    }
    static void remove(Context c,String slot,String key) throws Exception {
        SharedPreferences p=prefs(c);
        if(!key.equals(new JSONObject(p.getString(slot,"{}")).optString("key")))return;
        if(!call(c,"remove",new JSONObject().put("key",key)).getBoolean("ok"))throw new IOException();
        p.edit().remove(slot).apply();
    }
    static void reconcile(Context c,JSONObject rows){
        String owner=AccountProfiles.currentId();
        worker.execute(()->{
            if(!java.util.Objects.equals(owner,AccountProfiles.currentId()))return;
            SharedPreferences p=prefs(c);
            for(Map.Entry<String,?> item:p.getAll().entrySet()){
                if(!java.util.Objects.equals(owner,AccountProfiles.currentId()))return;
                String slot=item.getKey();
                if(!slot.startsWith("post."))continue;
                try{
                    JSONObject saved=new JSONObject((String)item.getValue());
                    if(saved.getLong("until")<=System.currentTimeMillis())p.edit().remove(slot).apply();
                    else if(rows!=null&&!matches(saved,rows.optJSONObject(slot.substring(5))))
                        remove(c,slot,saved.getString("key"));
                }catch(Exception ignored){/* Retry on the next complete inventory. */}
            }
        });
    }
    static void tick(Context c){
        long now=SystemClock.elapsedRealtime();
        String profile=AccountProfiles.currentId();
        if(!java.util.Objects.equals(scanProfile,profile))defenderMap.cancel();
        if(now<nextScan&&java.util.Objects.equals(scanProfile,profile))return;
        scanProfile=profile;
        nextScan=now+SCAN_MS;
        SharedPreferences p=prefs(c);
        for(String slot:p.getAll().keySet())if(slot.startsWith("post.")){
            reconcile(c.getApplicationContext(),null);
            if(!SniperAccess.signedIn(c)){defenderMap.cancel();return;}
            if(MultiAccount.running()||SmartHunt.running()||OneShotAutomation.enabled()){
                defenderMap.cancel();
                if(!OneShotAutomation.readingDefenders())nextScan=now+RETRY_MS;
                return;
            }
            if(!defenderMap.ready(now)){nextScan=now+DefenderRefresh.CHECK_MS;return;}
            try{OneShotAutomation.readDefenders();defenderMap.cancel();}
            catch(IllegalStateException busy){defenderMap.cancel();nextScan=now+RETRY_MS;}
            break;
        }
    }
}
