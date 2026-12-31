package dev.pgrazor;

import java.util.HashMap;

/** Foreground session only. A visit is final unless map loading explicitly timed out. */
final class HuntRun {
    static final int MAX_CHECKS=4096;
    static final long RETRY_MS=120000;
    static final int MAX_VISITS=3;
    private static final class Visit {
        int attempts;
        long retryAt=Long.MAX_VALUE;
    }
    private final HashMap<String,Visit> visits=new HashMap<>();
    private int checks,catches;
    int checkLimit,catchLimit;

    HuntRun(int checks,int catches){limits(checks,catches);}
    void limits(int checkLimit,int catchLimit){
        if(checkLimit<0||checkLimit>MAX_CHECKS||catchLimit<0||catchLimit>MAX_CHECKS)
            throw new IllegalArgumentException("Invalid run limit");
        this.checkLimit=checkLimit;this.catchLimit=catchLimit;
    }
    void checked(){checks++;}
    void caught(){catches++;}
    boolean finished(){return checkLimit>0&&checks>=checkLimit||catchLimit>0&&catches>=catchLimit;}
    String progress(){
        return checks+(checkLimit>0?"/"+checkLimit:"")+" checked · "+catches+(catchLimit>0?"/"+catchLimit:"")+" caught";
    }
    int size(){return visits.size();}
    int attempts(String pin,long now){
        Visit visit=visits.get(pin);
        if(visit==null)return 0;
        return now<visit.retryAt||visit.attempts>=MAX_VISITS?-1:visit.attempts;
    }
    void visit(String pin){
        Visit visit=visits.get(pin);
        if(visit==null){visit=new Visit();visits.put(pin,visit);}
        visit.attempts++;visit.retryAt=Long.MAX_VALUE;
    }
    void empty(String pin,long now){
        Visit visit=visits.get(pin);
        if(visit!=null&&visit.attempts<MAX_VISITS)visit.retryAt=now+RETRY_MS;
    }
}
