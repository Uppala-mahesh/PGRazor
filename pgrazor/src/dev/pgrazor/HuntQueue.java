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
                (preset.each?" · one each":"");
        }
    }
    private final ArrayList<Stage> stages=new ArrayList<>();
    final int minutes,radius,dailies;
    final SmartHunt.Travel travel;
    final String owner;
    private int index;
    private final StringBuilder history=new StringBuilder();
    HuntQueue(String owner,LinkedHashMap<String,HuntPreset> picks,int minutes,int radius,SmartHunt.Travel travel,int dailies){
        if(owner==null||owner.isEmpty()||picks.isEmpty()||picks.size()>HuntPreset.MAX_COUNT||travel==null)
            throw new IllegalArgumentException("Choose at least one preset.");
        if(minutes<1||minutes>Hunt.MAX_DUST_MINUTES/picks.size())
            throw new IllegalArgumentException("Enter 1–"+Hunt.MAX_DUST_MINUTES/picks.size()+" minutes per preset.");
        if(radius<0||radius>HuntGoal.MAX_RADIUS)throw new IllegalArgumentException("Review the search radius.");
        for(Map.Entry<String,HuntPreset> entry:picks.entrySet()){
            Stage s=new Stage(entry.getKey(),entry.getValue());
            if(travel==SmartHunt.Travel.FEED&&(s.preset.mask&Hunt.LOADED)!=0)
                throw new IllegalArgumentException("Remove the loaded-only rule from "+s.name+".");
            if(travel!=SmartHunt.Travel.LOCAL&&!s.preset.focus&&
                (s.preset.mask&~(Hunt.ACTIVE|Hunt.ALERT|Hunt.LOADED|Hunt.SKIP_SHUNDO|Hunt.SKIP_PERFECT))==0)
                throw new IllegalArgumentException("Set a travel target for "+s.name+".");
            stages.add(s);
        }
        this.owner=owner;this.minutes=minutes;this.radius=radius;this.travel=travel;this.dailies=dailies;
    }
    Stage current(){return stages.get(index);}
    String title(){return (index+1)+"/"+stages.size()+" · "+current().name;}
    boolean more(){return index+1<stages.size();}
    String history(){return history.toString();}
    boolean advance(String result){
        if(!more())return false;
        history.append(title()).append(" · ").append(result).append('\n');
        index++;
        return true;
    }
    String review(){
        StringBuilder text=new StringBuilder();
        for(int i=0;i<stages.size();i++)text.append(i+1).append(". ").append(stages.get(i).label()).append('\n');
        return text.toString();
    }
}
