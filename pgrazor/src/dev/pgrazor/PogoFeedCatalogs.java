package dev.pgrazor;

import java.util.HashMap;
import org.json.JSONObject;

/**
 * Option catalogs loaded while one PoGoCoordinates feed dialog is open. Kept per dialog (not
 * static) so closing and reopening the feed reloads the site's current rotation choices; a failed
 * load is not stored and is retried the next time its filters are opened.
 */
final class PogoFeedCatalogs {
    private final HashMap<String, JSONObject> loaded = new HashMap<>();

    boolean needsLoad(String path) { return path != null && !loaded.containsKey(path); }

    void store(String path, JSONObject catalog) {
        if (path != null && catalog != null) loaded.put(path, catalog);
    }

    JSONObject get(String path) { return path == null ? null : loaded.get(path); }
}
