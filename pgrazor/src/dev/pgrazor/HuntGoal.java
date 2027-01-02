package dev.pgrazor;

/** One automatic run. Keep transient limits out of saved rules and account backups. */
final class HuntGoal {
    static final int MAX_RADIUS=(int)(NearbyController.RADIUS_KM*1000);
    static final long FRESH_MS=120000;
    final int radius,minutes,dust,form,costume;
    final long started;
    int dailies;
    private String medalName="";
    private java.util.BitSet species;
    java.util.function.Supplier<java.util.BitSet> showcase;
    Hunt.Objectives objectives;
    private int size;
    static final int XXS=1,XXL=5;
    void medal(String name,java.util.BitSet targets,int feedSize){
        if(name==null||name.isEmpty()||feedSize!=0&&feedSize!=XXS&&feedSize!=XXL)throw new IllegalArgumentException();
        medalName=name;
        species=(java.util.BitSet)targets.clone();
        size=feedSize;
    }
    boolean medalRun(){return !medalName.isEmpty();}
    String medalName(){return medalName;}
    int speciesCount(){return species==null?0:species.cardinality();}
    boolean targetSpecies(int dex){return species==null||species.isEmpty()||dex>0&&species.get(dex);}
    int feedSize(){return size;}
    boolean targetSize(int actual){return size==0||size==actual;}
    boolean background,mighty,adaptiveBerries;
    private static final String CANDY="|B=708,705",RARE="|B=706,701";
    boolean acceptsTraits(Object scene,Object strong){
        return (!background||Boolean.TRUE.equals(scene))&&(!mighty||Boolean.TRUE.equals(strong));
    }
    String berries(boolean rare){
        return !adaptiveBerries?"":rare?RARE:CANDY;
    }
    private long sample=-1;
    private double baseline=Double.NaN;
    private int gained;
    private int[] tiers;
    private long lifetime=-1,initial=-1,threshold=-1,confirmed;
    void collector(int[] goals){
        if(goals==null||goals.length==0)throw new IllegalArgumentException();
        int prior=0;
        for(int value:goals){
            if(value<=prior)throw new IllegalArgumentException();
            prior=value;
        }
        tiers=goals.clone();
    }
    boolean collecting(){return tiers!=null;}
    boolean needsStats(){return dust>0||collecting();}
    private java.util.function.IntConsumer saveCount;
    private int priorCount,runCatches;
    void checkpoint(int count,java.util.function.IntConsumer save){
        if(!medalRun()||collecting()||count<0||save==null)throw new IllegalArgumentException();
        priorCount=count;saveCount=save;
    }
    void caught(){
        if(initial>=0)confirmed++;
        if(saveCount!=null)saveCount.accept(priorCount+(++runCatches));
    }
    private long progress(){return Math.max(lifetime,initial+confirmed);}
    boolean medalReached(){return threshold>=0&&progress()>=threshold;}
    boolean observeCaught(long now,long at,double count){
        if(!collecting())return true;
        if(at<started||at>now||now-at>FRESH_MS||!Double.isFinite(count)||count<0||
                count!=Math.floor(count)||count<lifetime)return false;
        lifetime=(long)count;
        if(initial<0){
            initial=lifetime;
            threshold=tiers[tiers.length-1];
            for(int level:tiers)if(level>initial){threshold=level;break;}
        }
        return true;
    }

    HuntGoal(long start,int radius,int minutes,int dust,int form,int costume){
        if(radius<0||radius>MAX_RADIUS||minutes<0||minutes>Hunt.MAX_DUST_MINUTES||
            dust<0||dust>Hunt.MAX_DUST_GOAL||form<0||costume<0)throw new IllegalArgumentException();
        started=start;this.radius=radius;this.minutes=minutes;this.dust=dust;this.form=form;this.costume=costume;
    }
    boolean variant(Integer actualForm,Integer actualCostume){
        return (form==0||actualForm!=null&&actualForm==form)&&(costume==0||actualCostume!=null&&actualCostume==costume);
    }
    boolean contains(double meters){return Double.isFinite(meters)&&meters>=0&&meters<=(radius==0?MAX_RADIUS:radius);}
    long remaining(long now){return minutes==0?Long.MAX_VALUE:Math.max(0,minutes*60000L-(now-started));}
    boolean expired(long now){return remaining(now)==0;}
    boolean reached(){return medalReached()||dust>0&&gained>=dust;}
    boolean observe(long now,long at,double earned){
        if(dust==0)return true;
        if(at<started||at>now||now-at>FRESH_MS||at<sample||!Double.isFinite(earned)||earned<0)return false;
        if(Double.isNaN(baseline))baseline=earned;
        if(earned-baseline<gained)return false;
        sample=at;gained=(int)(earned-baseline);return true;
    }
    int priority(int dex){return dust==0?0:CatchDust.bonus(dex);}
    String status(long now){
        String line=medalRun()?" · "+medalName:dust==0?"":" · "+gained+"/"+dust+" dust";
        if(objectives!=null)line+=" · "+objectives.earned+" credited · "+objectives.open+" remaining"
            +(objectives.unknown==0?"":" · "+objectives.unknown+" unverified");
        if(threshold>=0)line+=" · "+progress()+"/"+threshold+" Collector";
        if(minutes>0)line+=" · "+Math.max(0,(minutes*60000L-(now-started)+59999)/60000)+" min left";
        return line;
    }
}
