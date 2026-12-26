package dev.pgrazor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Unknown-timer rows keep revealed coordinates across searches but do not stay queued forever. */
public final class PogoFeedMergeTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static PogoFeedData.Entry entry(String id, double lat, double lon, long expiresAt) {
        return new PogoFeedData.Entry(id, PogoFeedData.Kind.POKEMON, "Pokémon", "100% IV", lat, lon,
            6, 100, 20, 100, expiresAt, true, 0, 0, false, false, null, "code-" + id);
    }

    public static void main(String[] args) throws Exception {
        long now = 1000;
        List<PogoFeedData.Entry> store = new ArrayList<>();
        Set<String> searchIds = new HashSet<>(), newIds = new HashSet<>();
        PogoFeedData.Entry revealed = entry("pokemon:1", 12.5, 34.5, 0);
        store.add(revealed);
        store.add(entry("expired", 1, 1, now - 1));
        store.add(entry("known", 2, 2, now + 60_000));

        // Same encounter returns as hidden with no despawn time: its revealed coordinates survive.
        PogoFeedData.Entry hidden = entry("pokemon:1", Double.NaN, Double.NaN, 0);
        int added = PogoFeedMerge.merge(store, Arrays.asList(hidden), true, true, searchIds, now, newIds);
        check(added == 0, "Existing encounter is not counted as new");
        PogoFeedData.Entry kept = store.stream().filter(e -> e.id.equals("pokemon:1")).findFirst().orElse(null);
        check(kept != null && kept.hasCoords() && kept.lat == 12.5 && kept.lon == 34.5,
            "Revealed coordinates survive an unknown-timer refresh");
        check(store.stream().noneMatch(e -> e.id.equals("expired")), "Expired rows are dropped");
        check(store.stream().anyMatch(e -> e.id.equals("known")), "Known-timer row stays until its despawn");
        check(searchIds.contains("pokemon:1") && newIds.isEmpty(), "Search ids and new ids tracked");

        // A later search that no longer returns an unknown-timer row removes it at its last page.
        PogoFeedData.Entry next = entry("pokemon:2", 5, 6, 0);
        added = PogoFeedMerge.merge(store, Arrays.asList(next), true, true, searchIds, now + 1, newIds);
        check(added == 1 && newIds.contains("pokemon:2"), "New unknown-timer row is added and tagged");
        check(store.stream().noneMatch(e -> e.id.equals("pokemon:1")), "Stale unknown-timer row is evicted");
        check(store.stream().anyMatch(e -> e.id.equals("known")), "Known-timer row survives searches that omit it");

        // Multi-league searches merge several pages before evicting unknown-timer rows.
        store.clear(); searchIds.clear(); newIds.clear();
        PogoFeedData.Entry gl = entry("pokemon:gl", 1, 1, 0), ul = entry("pokemon:ul", 2, 2, 0);
        PogoFeedMerge.merge(store, Arrays.asList(gl), true, false, searchIds, now, newIds);
        check(store.size() == 1, "First page keeps its unknown-timer row");
        PogoFeedMerge.merge(store, Arrays.asList(ul), false, true, searchIds, now, newIds);
        check(store.size() == 2, "Both league pages are kept after the last page");
        check(store.stream().anyMatch(e -> e.id.equals("pokemon:gl"))
            && store.stream().anyMatch(e -> e.id.equals("pokemon:ul")), "Union of league pages retained");

        // A null snapshot never clears rows.
        int before = store.size();
        check(PogoFeedMerge.merge(store, null, true, true, searchIds, now + 2, newIds) == 0
            && store.size() == before, "Null snapshot leaves the store unchanged");
        System.out.println("PASS: feed snapshots preserve revealed coords and evict stale unknown-timer rows");
    }
}
