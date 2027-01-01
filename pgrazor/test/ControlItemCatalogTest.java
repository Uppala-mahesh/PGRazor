package dev.pgrazor;
public final class ControlItemCatalogTest {
    static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
    static void flag(String name,boolean value)throws Exception{java.lang.reflect.Field f=Control.class.getDeclaredField(name);f.setAccessible(true);f.setBoolean(null,value);}
    public static void main(String[] args)throws Exception{
        Control.connect();
        check(Control.automationWait().contains("resume"),"Background readiness");
        flag("foreground",true);AccountProfiles.verified=false;
        check(!Control.automationReady()&&Control.automationWait().contains("verification"),"Account verification required");
        AccountProfiles.verified=true;
        check(Control.automationWait().contains("location controls"),"Await stationary activation");
        Control.engine.enabled=true;
        Control.configureQuickSummary(true);
        check(!Control.automationReady()&&Control.automationWait().contains("catch support"),"Catch initialization");
        Control.setQuickSummaryReady(true,"Ready");
        check(!Control.automationReady()&&Control.automationWait().contains("inventory"),"Inventory initialization");
        Control.setItemReady(true,"Ready");
        check(Control.automationReady()&&Control.automationWait().isEmpty(),"Ready after final signal");
        android.os.SystemClock.now+=8001;
        check(!Control.automationReady()&&Control.automationWait().contains("heartbeat"),"Expired heartbeat");
        Control.renewLease();
        check(Control.itemAccessAllowed(),"Shared item readiness remains available with auto-discard off");
        check(!Control.itemTransferEnabled()&&Control.itemCatalogMode()==0,"Idle disabled transfer requests no bag scan");
        Control.requestItemCatalog();check(Control.itemCatalogMode()==2,"Opening inventory settings explicitly requests catalog");
        android.os.SystemClock.now+=5001;Control.renewLease();check(Control.itemCatalogMode()==0,"Closed settings demand expires");
        Control.requestBerryCatalog();check(Control.itemCatalogMode()==1,"Buddy controls request only berry quantities");
        android.os.SystemClock.now+=5001;Control.renewLease();check(Control.itemCatalogMode()==0,"Berry UI demand expires");
        flag("vgpReady",true);
        check(!Control.requestHuntSpin("test"),"Restocking requires opt-in");
        flag("huntRestock",true);
        Control.requestHuntSpin("test");
        check(Control.huntSpin()&&Control.vgpOptions()==2&&!Control.otherAutopilot(),"Spin only, no conflicting user Autopilot");
        AccountProfiles.id="other";check(!Control.huntSpin(),"Profile switches block spins");
        AccountProfiles.id="test";android.os.SystemClock.now+=3001;Control.renewLease();
        check(!Control.huntSpin(),"Paused hunts cannot keep spinning");
        Control.endHuntSpin();flag("huntRestock",false);flag("vgpReady",false);
        long empty=android.os.SystemClock.now;
        Control.setItemCatalog("1|PokeBall|10");
        check(!Control.ballsAvailableAfter(empty),"Pre-failure catalog ignored");
        android.os.SystemClock.now++;
        Control.setItemCatalog("4|MasterBall|1\n3|UltraBall|0");
        check(!Control.ballsAvailableAfter(empty),"No use of Master Ball or saved counts");
        Control.setItemCatalog("2|GreatBall|1");
        check(Control.ballsAvailableAfter(empty),"Fresh ordinary ball stock");
        AccountProfiles.id="other";
        check(!Control.ballsAvailableAfter(empty),"Wrong profile blocked");
        AccountProfiles.id="test";
        Control.setBerryReady(true);Control.setRaidPremiumCatch(true);Control.setAutoBerry(0);
        Control.setEncounterBerryEnabled(false);
        check(!Control.berriesAllowed(),"Raid premium catch respects the berry master switch");
        Control.setEncounterBerryEnabled(true);
        check(Control.berriesAllowed()&&Control.autoBerry()==0&&Control.effectiveBerryPriority().isEmpty(),
                "Premium raids can use berries without changing the empty regular priority");
        Control.setBerryReady(false);check(!Control.berriesAllowed(),"Inventory readiness still required");
        Control.setRaidPremiumCatch(false);Control.setEncounterBerry(true,false);
        check(Control.itemCatalogMode()==1,"Visible catch overlay requests only berry quantities");
        Control.setEncounterBerry(false,false);check(Control.itemCatalogMode()==0,"Leaving encounter stops berry sampling");
        Control.requestItemCatalog();flag("foreground",false);check(Control.itemCatalogMode()==0,"Background cannot request a catalog");
        flag("foreground",true);check(Control.itemAccessAllowed(),"Shared availability was not tied to auto-discard");
        System.out.println("PASS: Control demand-driven inventory and berry sampling");
    }
}
