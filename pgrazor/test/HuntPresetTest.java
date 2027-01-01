package dev.pgrazor;

import java.util.LinkedHashMap;

public final class HuntPresetTest {
    static void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);}
    static void reject(Runnable work){
        try{work.run();throw new AssertionError("Expected rejection");}
        catch(IllegalArgumentException expected){}
    }
    static HuntPreset make(SmartHunt.Travel travel,boolean auto,int mask){
        HuntPreset.Options o=new HuntPreset.Options(travel,auto,true,true,true,true,
            1500,15,5000,123,456,1,30,3000,9);
        return new HuntPreset("25,415","7",true,true,mask,40,2,o);
    }
    static final class Checkpoint implements HuntQueue.Recovery {
        LinkedHashMap<String,HuntPreset> stages;
        public void save(HuntQueue q){stages=q.remaining();}
        public void clear(){stages=null;}
    }
    public static void main(String[] args){
        HuntPreset legacy=HuntPreset.decode("1|1|1|0|0|0|25|");
        check(legacy.options==null,"legacy has no movement or spending choice");
        for(SmartHunt.Travel mode:SmartHunt.Travel.values()){
            HuntPreset preset=make(mode,true,Hunt.ACTIVE|Hunt.SHINY);
            HuntPreset copy=HuntPreset.decode(preset.encode());
            HuntPreset.Options o=copy.options;
            check(copy.encode().equals(preset.encode())&&o.mode==mode&&o.automatic&&o.collector&&o.background&&o.mighty
                &&o.adaptive&&o.dailies==1&&o.catchWindow==30&&o.dustWindow==3000&&o.windowMinutes==9,"full draft round trip");
        }
        HuntPreset feed=make(SmartHunt.Travel.FEED,true,Hunt.ACTIVE);
        reject(()->HuntPreset.decode(feed.encode().replace("|FEED|","|UNKNOWN|")));
        reject(()->HuntPreset.decode(feed.encode().replace("|31|","|32|")));
        reject(()->HuntPreset.decode(feed.encode().replace("|1500|","|-1|")));
        reject(()->HuntPreset.decode(feed.encode()+"|"));
        LinkedHashMap<String,HuntPreset> stages=new LinkedHashMap<>();
        stages.put("Feed",feed);
        stages.put("Legacy",legacy);
        reject(()->new HuntQueue("owner",stages,30,500,SmartHunt.Travel.LOCAL,0));
        int[] tiers={30,500};
        HuntQueue q=new HuntQueue("owner",stages,30,500,SmartHunt.Travel.LOCAL,0,tiers);
        Checkpoint checkpoint=new Checkpoint();
        q.track(checkpoint);
        check(checkpoint.stages.size()==2&&q.moves()&&q.mode()==SmartHunt.Travel.FEED,"stage overrides default local");
        HuntGoal g=q.goal(10);
        check(g.radius==500&&g.minutes==15&&g.form==123&&g.costume==456&&g.dust==5000&&g.background
            &&g.mighty&&g.adaptiveBerries&&g.collecting()&&g.dailies==0,"stricter limits and explicit task selection");
        check(q.advance("caught")&&q.mode()==SmartHunt.Travel.LOCAL&&q.goal(20).form==0,"legacy fallback without leakage");
        check(checkpoint.stages.size()==1&&checkpoint.stages.containsKey("Legacy"),"completed stages removed");
        q.clearRecovery();
        check(checkpoint.stages==null,"normal stop clears checkpoint");
        stages.put("Feed",make(SmartHunt.Travel.WALK,false,Hunt.ACTIVE));
        reject(()->new HuntQueue("owner",stages,30,0,SmartHunt.Travel.FEED,0,tiers));
        stages.put("Feed",make(SmartHunt.Travel.FEED,true,Hunt.ACTIVE|Hunt.LOADED));
        reject(()->new HuntQueue("owner",stages,30,0,SmartHunt.Travel.LOCAL,0,tiers));
        System.out.println("Smart Hunt presets and queue recovery passed");
    }
}
