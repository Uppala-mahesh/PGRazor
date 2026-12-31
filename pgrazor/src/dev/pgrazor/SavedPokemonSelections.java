package dev.pgrazor;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/** Exact saved selection identity, separate from catalog visibility. */
final class SavedPokemonSelections {
    private SavedPokemonSelections() {}

    static List<String> unavailable(JSONArray saved, Set<String> available, boolean raids) {
        List<String> missing = new ArrayList<>();
        for (int i = 0; i < saved.length(); i++) {
            String key = key(saved.opt(i), raids);
            if (key == null || !available.contains(key)) missing.add(key == null ? "(unrecognized entry)" : key);
        }
        return missing;
    }

    static JSONArray retainAvailable(JSONArray saved, Set<String> available, boolean raids) {
        JSONArray kept = new JSONArray();
        for (int i = 0; i < saved.length(); i++) {
            Object item = saved.opt(i);
            String key = key(item, raids);
            if (key != null && available.contains(key)) kept.put(item);
        }
        return kept;
    }

    private static String key(Object value, boolean raids) {
        if (!raids) return value == null || value == JSONObject.NULL ? null : String.valueOf(value);
        if (!(value instanceof JSONObject)) return null;
        JSONObject o = (JSONObject) value;
        String form = o.isNull("form_id") ? "" : String.valueOf(o.optInt("form_id"));
        return o.optInt("pokemon_id") + "|" + form + "|" + o.optString("variant", "any");
    }
}
