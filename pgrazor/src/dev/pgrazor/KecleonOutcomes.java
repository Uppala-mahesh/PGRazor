package dev.pgrazor;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Short-lived Kecleon stop outcomes remembered per profile: the stop identity and report expiry
 * (the sighting), the last outcome and how many times that sighting was attempted. Pure Java so it
 * can be tested offline. An entry ends when its reported expiry passes, so a new report for the same
 * stop is a new sighting and qualifies again. Nothing here starts travel or spends items.
 */
final class KecleonOutcomes {
    static final int MAX_ENTRIES = 128;
    static final int MAX_IDENTITY = 256;

    enum Outcome {
        CAUGHT("caught"), NO_SPAWN("no spawn"), WRONG_SPECIES("wrong species"), SKIPPED("skipped by you"), FAILED("attempt failed");
        final String label;
        Outcome(String label) { this.label = label; }
    }

    static final class Entry {
        final String stop;
        final long expiry;
        final Outcome outcome;
        final int attempts;
        Entry(String stop, long expiry, Outcome outcome, int attempts) {
            this.stop = stop; this.expiry = expiry; this.outcome = outcome; this.attempts = attempts;
        }
    }

    private final Map<String, Entry> entries = new LinkedHashMap<>();

    static boolean validStop(String stop) {
        return stop != null && !stop.isEmpty() && stop.length() <= MAX_IDENTITY
            && stop.indexOf('\n') < 0 && stop.indexOf('\r') < 0;
    }

    private static String key(String stop, long expiry) { return stop + "@" + expiry; }

    synchronized boolean record(String stop, long expiry, Outcome outcome, long now) {
        if (!validStop(stop) || outcome == null || expiry <= 0 || expiry <= now) return false;
        prune(now);
        String key = key(stop, expiry);
        Entry previous = entries.remove(key);
        int attempts = previous == null ? 1 : Math.min(previous.attempts + 1, 999);
        entries.put(key, new Entry(stop, expiry, outcome, attempts));
        while (entries.size() > MAX_ENTRIES) {
            Iterator<String> it = entries.keySet().iterator();
            if (!it.hasNext()) break;
            it.next();
            it.remove();
        }
        return true;
    }

    synchronized Entry find(String stop, long expiry, long now) {
        if (!validStop(stop) || expiry <= 0) return null;
        prune(now);
        return entries.get(key(stop, expiry));
    }

    synchronized boolean remembered(String stop, long expiry, long now) {
        return find(stop, expiry, now) != null;
    }

    synchronized int activeCount(long now) {
        prune(now);
        return entries.size();
    }

    synchronized void prune(long now) {
        for (Iterator<Entry> it = entries.values().iterator(); it.hasNext();) {
            if (it.next().expiry <= now) it.remove();
        }
    }

    synchronized void clear() { entries.clear(); }

    synchronized String save(long now) {
        prune(now);
        StringBuilder out = new StringBuilder();
        for (Entry e : entries.values()) {
            if (out.length() > 0) out.append(';');
            out.append(escape(e.stop)).append('|').append(e.expiry).append('|')
               .append(e.outcome.name()).append('|').append(e.attempts);
        }
        return out.toString();
    }

    synchronized void load(String text, long now) {
        entries.clear();
        if (text == null || text.isEmpty()) return;
        for (String line : text.split(";", -1)) {
            String[] p = line.split("\\|", -1);
            if (p.length != 4) continue;
            String stop = unescape(p[0]);
            if (!validStop(stop)) continue;
            try {
                long expiry = Long.parseLong(p[1]);
                int attempts = Integer.parseInt(p[3]);
                Outcome outcome = Outcome.valueOf(p[2]);
                if (expiry <= now || attempts < 1) continue;
                entries.put(key(stop, expiry), new Entry(stop, expiry, outcome, Math.min(attempts, 999)));
            } catch (IllegalArgumentException malformed) { /* skip the line */ }
        }
        prune(now);
        while (entries.size() > MAX_ENTRIES) {
            Iterator<String> it = entries.keySet().iterator();
            if (!it.hasNext()) break;
            it.next();
            it.remove();
        }
    }

    private static String escape(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '%' || c == '|' || c == ';') out.append('%').append(hex(c));
            else out.append(c);
        }
        return out.toString();
    }

    private static String unescape(String s) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '%') { out.append(c); continue; }
            if (i + 2 >= s.length()) return null;
            int hi = Character.digit(s.charAt(++i), 16), lo = Character.digit(s.charAt(++i), 16);
            if (hi < 0 || lo < 0) return null;
            out.append((char) (hi * 16 + lo));
        }
        return out.toString();
    }

    private static String hex(char c) {
        String digits = "0123456789ABCDEF";
        return "" + digits.charAt((c >> 4) & 15) + digits.charAt(c & 15);
    }
}
