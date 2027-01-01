package dev.pgrazor;

/** Versioned draft. Loading restores controls only; travel and spending require a new Start. */
final class HuntPreset {
    static final int MAX_COUNT=20,MAX_NAME=40;
    final String targets,excluded;
    final boolean focus,each;
    final int mask,checks,catches;
    final Options options;

    static final class Options {
        final SmartHunt.Travel mode;
        final boolean automatic,collector,background,mighty,adaptive;
        final int radius,minutes,dust,form,costume,dailies,catchWindow,dustWindow,windowMinutes;
        Options(SmartHunt.Travel mode,boolean automatic,boolean collector,boolean background,boolean mighty,boolean adaptive,
                int radius,int minutes,int dust,int form,int costume,int dailies,int catchWindow,int dustWindow,int windowMinutes){
            if(mode==null||catchWindow<0||catchWindow>Hunt.MAX_GOAL||dustWindow<0||dustWindow>Hunt.MAX_DUST_GOAL
                    ||windowMinutes<0||windowMinutes>Hunt.MAX_DUST_MINUTES||dailies<0)throw new IllegalArgumentException();
            new HuntGoal(0,radius,minutes,dust,form,costume);
            this.mode=mode;this.automatic=automatic;this.collector=collector;this.background=background;
            this.mighty=mighty;this.adaptive=adaptive;this.radius=radius;this.minutes=minutes;this.dust=dust;
            this.form=form;this.costume=costume;this.dailies=dailies;
            this.catchWindow=catchWindow;this.dustWindow=dustWindow;this.windowMinutes=windowMinutes;
        }
        int flags(){return (automatic?1:0)|(collector?2:0)|(background?4:0)|(mighty?8:0)|(adaptive?16:0);}
        String encode(){
            return mode.name()+"|"+flags()+"|"+radius+"|"+minutes+"|"+dust+"|"+form+"|"+costume+"|"+
                dailies+"|"+catchWindow+"|"+dustWindow+"|"+windowMinutes;
        }
        String summary(){
            return (radius>0?" · "+radius+" m":"")+(minutes>0?" · "+minutes+" min":"")+
                (dust>0?" · "+dust+" dust":"")+(form>0?" · form "+form:"")+(costume>0?" · costume "+costume:"")+
                (collector?" · Collector":"")+(background?" · background":"")+(mighty?" · Mighty":"")+(adaptive?" · adaptive berries":"");
        }
    }

    HuntPreset(String targets,String excluded,boolean focus,boolean each,int mask,int checks,int catches){
        this(targets,excluded,focus,each,mask,checks,catches,null);
    }
    HuntPreset(String targets,String excluded,boolean focus,boolean each,int mask,int checks,int catches,Options options){
        this.options=options;
        if((mask&Hunt.ACTIVE)==0||(mask&~Hunt.ALL)!=0||each&&!focus
                ||(mask&Hunt.ZERO)!=0&&(mask&Hunt.PERFECT)!=0
                ||(mask&Hunt.UPGRADE)!=0&&(mask&(Hunt.MISSING|Hunt.ZERO))!=0
                ||checks<0||checks>HuntRun.MAX_CHECKS||catches<0||catches>HuntRun.MAX_CHECKS
                ||checks>0&&catches>checks||new Hunt.Species(targets,focus,excluded).count()==0)
            throw new IllegalArgumentException();
        this.targets=targets;this.excluded=excluded;this.focus=focus;this.each=each;
        this.mask=mask;this.checks=checks;this.catches=catches;
    }
    static boolean validName(String name){
        return name!=null&&!name.trim().isEmpty()&&name.length()<=MAX_NAME&&!name.matches("(?s).*\\p{Cntrl}.*");
    }
    String encode(){
        return (options==null?"1|":"2|")+mask+"|"+(focus?1:0)+"|"+(each?1:0)+"|"+checks+"|"+catches+"|"+targets+"|"+excluded+(options==null?"":"|"+options.encode());
    }
    static HuntPreset decode(String data){
        if(data==null||data.length()>20200)throw new IllegalArgumentException();
        String[] parts=data.split("[|]",-1);
        Options options=null;
        if(parts.length==19&&"2".equals(parts[0])){
            int flags=Integer.parseInt(parts[9]);
            options=new Options(SmartHunt.Travel.valueOf(parts[8]),(flags&1)!=0,(flags&2)!=0,(flags&4)!=0,(flags&8)!=0,(flags&16)!=0,
                Integer.parseInt(parts[10]),Integer.parseInt(parts[11]),Integer.parseInt(parts[12]),Integer.parseInt(parts[13]),
                Integer.parseInt(parts[14]),Integer.parseInt(parts[15]),Integer.parseInt(parts[16]),Integer.parseInt(parts[17]),Integer.parseInt(parts[18]));
        }else if(parts.length!=8||!"1".equals(parts[0]))throw new IllegalArgumentException();
        HuntPreset preset=new HuntPreset(parts[6],parts[7],"1".equals(parts[2]),"1".equals(parts[3]),
            Integer.parseInt(parts[1]),Integer.parseInt(parts[4]),Integer.parseInt(parts[5]),options);
        if(!preset.encode().equals(data))throw new IllegalArgumentException();
        return preset;
    }
}
