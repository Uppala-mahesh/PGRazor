package dev.pgrazor;

/** Saved targeting choices only. Loading never grants movement or permission to spend. */
final class HuntPreset {
    static final int MAX_COUNT=20,MAX_NAME=40;
    final String targets,excluded;
    final boolean focus,each;
    final int mask,checks,catches;

    HuntPreset(String targets,String excluded,boolean focus,boolean each,int mask,int checks,int catches){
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
        return "1|"+mask+"|"+(focus?1:0)+"|"+(each?1:0)+"|"+checks+"|"+catches+"|"+targets+"|"+excluded;
    }
    static HuntPreset decode(String data){
        if(data==null||data.length()>20100)throw new IllegalArgumentException();
        String[] parts=data.split("[|]",-1);
        if(parts.length!=8||!"1".equals(parts[0]))throw new IllegalArgumentException();
        HuntPreset preset=new HuntPreset(parts[6],parts[7],"1".equals(parts[2]),"1".equals(parts[3]),
            Integer.parseInt(parts[1]),Integer.parseInt(parts[4]),Integer.parseInt(parts[5]));
        if(!preset.encode().equals(data))throw new IllegalArgumentException();
        return preset;
    }
}
