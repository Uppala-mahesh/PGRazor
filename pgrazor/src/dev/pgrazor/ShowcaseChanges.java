package dev.pgrazor;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;

/** Compare complete storage reads by Pokémon ID. No player or contest IDs are displayed or persisted. */
final class ShowcaseChanges {
    private String owner = "", summary = "";
    private long captured;
    private final Set<String> entered = new HashSet<>();

    String observe(CollectionData data) {
        if (!owner.equals(data.profile)) {
            owner = data.profile;
            entered.clear();
            captured = 0;
            summary = "";
        }
        if (owner.isEmpty() || data.stale || data.capturedAt < captured || data.capturedAt <= 0) return "";
        if (captured == data.capturedAt) return summary;

        Map<String, String> current = new LinkedHashMap<>();
        for (PokemonDump.Entry e : data.entries) {
            if (!(e.details[CollectionData.D_CONTEST] instanceof Boolean)) return "";
            if (!CollectionData.bool(e, CollectionData.D_CONTEST)) continue;
            String id = CollectionData.text(e, CollectionData.D_ID);
            if (!validId(id) || current.containsKey(id)) return "";
            current.put(id, data.name(e.dex) + " · CP " + e.cp);
        }
        Map<String, String> removed = new LinkedHashMap<>();
        for (PokemonDump.Entry e : data.entries) {
            if (CollectionData.bool(e, CollectionData.D_CONTEST)) continue;
            String id = CollectionData.text(e, CollectionData.D_ID);
            if (current.containsKey(id) || removed.containsKey(id)) return "";
            if (entered.contains(id)) removed.put(id, data.name(e.dex) + " · CP " + e.cp);
        }
        StringBuilder changes = new StringBuilder();
        if (captured > 0) {
            for (String id : current.keySet())
                if (!entered.contains(id)) changes.append("\nNewly entered · ").append(current.get(id));
            for (String name : removed.values())
                changes.append("\nNo longer entered · ").append(name);
        }
        entered.clear();
        entered.addAll(current.keySet());
        captured = data.capturedAt;
        summary = changes.length() == 0 ? "" : "Since the previous Showcase scan" + changes;
        return summary;
    }

    private static boolean validId(String id) {
        if (id.isEmpty() || id.length() > 20 || id.charAt(0) == '0') return false;
        for (int i = 0; i < id.length(); i++)
            if (id.charAt(i) < '0' || id.charAt(i) > '9') return false;
        return id.length() < 20 || id.compareTo("18446744073709551615") <= 0;
    }
}
