package dev.pgrazor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/** Immutable preset snapshots, advanced only by the foreground hunt. */
final class HuntQueue {
    static final class Stage {
        final String name;
        final HuntPreset preset;
        final Hunt.Species species;
        Stage(String name,HuntPreset p){
            if(!HuntPreset.validName(name)||p==null)throw new IllegalArgumentException("Invalid preset");
            this.name=name;preset=p;
            species=new Hunt.Species(p.targets,p.focus,p.excluded);
        }
        String label(){
            int mask=preset.mask;
            String rules=((mask&Hunt.SHINY)!=0?" · shiny":"")+((mask&Hunt.PERFECT)!=0?" · perfect":"")
                +((mask&Hunt.ZERO)!=0?" · zero IV":"")+((mask&Hunt.COSTUME)!=0?" · costume":"")
                +((mask&Hunt.DUST)!=0?" · bonus dust":"")+((mask&Hunt.MISSING)!=0?" · absent":"")
                +((mask&Hunt.MISSING_SHINY)!=0?" · missing shiny":"")+((mask&Hunt.UPGRADE)!=0?" · better IVs":"")
                +((mask&Hunt.SKIP_SHUNDO)!=0?" · skip owned Shundos":"")+((mask&Hunt.SKIP_PERFECT)!=0?" · skip owned Hundos":"")
                +((mask&Hunt.LOADED)!=0?" · loaded only":"");
            return name+" · "+(preset.focus?species.count()+" species":"all species")+rules+
                (species.excluded>0?" · "+species.excluded+" excluded":"")+
                (preset.checks>0?" · "+preset.checks+" checks":"")+
                (preset.catches>0?" · "+preset.catches+" catches":"")+
                (preset.each?" · one each":"")+(preset.options==null?"":preset.options.summary());
        }
        SmartHunt.Travel mode(SmartHunt.Travel fallback){
            return preset.options==null?fallback:preset.options.mode;
        }
    }
    static String movement(SmartHunt.Travel mode){
        switch(mode){
            case FEED:return "PoGoCoordinates · auto-teleport";
            case MIXED:return "Walk up to "+(int)NearbyController.TELEPORT_METERS+" m, otherwise teleport";
            case TELEPORT:return "Teleport";
            case WALK:return "Walk";
            default:return "Stay here";
        }
    }
    interface Recovery { void save(HuntQueue plan); void clear(); }
    private Recovery recovery;
    void track(Recovery value){recovery=value;value.save(this);}
    void clearRecovery(){if(recovery!=null){recovery.clear();recovery=null;}}
    LinkedHashMap<String,HuntPreset> remaining(){
        LinkedHashMap<String,HuntPreset> picks=new LinkedHashMap<>();
        for(int i=index;i<stages.size();i++)picks.put(stages.get(i).name,stages.get(i).preset);
        return picks;
    }
    private final int[] tiers;
    private final ArrayList<Stage> stages=new ArrayList<>();
    final int minutes,radius,dailies;
    final SmartHunt.Travel travel;
    final String owner;
    private int index;
    private final StringBuilder history=new StringBuilder();
    HuntQueue(String owner,LinkedHashMap<String,HuntPreset> picks,int minutes,int radius,SmartHunt.Travel travel,int dailies){
        this(owner,picks,minutes,radius,travel,dailies,null);
    }
    HuntQueue(String owner,LinkedHashMap<String,HuntPreset> picks,int minutes,int radius,SmartHunt.Travel travel,int dailies,int[] collectorTiers){
        tiers=collectorTiers==null?null:collectorTiers.clone();
        if(owner==null||owner.isEmpty()||picks.isEmpty()||picks.size()>HuntPreset.MAX_COUNT||travel==null)
            throw new IllegalArgumentException("Choose at least one preset.");
        if(minutes<1||minutes>Hunt.MAX_DUST_MINUTES/picks.size())
            throw new IllegalArgumentException("Enter 1–"+Hunt.MAX_DUST_MINUTES/picks.size()+" minutes per preset.");
        if(radius<0||radius>HuntGoal.MAX_RADIUS)throw new IllegalArgumentException("Review the search radius.");
        for(Map.Entry<String,HuntPreset> entry:picks.entrySet()){
            Stage s=new Stage(entry.getKey(),entry.getValue());
            HuntPreset.Options o=s.preset.options;
            if(o!=null&&!o.automatic)throw new IllegalArgumentException("Remove monitoring-only preset "+s.name+".");
            if(o!=null&&o.collector){
                if(tiers==null)throw new IllegalArgumentException("Collector thresholds unavailable.");
                new HuntGoal(0,0,0,0,0,0).collector(tiers);
            }
            if(s.mode(travel)==SmartHunt.Travel.FEED&&(s.preset.mask&Hunt.LOADED)!=0)
                throw new IllegalArgumentException("Remove the loaded-only rule from "+s.name+".");
            if(s.mode(travel)!=SmartHunt.Travel.LOCAL&&!s.preset.focus&&
                (o==null||!o.collector&&!o.background&&!o.mighty&&o.dust==0&&o.form==0&&o.costume==0)&&
                (s.preset.mask&~(Hunt.ACTIVE|Hunt.ALERT|Hunt.LOADED|Hunt.SKIP_SHUNDO|Hunt.SKIP_PERFECT))==0)
                throw new IllegalArgumentException("Set a travel target for "+s.name+".");
            stages.add(s);
        }
        this.owner=owner;this.minutes=minutes;this.radius=radius;this.travel=travel;this.dailies=dailies;
    }
    SmartHunt.Travel mode(){return current().mode(travel);}
    boolean uses(SmartHunt.Travel movement){
        for(Stage s:stages)if(s.mode(travel)==movement)return true;
        return false;
    }
    boolean moves(){
        for(Stage s:stages)if(s.mode(travel)!=SmartHunt.Travel.LOCAL)return true;
        return false;
    }
    HuntGoal goal(long now){
        HuntPreset.Options o=current().preset.options;
        if(o==null)return new HuntGoal(now,radius,minutes,0,0,0);
        int distance=radius==0?o.radius:o.radius==0?radius:Math.min(o.radius,radius);
        HuntGoal next=new HuntGoal(now,distance,o.minutes==0?minutes:Math.min(minutes,o.minutes),o.dust,o.form,o.costume);
        next.background=o.background;next.mighty=o.mighty;next.adaptiveBerries=o.adaptive;
        if(o.collector)next.collector(tiers);
        return next;
    }
    Stage current(){return stages.get(index);}
    String title(){return (index+1)+"/"+stages.size()+" · "+current().name;}
    boolean more(){return index+1<stages.size();}
    String history(){return history.toString();}
    boolean advance(String result){
        if(!more())return false;
        history.append(title()).append(" · ").append(result).append('\n');
        index++;
        if(recovery!=null)recovery.save(this);
        return true;
    }
    String review(){
        StringBuilder text=new StringBuilder();
        for(int i=0;i<stages.size();i++)text.append(i+1).append(". ").append(stages.get(i).label()).append(" · ").append(movement(stages.get(i).mode(travel))).append('\n');
        return text.toString();
    }
}
