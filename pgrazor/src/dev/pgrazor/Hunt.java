package dev.pgrazor;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONObject;

final class Hunt {
    static final int RANGE=80;
    static boolean inRange(NearbyData.NativeRow row,double lat,double lon,long now){
        return row.encounterId!=null&&!"0".equals(row.encounterId)&&row.accuracy==NearbyData.Accuracy.EXACT
            &&!row.expired(now)&&NearbyData.validPosition(lat,lon)
            &&NearbyData.distanceMeters(lat,lon,row.lat,row.lon)<=RANGE;
    }
    static boolean candidate(int rules,NearbyItem item,Inventory bag){
        if(item.row==null||!matches(rules&~(SHINY|ZERO|PERFECT|UPGRADE),item,bag,false))return false;
        if((rules&UPGRADE)!=0&&(bag==null||bag.get(item.dexId())==null))return false;
        NearbyData.Details own=item.row.base.own;
        if(own==null)return true;
        if((rules&SHINY)!=0&&Boolean.FALSE.equals(own.shiny))return false;
        NearbyData.Ivs iv=own.ivs;
        return iv==null||confirmed(rules&~SHINY,item.dexId(),false,iv.attack,iv.defense,iv.stamina,bag);
    }
    static boolean confirmed(int rules,int dex,boolean shiny,int a,int d,int s,Inventory bag){
        if((rules&ACTIVE)==0||NearbyData.Ivs.of(a,d,s)==null||((rules&SHINY)!=0&&!shiny))return false;
        if(((rules&PERFECT)!=0&&a+d+s!=45)||((rules&ZERO)!=0&&a+d+s!=0))return false;
        return storageMatches(rules,dex,a+d+s,bag,false);
    }

    static final int ACTIVE=1, LOADED=2, SHINY=4, COSTUME=8, PERFECT=16, ZERO=32, DUST=64,
        MISSING=128, UPGRADE=256, ALERT=512, MISSING_SHINY=1024, SKIP_SHUNDO=2048, SKIP_PERFECT=4096;
    static final int STORAGE=MISSING|UPGRADE|MISSING_SHINY|SKIP_SHUNDO|SKIP_PERFECT;
    static final int ALL=ACTIVE|LOADED|SHINY|COSTUME|PERFECT|ZERO|DUST|MISSING|UPGRADE|ALERT|MISSING_SHINY|SKIP_SHUNDO|SKIP_PERFECT;
    static final int MAX_GOAL=9999;
    static final int MAX_DUST_GOAL=9999999, MAX_DUST_MINUTES=10080;
    private static final int MAX_SPECIES=10000, MAX_STOCK=50000, MAX_ALERTS=4096;
    private static final long QUIET_MS=10000;
    static final class Species {
        private final java.util.BitSet allowed;
        final int included,excluded;
        Species(String targets,boolean focus,String exclusions){
            java.util.BitSet selected=parse(targets),blocked=parse(exclusions);
            included=selected.cardinality();excluded=blocked.cardinality();
            if(!focus)selected.set(1,NearbyData.MAX_SPECIES+1);
            selected.andNot(blocked);allowed=selected;
        }
        boolean accepts(int dex){return dex>0&&allowed.get(dex);}
        int count(){return allowed.cardinality();}
        private static java.util.BitSet parse(String ids){
            java.util.BitSet bits=new java.util.BitSet();
            if(ids.isEmpty())return bits;
            if(ids.length()>10000)throw new IllegalArgumentException();
            for(String token:ids.split(",",-1)){
                if(!token.matches("[1-9][0-9]{0,3}"))throw new IllegalArgumentException();
                int id=Integer.parseInt(token);
                if(id>NearbyData.MAX_SPECIES||bits.get(id))throw new IllegalArgumentException();
                bits.set(id);
            }
            return bits;
        }
    }
    static final class Owned {
        int count,shiny,unknownShiny,perfect,xxs,xxl,background,costume,best=-1;
        int shundo,unknownPerfect,entered,unknownContest,freeXXL,freeXXS;
        String enteredCp="",xxlCp="",xxsCp="";
        private static String appendCp(String list,int cp){
            if(list.length()>64)return list.endsWith("…")?list:list+", …";
            return list+(list.isEmpty()?"":", ")+(cp>0?Integer.toString(cp):"?");
        }
        void showcase(JSONObject row,boolean large,boolean small){
            Object enteredFlag=row.opt("inContest");
            int cp=Inventory.integer(row,"cp");
            if(!(enteredFlag instanceof Boolean))unknownContest++;
            else if(Boolean.TRUE.equals(enteredFlag)){entered++;enteredCp=appendCp(enteredCp,cp);}
            else if(large){freeXXL++;xxlCp=appendCp(xxlCp,cp);}
            else if(small){freeXXS++;xxsCp=appendCp(xxsCp,cp);}
        }
        final HashMap<String,Integer> forms=new HashMap<>();
        int formDefault,formUnknown;
        boolean needsShiny(){return shiny==0&&unknownShiny==0;}
        /** Stored forms for one species: named forms sorted, then the default form, then unknown. Absence is never read as a form. */
        String formsText(){
            List<String> names=new ArrayList<>(forms.keySet());
            Collections.sort(names);
            StringBuilder text=new StringBuilder();
            for(String name:names)appendForm(text,name+" ×"+forms.get(name));
            if(formDefault>0)appendForm(text,"default ×"+formDefault);
            if(formUnknown>0)appendForm(text,"form unknown ×"+formUnknown);
            return text.toString();
        }
        private static void appendForm(StringBuilder text,String segment){
            if(text.length()>0)text.append(" · ");
            text.append(segment);
        }
    }

    static final class Objectives {
        static final int SPECIES=1,SPARKLE=2,SHUNDO=4,ALTERNATE=8,NEW_FORM=16;
        private final int[] requested=new int[NearbyData.MAX_SPECIES+1],credited=new int[requested.length];
        private volatile int[] remaining=new int[requested.length];
        final java.util.BitSet targets=new java.util.BitSet();
        int total,overlap,earned,open,unknown;
        void add(int dex,int kind){
            if(dex<=0||dex>=requested.length||kind==0)return;
            if((requested[dex]&kind)!=0){overlap++;return;}
            requested[dex]|=kind;targets.set(dex);total++;
        }
        boolean needsForms(){for(int kinds:requested)if((kinds&(ALTERNATE|NEW_FORM))!=0)return true;return false;}
        void refresh(Inventory bag){
            int[] next=new int[requested.length];
            open=unknown=0;
            for(int dex=targets.nextSetBit(1);dex>=0;dex=targets.nextSetBit(dex+1)){
                int need=requested[dex]&~credited[dex],blocked=0;
                Owned o=bag.get(dex);
                if(o!=null){
                    need&=~SPECIES;
                    if(o.shiny>0)need&=~SPARKLE;
                    else if(o.unknownShiny>0)blocked|=SPARKLE;
                    if(o.shundo>0)need&=~SHUNDO;
                    else if(o.unknownPerfect>0)blocked|=SHUNDO;
                    if(!o.forms.isEmpty())need&=~ALTERNATE;
                    if(o.formUnknown>0)blocked|=ALTERNATE|NEW_FORM;
                }
                if(bag.alternate.isEmpty())blocked|=ALTERNATE|NEW_FORM;
                unknown+=Integer.bitCount(need&blocked);
                next[dex]=need&~blocked;
                open+=Integer.bitCount(next[dex]);
            }
            remaining=next;
        }
        boolean wants(int dex){return dex>0&&dex<remaining.length&&remaining[dex]!=0;}
        boolean onlyPerfect(){
            for(int need:remaining)if((need&~SHUNDO)!=0)return false;
            return true;
        }
        int matches(Inventory bag,int dex,Integer form,boolean shiny,boolean perfect){
            if(!wants(dex)||bag==null)return 0;
            int hits=SPECIES;
            if(shiny)hits|=SPARKLE|(perfect?SHUNDO:0);
            String name=bag.alternate.get(form);
            Owned owned=bag.get(dex);
            if(name!=null&&(owned==null||!owned.forms.containsKey(name)))hits|=NEW_FORM|ALTERNATE;
            return hits&remaining[dex];
        }
        void caught(int dex,int hits){
            int fresh=hits&requested[dex]&~credited[dex];
            earned+=Integer.bitCount(fresh);credited[dex]|=fresh;
        }
    }

    static final class Inventory {
        private final HashMap<Integer,Owned> species=new HashMap<>();
        final HashMap<Integer,String> alternate=new HashMap<>();
        private static final java.util.regex.Pattern FORM_KEY=java.util.regex.Pattern.compile("[1-9][0-9]{0,8}");
        private static final java.util.regex.Pattern FORM_NAME=java.util.regex.Pattern.compile("[A-Z][A-Z0-9_]{0,127}");
        void readForms(JSONObject names){
            alternate.clear();
            if(names==null||names.length()>MAX_STOCK)return;
            java.util.Iterator<String> keys=names.keys();
            while(keys.hasNext()){
                String key=keys.next();
                Object name=names.opt(key);
                if(FORM_KEY.matcher(key).matches()&&name instanceof String&&FORM_NAME.matcher((String)name).matches())
                    alternate.put(Integer.parseInt(key),(String)name);
            }
        }
        private int parts,next;
        int total,shiny,perfect,entered,unknownContest,shundo;
        long captured;
        Owned get(int id){return species.get(id);}
        int size(){return species.size();}
        List<Integer> ids(){return new ArrayList<>(species.keySet());}

        static int integer(JSONObject row,String field){
            Object value=row.opt(field);
            if(!(value instanceof Integer||value instanceof Long))return -1;
            long number=((Number)value).longValue();
            return number>=0&&number<=Integer.MAX_VALUE?(int)number:-1;
        }

        boolean accept(int index,int count,boolean done,JSONArray rows){
            // A final done chunk may carry only tags; an empty part chunk is invalid.
            if(captured!=0||index!=next||count<1||count>MAX_STOCK||index>=count||
               next!=0&&count!=parts||done!=(index+1==count)||rows==null||
               rows.length()==0&&!done||rows.length()>MAX_STOCK-total)return false;
            parts=count;
            for(int i=0;i<rows.length();i++){
                JSONObject row=rows.optJSONObject(i);
                if(row==null)return false;
                int dex=integer(row,"dex");
                NearbyData.Ivs iv=NearbyData.Ivs.of(integer(row,"atk"),integer(row,"def"),integer(row,"hp"));
                if(dex<1||dex>MAX_SPECIES||iv==null)return false;
                Owned owned=species.get(dex);
                if(owned==null){owned=new Owned();species.put(dex,owned);}
                total++;owned.count++;
                int sum=iv.attack+iv.defense+iv.stamina;
                owned.best=Math.max(owned.best,sum);
                if(sum==45){perfect++;owned.perfect++;if(!(row.opt("shiny") instanceof Boolean))owned.unknownPerfect++;}
                if(!(row.opt("shiny") instanceof Boolean))owned.unknownShiny++;
                else if(row.optBoolean("shiny")){shiny++;owned.shiny++;}
                String size=row.optString("size","").toUpperCase(Locale.ROOT);
                boolean small=size.equals("XXS")||size.endsWith("_XXS");
                boolean large=size.equals("XXL")||size.endsWith("_XXL");
                if(small)owned.xxs++;
                if(large)owned.xxl++;
                if(sum==45&&Boolean.TRUE.equals(row.opt("shiny"))){owned.shundo++;shundo++;}
                owned.showcase(row,large,small);
                if(Boolean.TRUE.equals(row.opt("inContest")))entered++;
                else if(!(row.opt("inContest") instanceof Boolean))unknownContest++;
                if(named(row,"costume"))owned.costume++;
                if(named(row,"background"))owned.background++;
                // The storage read reports a form name, "" for the default form. A row without the
                // field is unknown, never silently counted as the default form.
                Object rawForm=row.opt("form");
                if(rawForm==JSONObject.NULL)owned.formDefault++;
                else if(!(rawForm instanceof String))owned.formUnknown++;
                else{
                    String form=((String)rawForm).toUpperCase(Locale.ROOT);
                    if(form.isEmpty()||form.equals("0")||form.equals("NONE")||form.equals("NORMAL")||form.equals("UNSET")||
                       form.endsWith("_NORMAL")||form.endsWith("_UNSET"))owned.formDefault++;
                    else owned.forms.merge(form,1,Integer::sum);
                }
            }
            next++;
            return true;
        }

        private static boolean named(JSONObject row,String key){
            if(row.isNull(key))return false;
            String value=row.optString(key,"").toUpperCase(Locale.ROOT);
            return !value.isEmpty()&&!value.equals("0")&&!value.equals("NONE")&&!value.endsWith("_UNSET")&&
                !value.equals("UNSET")&&!value.endsWith("_NONE")&&!value.equals("NORMAL");
        }
    }

    /**
     * One account's Smart Hunt preset and the start of its catch/Stardust goal window. Pure Java:
     * NearbyFeeds stores the rules and start in that profile's preferences, while reopening Nearby
     * or returning to the profile restores the same window. A missing, future or malformed saved
     * start falls back to now so measurements never claim to cover more time than they do.
     */
    static final class Window {
        interface Storage {
            int rules();
            long started();
            void save(int rules,long started);
        }
        final int rules;
        final long startedAt;
        private Window(int rules,long startedAt){this.rules=rules;this.startedAt=startedAt;}

        /** Restores the saved preset; a saved start in the past is kept, otherwise the window starts now. */
        static Window restore(Storage storage,long now){
            int raw=storage.rules(),rules=raw&ALL;
            long saved=storage.started();
            long started=rules==0?0:saved>0&&saved<=now?saved:now;
            if(raw!=rules||saved!=started)storage.save(rules,started);
            return new Window(rules,started);
        }

        /**
         * Applies the user's hunt action. A new window starts only when hunting was inactive;
         * applying rule changes to an active hunt keeps its window. Zero rules ends the hunt and clears both.
         */
        static Window apply(Storage storage,int rules,boolean active,long currentStart,long now){
            rules&=ALL;
            long started=rules==0?0:active&&currentStart>0&&currentStart<=now?currentStart:now;
            storage.save(rules,started);
            return new Window(rules,started);
        }

        /**
         * Starts a fresh catch and Stardust measurement window from now while keeping the saved rules.
         * With no saved rules the hunt stays off and no window is created.
         */
        static Window restart(Storage storage,long now){
            int rules=storage.rules()&ALL;
            long started=rules==0?0:now;
            storage.save(rules,started);
            return new Window(rules,started);
        }
    }

    /** Compact elapsed duration, rounded down so a just-started window never claims more time than it has. */
    static String elapsedLabel(long elapsedMs){
        if(elapsedMs<60000)return "under 1m";
        long minutes=elapsedMs/60000;
        if(minutes<60)return minutes+"m";
        long hours=minutes/60;
        if(hours<24)return hours+"h"+(minutes%60==0?"":" "+(minutes%60)+"m");
        long days=hours/24;
        return days+"d"+(hours%24==0?"":" "+(hours%24)+"h");
    }

    /**
     * Local start line for the saved catch and Stardust goal window, with elapsed time since it
     * began. Empty when no window is current or the saved start is not in the past, matching
     * restore's fallback rule.
     */
    static String windowStartLine(long startedAt,long now,boolean use24Hour,TimeZone zone,Locale locale){
        if(startedAt<=0||startedAt>now)return "";
        SimpleDateFormat format=new SimpleDateFormat(use24Hour?"EEE, MMM d · HH:mm":"EEE, MMM d · h:mm a",locale);
        format.setTimeZone(zone);
        return "Goal window started "+format.format(new Date(startedAt))+" (local time) · "
            +elapsedLabel(now-startedAt)+" elapsed.";
    }
    static String windowStartLine(long startedAt,long now,boolean use24Hour){
        return windowStartLine(startedAt,now,use24Hour,TimeZone.getDefault(),Locale.getDefault());
    }

    static int sanitizeGoal(int goal){return Math.max(0,Math.min(MAX_GOAL,goal));}

    /**
     * One honest goal line. Catches and encounters (seen) stay separate: the game's own caught and
     * seen counters, measured over the window since the hunt began. When the measurement history is
     * shorter than the window, the count only covers the measured part, so it is labelled a lower bound.
     */
    static String goalLine(double caught,double seen,int goal,long coveredMs,long windowMs){
        String counts=(long)Math.rint(caught)+" caught, "+(long)Math.rint(seen)+" encountered";
        String partial=coveredMs<windowMs?"at least ":"";
        if(goal<=0)return partial+counts+" since this hunt began.";
        String goalText;
        if(caught>=goal)goalText="Goal reached: "+goal+" caught. ";
        else goalText="Goal: "+goal+" caught. ";
        return goalText+partial+counts+" since this hunt began.";
    }

    static int sanitizeDustGoal(int goal){return Math.max(0,Math.min(MAX_DUST_GOAL,goal));}

    /**
     * One honest Stardust line. Earned and spent stay separate (net is their difference) and come
     * from the game's measured counters; per-species bonus estimates are never added in. When the
     * measurement history is shorter than the hunt, the line is labelled as the measured part only.
     */
    static String dustLine(double earned,double spent,int goal,long coveredMs,long windowMs){
        long gained=Math.round(earned),used=Math.round(spent);
        String counts=gained+" earned, "+used+" spent, "+(gained-used)+" net";
        String partial=coveredMs<windowMs?"Measured part only: ":"";
        if(goal<=0)return partial+counts+" since this hunt began.";
        String goalText=earned>=goal?"Dust goal reached: "+goal+" earned. ":"Dust goal: "+goal+" earned. ";
        return goalText+partial+counts+" since this hunt began.";
    }

    static int sanitizeDustMinutes(int minutes){return Math.max(0,Math.min(MAX_DUST_MINUTES,minutes));}

    /**
     * Optional time limit for the Stardust goal, counted from the saved goal-window start. Empty
     * unless both a goal and a positive limit are set. Reaching the goal is judged only from the
     * game's measured earned Stardust; after the limit, a window with shorter measurement history
     * stays labelled as the measured part only instead of claiming the goal was missed.
     */
    static String dustDeadlineLine(double earned,int goal,int minutes,long elapsedMs,long coveredMs,long windowMs){
        if(goal<=0||minutes<=0)return "";
        long limitMs=minutes*60000L, gained=Math.round(earned);
        if(earned>=goal)return "Timed Stardust goal reached: "+goal+" earned.";
        if(elapsedMs>=limitMs)return (coveredMs<windowMs?"Measured part only: ":"")+
            "Stardust time limit passed: "+gained+" of "+goal+" earned in "+minutes+"m.";
        return "Time left: "+elapsedLabel(limitMs-elapsedMs)+" · Stardust goal "+goal+" in "+minutes+"m.";
    }

    /** Short local age label for a completed storage snapshot. */
    static String snapshotAge(long captured,long now){
        if(captured<=0)return "unknown time";
        long seconds=Math.max(0,(now-captured)/1000);
        if(seconds<60)return "just now";
        long minutes=seconds/60;
        if(minutes<60)return minutes+(minutes==1?" minute ago":" minutes ago");
        long hours=minutes/60;
        if(hours<24)return hours+(hours==1?" hour ago":" hours ago");
        long days=hours/24;
        return days+(days==1?" day ago":" days ago");
    }

    /** Status line for the collection snapshot, marking it previous while a refresh is incomplete. */
    static String snapshotLine(Inventory bag,boolean stale,long now){
        String age=snapshotAge(bag.captured,now);
        return (stale?"Previous snapshot · ":"")+bag.total+" stored · "+bag.size()+" species · "+age;
    }

    /** Header for the collection list, marking a previous snapshot while a refresh is incomplete. */
    static String collectionSnapshotLine(Inventory bag,boolean stale,long now){
        String age=snapshotAge(bag.captured,now);
        return (stale?"Previous snapshot captured ":"Snapshot captured ")+age+
            (stale?" — latest refresh incomplete.":".")+
            "\n"+bag.total+" stored · "+bag.shiny+" shiny · "+bag.perfect+" perfect";
    }

    /** True when the active rules include a collection comparison, which needs a current storage snapshot. */
    static boolean usesStorage(int rules){return (rules&STORAGE)!=0;}

    static boolean matches(int rules,NearbyItem item,Inventory bag){
        return matches(rules,item,bag,false);
    }

    /**
     * @param stale true while the kept snapshot is marked previous (refresh incomplete, failed or profile
     * switched). Storage rules wait for a current read instead of matching the previous collection.
     */
    static boolean matches(int rules,NearbyItem item,Inventory bag,boolean stale){
        if((rules&ACTIVE)==0)return true;
        if(!item.isPokemon()||item.dexId()<=0)return false;
        if((rules&LOADED)!=0&&item.row==null)return false;
        if((rules&SHINY)!=0&&(item.row==null||!Boolean.TRUE.equals(item.row.shiny)))return false;
        if((rules&COSTUME)!=0){
            Integer costume=item.row!=null?item.row.base.costume:item.feed.costume;
            if(costume==null||costume<=0)return false;
        }
        if((rules&DUST)!=0&&CatchDust.bonus(item.dexId())<=0)return false;
        int sum=-1;
        if((rules&(PERFECT|ZERO|UPGRADE))!=0){
            NearbyData.Ivs iv=item.ivs();
            if(iv==null)return false;
            sum=iv.attack+iv.defense+iv.stamina;
            if((rules&PERFECT)!=0&&sum!=45||(rules&ZERO)!=0&&sum!=0)return false;
        }
        return storageMatches(rules,item.dexId(),sum,bag,stale);
    }
    private static boolean storageMatches(int rules,int dex,int sum,Inventory bag,boolean stale){
        if((rules&STORAGE)==0)return true;
        if(stale||bag==null||bag.captured==0)return false;
        Owned owned=bag.get(dex);
        if((rules&MISSING)!=0&&owned!=null)return false;
        if((rules&SKIP_PERFECT)!=0&&owned!=null&&owned.perfect>0)return false;
        if((rules&SKIP_SHUNDO)!=0&&owned!=null&&(owned.shundo>0||owned.unknownPerfect>0))return false;
        if((rules&MISSING_SHINY)!=0&&owned!=null&&!owned.needsShiny())return false;
        return (rules&UPGRADE)==0||owned!=null&&sum>owned.best;
    }

    static final class Alerts {
        /** How long two sources may pair by place: a later spawn on the same spot alerts again. */
        private static final long PLACE_MS=10*60*1000L;
        /** One alert already raised: its identity and place, until the spawn ends. */
        private static final class Sighting {
            private final int dex;
            private final double lat,lon;
            private final long since;
            private String id;
            private boolean game;
            private long until;
            Sighting(int dex,double lat,double lon,String id,boolean game,long since,long until){
                this.dex=dex; this.lat=lat; this.lon=lon; this.id=id; this.game=game;
                this.since=since; this.until=until;
            }
            /** One spawn already alerted: equal id, or the same species and place inside the pairing window. */
            boolean same(String id,boolean game,NearbyItem item,long now){
                if(this.id!=null&&id!=null){
                    if(this.id.equals(id))return true;
                    // The game numbers every spawn on its own, so two ids it gave are two sightings.
                    if(this.game&&game)return false;
                }
                if(dex!=item.dexId()||now-since>PLACE_MS)return false;
                return NearbyData.distanceMeters(lat,lon,item.lat,item.lon)<=NearbyMerger.MATCH_METERS;
            }
            /** Feeds and the game use different id spaces; keep a game id once the spawn is loaded. */
            void merge(String id,boolean game,long end){
                if(id!=null&&(this.id==null||game&&!this.game)){this.id=id;this.game=game;}
                until=Math.max(until,end);
            }
        }
        private final ArrayList<Sighting> seen=new ArrayList<>();
        private long next;
        void clear(){seen.clear();next=0;}
        int count(){return seen.size();}
        List<NearbyItem> fresh(List<NearbyItem> items,long now,boolean ready){
            List<NearbyItem> fresh=new ArrayList<>();
            if(now<next)return fresh;
            for(int i=seen.size()-1;i>=0;i--)if(seen.get(i).until<=now)seen.remove(i);
            for(NearbyItem item:items){
                if(!item.isPokemon()||item.row!=null&&!ready)continue;
                long end=item.endsAt(now);
                if(end>0&&end<=now)continue;
                String id=item.row!=null?item.row.base.encounterId:item.feed.encounterId;
                if(id!=null&&id.isEmpty())id=null;
                boolean game=item.row!=null;
                long until=end>0?end:Long.MAX_VALUE;
                Sighting known=null;
                for(Sighting sighting:seen)if(sighting.same(id,game,item,now)){known=sighting;break;}
                if(known!=null){known.merge(id,game,until);continue;}
                if(seen.size()>=MAX_ALERTS)seen.remove(0);
                seen.add(new Sighting(item.dexId(),item.lat,item.lon,id,game,now,until));
                fresh.add(item);
            }
            if(!fresh.isEmpty())next=now+QUIET_MS;
            return fresh;
        }
    }
}
