package dev.pgrazor;

/**
 * Leases the game map before a defender read and gives a new map POI snapshot
 * a bounded chance to arrive. Every retry leases again instead of relying on a
 * snapshot from an earlier attempt.
 */
final class DefenderRefresh {
    static final long MAP_WAIT_MS=2000L,CHECK_MS=500L;
    private boolean waiting;
    private long waitUntil;

    boolean ready(long now){
        Control.leaseMapPoi();
        if(!Control.mapPoiAllowed()||!Control.mapPoiSnapshot().isEmpty()){
            waiting=false;
            return true;
        }
        if(!waiting){waiting=true;waitUntil=now+MAP_WAIT_MS;return false;}
        if(now>=waitUntil){waiting=false;return true;}
        return false;
    }

    void cancel(){waiting=false;}
}
