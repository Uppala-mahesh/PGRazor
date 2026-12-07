package dev.pgrazor;

import java.io.*;
import java.time.*;

public final class DefenderCoinLedgerTest {
    private static final ZoneId ZONE=ZoneId.of("Asia/Kolkata");
    private static final Instant START=Instant.parse("2026-12-07T09:00:00Z");
    private static Instant plus(long minutes){return START.plus(Duration.ofMinutes(minutes));}
    private static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    private static void coins(long minutes,int expected){
        check(DefenderCoinLedger.estimate(START,plus(minutes))==expected,"minutes="+minutes);
    }
    private static void rejectedLabel(DefenderCoinLedger ledger,DefenderCoinLedger.Entry entry,
            String input,String message){
        String previous=entry.name();
        try {
            ledger.rename(entry.id,input);
            throw new AssertionError("invalid label accepted");
        } catch(IllegalArgumentException error) {
            check(message.equals(error.getMessage()),"expected field guidance: "+message);
        }
        check(previous.equals(entry.name()),"invalid edit changed saved label");
    }
    private static void renameKeepsHistory() throws Exception {
        DefenderCoinLedger ledger=new DefenderCoinLedger();
        DefenderCoinLedger.Entry first=ledger.add("Wrong label",START);
        DefenderCoinLedger.Entry second=ledger.add("Park",START);
        ledger.markReturned(first.id,plus(500),ZONE);
        ledger.resetToday(plus(500),ZONE);
        ledger.rename(first.id,"  Library  ");
        rejectedLabel(ledger,first,"  ","Enter a gym label.");
        rejectedLabel(ledger,first,"x".repeat(81),"Use 80 characters or fewer.");
        rejectedLabel(ledger,first,"North\nPark","Keep the gym label on one line.");
        ledger.rename(second.id,"x".repeat(80));
        check(second.name().length()==80,"80-character label is accepted");
        ledger.rename(second.id,"West park");
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        ledger.write(bytes);
        DefenderCoinLedger restored=DefenderCoinLedger.read(new ByteArrayInputStream(bytes.toByteArray()));
        DefenderCoinLedger.Entry row=restored.entries().get(0);
        check(row.id.equals(first.id)&&row.name().equals("Library")&&row.deployed.equals(START),"rename keeps ID and deployment");
        check(row.returnedAt().equals(plus(500))&&restored.today(plus(500),ZONE)==0,"rename keeps return and reset");
        check(restored.entries().get(1).id.equals(second.id)
            &&restored.entries().get(1).copySummary(plus(500),ZONE).startsWith("Gym: West park\n"),"copy uses saved label");
        restored.remove(first.id);
        try {
            restored.rename(first.id,"Ghost");
            throw new AssertionError("missing entry accepted");
        } catch(IllegalArgumentException expected) {}
    }
    private static void filterReturnedKeepsEstimates(){
        DefenderCoinLedger ledger=new DefenderCoinLedger();
        DefenderCoinLedger.Entry first=ledger.add("Library",START);
        DefenderCoinLedger.Entry second=ledger.add("Park",START);
        DefenderCoinLedger.Entry third=ledger.add("Hall",plus(500));
        Instant now=plus(500);
        ledger.markReturned(second.id,now,ZONE);
        check(ledger.visibleEntries(false).equals(java.util.List.of(first,third)),"hide returned only, keep order");
        check(ledger.today(now,ZONE)==50,"hidden return still counts");
        check(ledger.visibleEntries(true).equals(java.util.List.of(first,second,third)),"show restores original order");
        ledger.markReturned(first.id,now,ZONE);
        ledger.markReturned(third.id,now,ZONE);
        check(ledger.visibleEntries(false).isEmpty()&&ledger.visibleEntries(true).size()==3,"filtered empty is not no history");
    }
    public static void main(String[] args) throws Exception {
        filterReturnedKeepsEstimates();
        renameKeepsHistory();
        coins(0,0); coins(9,0); coins(10,1); coins(499,49); coins(500,50); coins(1200,50);

        DefenderCoinLedger ledger=new DefenderCoinLedger();
        DefenderCoinLedger.Entry first=ledger.add("Library",START);
        DefenderCoinLedger.Entry second=ledger.add("Park",START);
        DefenderCoinLedger.Entry third=ledger.add("Hall",START);
        check(ledger.summary(START,ZONE).contains("estimated ripe by the end of today"),"upcoming same-day notice");
        check(first.state(plus(499)) == DefenderCoinLedger.State.DEFENDING,"before threshold");
        check(first.state(plus(500)) == DefenderCoinLedger.State.RIPE,"at threshold");
        check(ledger.ripeCount(plus(500))==3,"multiple ripe warning");
        check(ledger.summary(plus(500),ZONE).contains("share the same daily cap"),"warning text");
        ledger.markReturned(first.id,plus(500),ZONE);
        check(first.state(plus(500)) == DefenderCoinLedger.State.RETURNED,"mark returned");
        check(ledger.today(plus(500),ZONE)==50,"cap reached");
        check(ledger.summary(plus(500),ZONE).contains("No additional coins"),"cap notice");
        ledger.markReturned(second.id,plus(501),ZONE);
        check(ledger.today(plus(501),ZONE)==50 && ledger.entries().size()==3,"cap does not block recording");

        Instant midnight=LocalDate.of(2026,12,8).atStartOfDay(ZONE).toInstant();
        check(ledger.today(midnight.minusSeconds(1),ZONE)==50,"previous day");
        check(ledger.today(midnight,ZONE)==0,"local midnight rollover");
        ledger.markReturned(third.id,midnight,ZONE);
        check(ledger.today(midnight,ZONE)==50,"return day earns estimate");
        ledger.resetToday(midnight,ZONE);
        check(ledger.today(midnight,ZONE)==0 && ledger.entries().size()==3,"reset leaves history");
        DefenderCoinLedger.Entry fourth=ledger.add("Market",START);
        ledger.markReturned(fourth.id,midnight,ZONE);
        check(ledger.today(midnight,ZONE)==50,"same time return after reset still counts");

        DefenderCoinLedger pruned=new DefenderCoinLedger();
        DefenderCoinLedger.Entry returned=pruned.add("Museum",START);
        pruned.add("Still defending",START);
        pruned.markReturned(returned.id,plus(500),ZONE);
        check(!pruned.prune(plus(500).plus(Duration.ofDays(7)).minusSeconds(1)),"six days kept");
        check(pruned.prune(plus(500).plus(Duration.ofDays(7))) && pruned.entries().size()==1,"seven days prune");
        String copy=pruned.entries().get(0).copySummary(plus(600),ZONE);
        check(copy.equals("Gym: Still defending\nStatus: Ripe estimate\nRipe estimate at: 2026-12-07 22:50 IST\nEstimated coins before daily cap: 50"),"copy format: "+copy);

        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        ledger.write(bytes);
        DefenderCoinLedger restored=DefenderCoinLedger.read(new ByteArrayInputStream(bytes.toByteArray()));
        check(restored.entries().size()==4 && restored.today(midnight,ZONE)==50,"restart round trip");
        check(restored.entries().get(2).name().equals("Hall"),"order preserved");
        try {
            DefenderCoinLedger.read(new ByteArrayInputStream("v=wrong".getBytes("UTF-8")));
            throw new AssertionError("invalid files must not load as empty");
        } catch(IOException expected) {}
        for(String field:new String[]{"e.0.deployed","e.0.returned"}){
            java.util.Properties badTime=new java.util.Properties();
            badTime.load(new ByteArrayInputStream(bytes.toByteArray()));
            if(field.endsWith("deployed")){
                // The defending row has no return to catch this by ordering alone.
                badTime.remove("e.0.returned");
                badTime.remove("e.0.day");
                badTime.remove("e.0.serial");
            }
            badTime.setProperty(field,Instant.MAX.toString());
            ByteArrayOutputStream broken=new ByteArrayOutputStream();
            badTime.store(broken,"synthetic corrupt timestamp");
            try{
                DefenderCoinLedger.read(new ByteArrayInputStream(broken.toByteArray()));
                throw new AssertionError("Out-of-range saved timestamp must be rejected before display: "+field);
            }catch(IOException expected){}
        }
        try{
            ledger.add("Test",Instant.MIN);
            throw new AssertionError("Out-of-range new deployment must not reach storage");
        }catch(IllegalArgumentException expected){}
        try{
            pruned.markReturned(pruned.entries().get(0).id,Instant.MAX,ZONE);
            throw new AssertionError("Out-of-range new return must not reach storage");
        }catch(IllegalArgumentException expected){}
        DefenderCoinLedger bounded=new DefenderCoinLedger();
        for(int i=0;i<DefenderCoinLedger.MAX_ROWS;i++)bounded.add("Gym "+i,START);
        try {
            bounded.add("Extra gym",START);
            throw new AssertionError("ledger must be bounded");
        } catch(IllegalStateException expected) {}
        check(bounded.entries().size()==DefenderCoinLedger.MAX_ROWS,"active entries are not silently evicted");
        System.out.println("PASS: estimate, cap, midnight, reset, ripe notice, retention, copy, round trip");
    }
}
