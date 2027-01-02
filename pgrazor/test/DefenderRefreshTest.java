package dev.pgrazor;

import android.os.SystemClock;

public final class DefenderRefreshTest {
    private static void require(boolean ok,String what){if(!ok)throw new AssertionError(what);}

    public static void main(String[] args){
        DefenderRefresh refresh=new DefenderRefresh();
        SystemClock.now=1000;
        require(!refresh.ready(SystemClock.now),"a lease waits for map POIs when no snapshot exists");
        require(Control.leases==1,"first attempt leases the map");
        require(Control.mapPoiAllowed(),"retry keeps the map lease alive");

        SystemClock.now=1500;
        require(!refresh.ready(SystemClock.now),"still waiting before the timeout");
        require(Control.leases==2,"polling renews the map lease");

        SystemClock.now=2000;
        Control.snapshot="{\"points\":[]}";Control.snapshotAt=SystemClock.now;
        require(refresh.ready(SystemClock.now),"a fresh snapshot starts the read before the timeout");
        require(Control.leases==3,"snapshot attempt leases the map");

        SystemClock.now=15000;
        require(Control.mapPoiSnapshot().isEmpty(),"the earlier snapshot expired before retry");
        require(!refresh.ready(SystemClock.now),"a retry waits for a fresh snapshot instead of reusing an expired one");
        require(Control.leases==4&&Control.leaseAt==15000,"retry leases the map again");

        refresh.cancel();
        SystemClock.now=30000;
        require(!refresh.ready(SystemClock.now),"a busy retry starts a new wait");
        require(Control.leases==5&&Control.leaseAt==30000,"a busy retry re-leases before reading");
        require(!refresh.ready(SystemClock.now+1999),"a cancelled wait starts from zero");
        require(refresh.ready(SystemClock.now+2000),"an empty map cannot block forever");
        require(Control.mapPoiSnapshot().isEmpty(),"the timeout read is bounded without a usable snapshot");

        refresh.cancel();
        Control.snapshot="";Control.live=false;
        SystemClock.now=50000;
        require(refresh.ready(SystemClock.now),"an offline host does not wait for map POIs");
        require(Control.leases==8,"offline attempt still requests a lease");

        System.out.println("PASS DefenderRefresh: leases, bounded map wait, retry re-lease and offline start");
    }
}
