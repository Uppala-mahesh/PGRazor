package dev.pgrazor;

import java.util.HashMap;

/** Foreground session only. A visit is final unless map loading explicitly timed out. */
final class HuntRun {
    static final int MAX_CHECKS=4096;
    static final long RETRY_MS=120000;
    static final int MAX_VISITS=3;
    private static final class Visit {
        int attempts;
        long expires;
        String encounter;
        long retryAt=Long.MAX_VALUE;
    }
    private final HashMap<String,Visit> visits=new HashMap<>();
    private int checks,catches,retired;
    private long nextExpiry=Long.MAX_VALUE;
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
    int size(){return retired+visits.size();}
    boolean space(long wall,java.util.Set<String> tried){
        if(visits.size()<MAX_CHECKS&&tried.size()<MAX_CHECKS)return true;
        if(wall>=nextExpiry){
            nextExpiry=Long.MAX_VALUE;
            java.util.Iterator<Visit> it=visits.values().iterator();
            while(it.hasNext()){
                Visit v=it.next();
                if(v.expires<=0)continue;
                if(v.expires<=wall){
                    if(v.encounter!=null)tried.remove(v.encounter);
                    it.remove();retired++;
                }else nextExpiry=Math.min(nextExpiry,v.expires);
            }
        }
        return visits.size()<MAX_CHECKS&&tried.size()<MAX_CHECKS;
    }
    int attempts(String pin,long now){
        Visit visit=visits.get(pin);
        if(visit==null)return 0;
        return now<visit.retryAt||visit.attempts>=MAX_VISITS?-1:visit.attempts;
    }
    void visit(String pin){visit(pin,null,0);}
    void visit(String pin,String encounter,long expires){
        Visit visit=visits.get(pin);
        if(visit==null){visit=new Visit();visits.put(pin,visit);}
        if(expires>0){
            visit.expires=Math.max(visit.expires,expires);
            visit.encounter=encounter;
            nextExpiry=Math.min(nextExpiry,expires);
        }
        visit.attempts++;visit.retryAt=Long.MAX_VALUE;
    }
    void empty(String pin,long now){
        Visit visit=visits.get(pin);
        if(visit!=null&&visit.attempts<MAX_VISITS)visit.retryAt=now+RETRY_MS;
    }
}
