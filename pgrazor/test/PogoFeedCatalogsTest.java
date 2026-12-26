package dev.pgrazor;

import org.json.JSONObject;

/** Reopening the feed's filters must load the current catalog instead of reusing a process-wide one. */
public final class PogoFeedCatalogsTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        PogoFeedCatalogs first = new PogoFeedCatalogs();
        check(first.needsLoad("/raids/pokemons"), "First open loads the catalog");
        check(first.get("/raids/pokemons") == null, "Nothing loaded yet");
        JSONObject oldCatalog = new JSONObject().put("generation", 1);
        first.store("/raids/pokemons", oldCatalog);
        check(!first.needsLoad("/raids/pokemons"), "Loaded catalog is reused while the dialog is open");
        check(first.get("/raids/pokemons") == oldCatalog, "Dialog receives the loaded catalog");
        check(first.needsLoad("/quests/catalog-pairs"), "Each endpoint has its own entry");

        // A new feed dialog has a new cache, so it fetches the catalog again after a rotation or reopen.
        PogoFeedCatalogs reopened = new PogoFeedCatalogs();
        check(reopened.needsLoad("/raids/pokemons"), "Reopening the feed reloads the catalog");
        check(reopened.get("/raids/pokemons") == null, "Catalogs from an earlier dialog are not reused");

        // A failed fetch must not pin an empty entry: the next attempt still loads.
        first.store("/rocket/types", null);
        check(first.needsLoad("/rocket/types"), "Failed load is retried");
        first.store("/rocket/types", new JSONObject().put("types", 2));
        check(!first.needsLoad("/rocket/types"), "Successful retry is cached");
        check(!first.needsLoad(null), "Modes without a remote catalog need no load");
        check(first.get(null) == null, "Null path has no catalog");
        System.out.println("PASS: feed filter catalogs are per dialog, fresh on reopen and retry failed loads");
    }
}
