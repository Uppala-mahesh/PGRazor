package dev.pgrazor;

import java.io.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Manual notes and estimates only. No game state, event, reward, or action integration. */
final class DefenderCoinLedger {
    static final int CAP=50;
    static final int MAX_ROWS=128;
    private static final int MAX_BYTES=131072;
    private static final Duration RIPE=Duration.ofMinutes(500);
    private static final Duration RETENTION=Duration.ofDays(7);
    private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm z",Locale.US);
    enum State { DEFENDING, RIPE, RETURNED }

    static final class Entry {
        final UUID id;
        private String name;
        final Instant deployed;
        private Instant returned;
        private LocalDate returnDay;
        private long returnSerial;
        private Integer payout;

        Entry(UUID id,String name,Instant deployed){
            this.id=id;
            this.name=checkedName(name);
            this.deployed=checkedInstant(deployed);
        }
        String name(){return name;}
        Instant ripeAt(){return deployed.plus(RIPE);}
        Instant returnedAt(){return returned;}
        Integer payout(){return payout;}
        State state(Instant now){
            return returned!=null?State.RETURNED:now.isBefore(ripeAt())?State.DEFENDING:State.RIPE;
        }
        int estimateAt(Instant now){return estimate(deployed,returned==null?now:returned);}
        String copySummary(Instant now,ZoneId zone){
            String status=state(now)==State.RIPE?"Ripe estimate":state(now)==State.RETURNED?"Returned (recorded)":"Defending (recorded)";
            return "Gym: "+name+"\nStatus: "+status+"\nRipe estimate at: "+time(ripeAt(),zone)
                +"\nEstimated coins before daily cap: "+estimateAt(now);
        }
    }

    private final List<Entry> entries=new ArrayList<>();
    private long serial;
    private LocalDate resetDay;
    private long resetSerial;

    static String time(Instant instant,ZoneId zone){return TIME.format(instant.atZone(zone));}
    static int estimate(Instant start,Instant end){
        if(end.isBefore(start))return 0;
        return (int)Math.min(CAP,Duration.between(start,end).toMinutes()/10);
    }
    private static Instant checkedInstant(Instant timestamp){
        // Android's device clock is expressed in epoch milliseconds. Instant can
        // parse much larger values, which can overflow display or ripeAt().
        Objects.requireNonNull(timestamp);
        try{timestamp.toEpochMilli();}
        catch(ArithmeticException error){throw new IllegalArgumentException("Ledger timestamp is outside device clock range.",error);}
        return timestamp;
    }
    static String checkedName(String raw){
        String name=Objects.requireNonNull(raw).trim();
        if(name.isEmpty())throw new IllegalArgumentException("Enter a gym label.");
        if(name.length()>80)throw new IllegalArgumentException("Use 80 characters or fewer.");
        if(name.codePoints().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Keep the gym label on one line.");
        return name;
    }
    List<Entry> entries(){return Collections.unmodifiableList(new ArrayList<>(entries));}
    List<Entry> visibleEntries(boolean showReturned){
        if(showReturned)return entries();
        List<Entry> visible=new ArrayList<>();
        for(Entry entry:entries)if(entry.returnedAt()==null)visible.add(entry);
        return Collections.unmodifiableList(visible);
    }
    Entry add(String name,Instant deployed){
        if(entries.size()>=MAX_ROWS)throw new IllegalStateException("Ledger is full. Remove an entry first.");
        Entry entry=new Entry(UUID.randomUUID(),name,deployed);
        entries.add(entry);
        return entry;
    }
    void rename(UUID id,String label){
        for(Entry entry:entries)if(entry.id.equals(id)){
            entry.name=checkedName(label);
            return;
        }
        throw new IllegalArgumentException("This entry is no longer in the ledger.");
    }
    void remove(UUID id){entries.removeIf(e->e.id.equals(id));}
    static Integer parsePayout(String input){
        String value=input.trim();
        if(value.isEmpty())return null;
        try{return checkedPayout(Integer.valueOf(value));}
        catch(NumberFormatException error){throw new IllegalArgumentException("Enter a whole number from 0 to "+CAP+".");}
    }
    private static Integer checkedPayout(Integer amount){
        if(amount!=null&&(amount<0||amount>CAP))
            throw new IllegalArgumentException("Enter a whole number from 0 to "+CAP+".");
        return amount;
    }
    void markReturned(UUID id,Instant when,ZoneId zone){markReturned(id,when,zone,null);}
    void markReturned(UUID id,Instant when,ZoneId zone,Integer payout){
        checkedPayout(payout);
        for(Entry entry:entries)if(entry.id.equals(id)){
            if(entry.returned!=null)return;
            checkedInstant(when);
            if(when.isBefore(entry.deployed))throw new IllegalArgumentException("Return time can’t be before deployment.");
            entry.returned=when;
            entry.returnDay=when.atZone(zone).toLocalDate();
            entry.returnSerial=++serial;
            entry.payout=payout;
            return;
        }
    }
    void recordPayout(UUID id,Integer payout){
        for(Entry entry:entries)if(entry.id.equals(id)&&entry.returned!=null){
            entry.payout=checkedPayout(payout);
            return;
        }
        throw new IllegalArgumentException("Record the return before entering coins received.");
    }
    int reportedToday(Instant now,ZoneId zone){
        LocalDate date=day(now,zone);
        int total=0;
        for(Entry entry:entries)if(date.equals(entry.returnDay)&&entry.payout!=null)total+=entry.payout;
        return total;
    }
    int payoutsToday(Instant now,ZoneId zone){
        LocalDate date=day(now,zone);
        int count=0;
        for(Entry entry:entries)if(date.equals(entry.returnDay)&&entry.payout!=null)count++;
        return count;
    }
    private static LocalDate day(Instant now,ZoneId zone){return now.atZone(zone).toLocalDate();}
    int today(Instant now,ZoneId zone){
        LocalDate date=day(now,zone);
        int total=0;
        for(Entry entry:entries)if(date.equals(entry.returnDay)
                &&(!date.equals(resetDay)||entry.returnSerial>resetSerial)){
            total=Math.min(CAP,total+entry.estimateAt(entry.returned));
        }
        return total;
    }
    void resetToday(Instant now,ZoneId zone){resetDay=day(now,zone);resetSerial=serial;}
    int ripeCount(Instant now){
        int count=0;
        for(Entry entry:entries)if(entry.state(now)==State.RIPE)count++;
        return count;
    }
    String summary(Instant now,ZoneId zone){
        int total=today(now,zone);
        String first="Estimated from returns recorded today: "+total+" / "+CAP+".";
        if(total>=CAP)return first+" No additional coins are estimated for returns today.";
        int ripeOrDue=0;
        LocalDate today=day(now,zone);
        for(Entry entry:entries)if(entry.returned==null&&!day(entry.ripeAt(),zone).isAfter(today))ripeOrDue++;
        if(ripeCount(now)>1)return first+" Multiple entries are ripe by estimate; returns share the same daily cap.";
        if(ripeOrDue>1)return first+" Multiple entries are estimated ripe by the end of today; returns share the same daily cap.";
        return first;
    }
    boolean prune(Instant now){
        Instant cutoff=now.minus(RETENTION);
        return entries.removeIf(e->e.returned!=null&&!e.returned.isAfter(cutoff));
    }

    void write(OutputStream out)throws IOException{
        Properties p=new Properties();
        p.setProperty("v","1");
        p.setProperty("count",Integer.toString(entries.size()));
        p.setProperty("serial",Long.toString(serial));
        if(resetDay!=null){
            p.setProperty("resetDay",resetDay.toString());
            p.setProperty("resetSerial",Long.toString(resetSerial));
        }
        for(int i=0;i<entries.size();i++){
            Entry e=entries.get(i);
            String k="e."+i+".";
            p.setProperty(k+"id",e.id.toString());
            p.setProperty(k+"name",e.name);
            p.setProperty(k+"deployed",e.deployed.toString());
            if(e.returned!=null){
                p.setProperty(k+"returned",e.returned.toString());
                p.setProperty(k+"day",e.returnDay.toString());
                p.setProperty(k+"serial",Long.toString(e.returnSerial));
                if(e.payout!=null)p.setProperty(k+"payout",Integer.toString(e.payout));
            }
        }
        p.store(out,"Manual defender estimates");
    }
    static DefenderCoinLedger read(InputStream in)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        byte[] buffer=new byte[4096];
        for(int n;(n=in.read(buffer))!=-1;){
            if(bytes.size()+n>MAX_BYTES)throw new IOException("Ledger exceeds storage limit.");
            bytes.write(buffer,0,n);
        }
        try{
            Properties p=new Properties();
            p.load(new ByteArrayInputStream(bytes.toByteArray()));
            if(!"1".equals(p.getProperty("v")))throw new IllegalArgumentException();
            DefenderCoinLedger ledger=new DefenderCoinLedger();
            int count=Integer.parseInt(p.getProperty("count"));
            ledger.serial=Long.parseLong(p.getProperty("serial"));
            if(count<0||count>MAX_ROWS||ledger.serial<0||ledger.serial==Long.MAX_VALUE)throw new IllegalArgumentException();
            if(p.containsKey("resetDay")){
                ledger.resetDay=LocalDate.parse(p.getProperty("resetDay"));
                ledger.resetSerial=Long.parseLong(p.getProperty("resetSerial"));
                if(ledger.resetSerial<0||ledger.resetSerial>ledger.serial)throw new IllegalArgumentException();
            }
            Set<UUID> ids=new HashSet<>();
            Set<Long> returns=new HashSet<>();
            for(int i=0;i<count;i++){
                String k="e."+i+".";
                UUID id=UUID.fromString(p.getProperty(k+"id"));
                if(!ids.add(id))throw new IllegalArgumentException();
                Entry e=new Entry(id,p.getProperty(k+"name"),Instant.parse(p.getProperty(k+"deployed")));
                if(p.containsKey(k+"returned")){
                    e.returned=checkedInstant(Instant.parse(p.getProperty(k+"returned")));
                    e.returnDay=LocalDate.parse(p.getProperty(k+"day"));
                    e.returnSerial=Long.parseLong(p.getProperty(k+"serial"));
                    if(e.returned.isBefore(e.deployed)||e.returnSerial<1||e.returnSerial>ledger.serial||!returns.add(e.returnSerial))
                        throw new IllegalArgumentException();
                }
                if(p.containsKey(k+"payout")){
                    if(e.returned==null)throw new IllegalArgumentException();
                    e.payout=checkedPayout(Integer.valueOf(p.getProperty(k+"payout")));
                }
                ledger.entries.add(e);
            }
            return ledger;
        }catch(RuntimeException invalid){
            throw new IOException("Ledger data could not be read.",invalid);
        }
    }
}
