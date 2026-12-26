package dev.pgrazor;

import java.util.HashMap;
import java.util.List;
import java.util.Set;

/** Merges one PoGoCoordinates snapshot page into the persistent found-Pokémon list. */
final class PogoFeedMerge {
    private PogoFeedMerge() {}

    /**
     * Rows with a known despawn time accumulate until they expire. Rows with an unknown timer
     * belong only to the current search: they stay long enough to merge revealed coordinates into
     * the new snapshot, and are dropped after its last page if this search did not return them.
     * {@code searchIds} spans every page of one search; {@code first} clears it.
     *
     * @return how many new ids were appended to the list
     */
    static int merge(List<PogoFeedData.Entry> store, List<PogoFeedData.Entry> incoming,
                     boolean first, boolean last, Set<String> searchIds, long now, Set<String> newIds) {
        if (incoming == null) return 0;
        if (first) searchIds.clear();
        store.removeIf(e -> e == null || e.expired(now));
        HashMap<String, Integer> index = new HashMap<>();
        for (int i = 0; i < store.size(); i++) index.put(store.get(i).id, i);
        int added = 0;
        for (PogoFeedData.Entry in : incoming) {
            if (in == null || in.expired(now)) continue;
            searchIds.add(in.id);
            Integer at = index.get(in.id);
            if (at == null) {
                index.put(in.id, store.size());
                store.add(in);
                if (newIds != null) newIds.add(in.id);
                added++;
                continue;
            }
            PogoFeedData.Entry old = store.get(at);
            // Same Pokémon in GL and UL: keep both ranks; keep coordinates the user already revealed.
            PogoFeedData.Entry merged = in.withPvpFrom(old);
            store.set(at, old.hasCoords() && !merged.hasCoords() ? merged.withCoords(old.lat, old.lon) : merged);
        }
        if (last) store.removeIf(e -> e == null || e.expired(now) || (e.expiresAt == 0 && !searchIds.contains(e.id)));
        return added;
    }
}
