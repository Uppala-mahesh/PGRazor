package dev.pgrazor;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Bounded run summary of why reported Kecleon stops were skipped or caught. Pure Java so it can
 * be tested offline. Nothing here starts travel, spends items or is exported.
 */
final class KecleonReasons {
    static final int MAX_ENTRIES = 64;
    static final int MAX_RECENT = 10;
    static final int MAX_KEY = 512;
    static final int MAX_NAME = 120;

    enum Reason {
        EXPIRED("Expired", "expired"),
        COOLDOWN("Cooldown", "cooldown"),
        NO_SPAWN("No spawn", "no spawn"),
        WRONG_SPECIES("Wrong species", "wrong species"),
        SKIPPED("Skipped by player", "skipped by player"),
        CAUGHT("Confirmed catch", "confirmed catch"),
        FAILED("Attempt failed", "attempt failed");
        final String title;
        final String label;
        Reason(String title, String label) { this.title = title; this.label = label; }
    }

    static final class Entry {
        final String key;
        final String name;
        final Reason reason;
        Entry(String key, String name, Reason reason) {
            this.key = key; this.name = name; this.reason = reason;
        }
    }

    private final Map<Reason, Integer> counts = new EnumMap<>(Reason.class);
    private final LinkedHashMap<String, Entry> entries = new LinkedHashMap<>();

    synchronized boolean record(String key, String name, Reason reason) {
        if (key == null || key.isEmpty() || key.length() > MAX_KEY || reason == null) return false;
        if (key.indexOf('\n') >= 0 || key.indexOf('\r') >= 0) return false;
        String id = reason.ordinal() + ":" + key;
        if (entries.containsKey(id)) return false;
        counts.put(reason, count(reason) + 1);
        entries.put(id, new Entry(key, clean(name), reason));
        while (entries.size() > MAX_ENTRIES) {
            Iterator<String> it = entries.keySet().iterator();
            if (!it.hasNext()) break;
            it.next();
            it.remove();
        }
        return true;
    }

    synchronized int count(Reason reason) {
        if (reason == null) return 0;
        Integer value = counts.get(reason);
        return value == null ? 0 : value;
    }

    synchronized int total() {
        int total = 0;
        for (Reason reason : Reason.values()) total += count(reason);
        return total;
    }

    synchronized String detail() {
        StringBuilder out = new StringBuilder();
        for (Reason reason : Reason.values()) {
            if (out.length() > 0) out.append('\n');
            out.append(reason.title).append(": ").append(count(reason));
        }
        if (!entries.isEmpty()) {
            List<Entry> recent = new ArrayList<>(entries.values());
            out.append("\nRecent:");
            for (int i = recent.size() - 1, shown = 0; i >= 0 && shown < MAX_RECENT; i--, shown++) {
                Entry entry = recent.get(i);
                out.append("\n- ").append(entry.name).append(" - ").append(entry.reason.label);
            }
        }
        return out.toString();
    }

    synchronized void clear() {
        counts.clear();
        entries.clear();
    }

    private static String clean(String name) {
        if (name == null) return "Kecleon";
        StringBuilder out = new StringBuilder();
        String trimmed = name.trim();
        for (int i = 0; i < trimmed.length() && out.length() < MAX_NAME; i++) {
            char c = trimmed.charAt(i);
            out.append(c == '\n' || c == '\r' || c == '\t' ? ' ' : c);
        }
        String clean = out.toString().trim();
        return clean.isEmpty() ? "Kecleon" : clean;
    }
}
