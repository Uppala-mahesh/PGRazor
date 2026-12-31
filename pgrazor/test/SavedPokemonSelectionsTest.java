package dev.pgrazor;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

public final class SavedPokemonSelectionsTest {
    private static void check(boolean ok, String description) {
        if (!ok) throw new AssertionError(description);
    }
    private static Set<String> keys(String... keys) { return new HashSet<>(Arrays.asList(keys)); }

    public static void main(String[] args) throws Exception {
        JSONArray saved = new JSONArray().put(101).put(202);
        Set<String> current = keys("202", "303");
        check(SavedPokemonSelections.unavailable(saved, current, false).equals(Collections.singletonList("101")), "missing saved ID visible");
        check(saved.length() == 2, "reading missing picks does not mutate spec");
        JSONArray edited = new JSONArray().put(101).put(202).put(303);
        JSONArray kept = SavedPokemonSelections.retainAvailable(edited, current, false);
        check(kept.length() == 2 && kept.getInt(0) == 202 && kept.getInt(1) == 303, "clear preserves catalog selections and subsequent edits");
        check(edited.length() == 3, "clear produces a new array");
        check(SavedPokemonSelections.unavailable(saved, keys(), false).size() == 2, "empty catalog exposes saved IDs");
        check(SavedPokemonSelections.retainAvailable(saved, keys(), false).length() == 0, "explicit clear works with empty catalog");
        JSONArray reward = new JSONArray().put(999000001L).put(999000002L);
        kept = SavedPokemonSelections.retainAvailable(reward, keys("999000002"), false);
        check(kept.length() == 1 && kept.getLong(0) == 999000002L, "packed quest IDs remain exact");
        JSONObject a = new JSONObject().put("pokemon_id", 999).put("form_id", 1).put("variant", "shadow");
        JSONObject b = new JSONObject().put("pokemon_id", 999).put("form_id", 1).put("variant", "normal");
        JSONObject c = new JSONObject().put("pokemon_id", 999).put("form_id", JSONObject.NULL).put("variant", "shadow");
        JSONArray bosses = new JSONArray().put(a).put(b).put(c).put(JSONObject.NULL);
        Set<String> listed = keys("999|1|shadow");
        check(SavedPokemonSelections.unavailable(bosses, listed, true).equals(Arrays.asList("999|1|normal", "999||shadow", "(unrecognized entry)")), "raid identity includes form and variant, malformed entry exposed");
        kept = SavedPokemonSelections.retainAvailable(bosses, listed, true);
        check(kept.length() == 1 && kept.getJSONObject(0) == a, "clear preserves original raid tuple object");
        System.out.println("PASS: stale saved selections, exact IDs, nonmutating clear and empty catalogs");
    }
}
