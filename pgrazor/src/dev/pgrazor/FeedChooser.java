package dev.pgrazor;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.widget.Toast;

import org.json.JSONException;
import org.json.JSONObject;

/** The quick menu's Feeds entry: Nearby (the game's own map combined with every feed) a live feed service (each keeps its own sign-in) or Hot raids. */
final class FeedChooser {
    private FeedChooser() {}

    static void show(Activity activity) {
        boolean nestingPoolOnly = nestsEligibleOnly(activity);
        String[] labels = {"Nearby\nPokémon, raids and places from the game and every feed; optional overlay",
                           "LivePokeMap\nNearby Pokémon, stops, gyms, raids and power spots",
                           "PoGoCoordinates\nPokémon search by IV, PvP rank and more; sign in with Discord",
                           "Hot raids\nBusy raids worldwide, with PGRazor users' reports; Discord sign-in",
                           "Custom / self-hosted feed\nGolbat, PoracleJS or any /v1/hundos endpoint; optional Bearer token",
                           "Nests\nPark nests: " + (nestingPoolOnly ? "current nesting pool only" : "all species; tap to use the nesting pool")};
        AlertDialog choose = ChoiceList.attach(new AlertDialog.Builder(MapTheme.wrap(activity)).setTitle("Feeds")
            .setNegativeButton("Cancel", null).create(), labels, which -> {
                if (which == 0) NearbyDialog.show(activity);
                else if (which == 1) LiveFeedDialog.show(activity);
                else if (which == 2) PogoFeedDialog.show(activity);
                else if (which == 3) HotRaidsDialog.show(activity);
                else if (which == 4) CustomFeedDialog.show(activity);
                else if (which == 5) toggleNests(activity);
            });
        DialogLifecycle.bind(activity, choose, null);
        choose.setOnShowListener(d -> MapTheme.styleButtons(choose));
        choose.show();
    }

    /** The saved park-nest choice shared with the world map's Nests layer; false means every species. */
    static boolean nestsEligibleOnly(Activity activity) {
        try {
            SharedPreferences prefs = AccountProfiles.preferences(activity, PogoFeedFilters.PREFS);
            String stored = prefs.getString(PogoFeedFilters.STORED_KEY, null);
            if (stored != null) return PogoFeedFilters.fromJson(new JSONObject(stored)).isNestEligibleOnly();
        } catch (JSONException ignored) {
            // A missing or corrupt local filter set means the broad default.
        }
        return false;
    }

    /** Flips the app-only park-nest filter and stores it beside the other local display filters. */
    private static void toggleNests(Activity activity) {
        SharedPreferences prefs = AccountProfiles.preferences(activity, PogoFeedFilters.PREFS);
        PogoFeedFilters current;
        try {
            String stored = prefs.getString(PogoFeedFilters.STORED_KEY, null);
            current = stored == null ? new PogoFeedFilters() : PogoFeedFilters.fromJson(new JSONObject(stored));
        } catch (JSONException ignored) {
            current = new PogoFeedFilters();
        }
        boolean next = !current.isNestEligibleOnly();
        try {
            prefs.edit().putString(PogoFeedFilters.STORED_KEY,
                current.withNestEligibleOnly(next).toStoredJson().toString()).apply();
        } catch (JSONException ignored) {
            Toast.makeText(activity, "The nest filter could not be saved.", Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(activity, next
            ? "Nests: current nesting pool only"
            : "Nests: all species", Toast.LENGTH_SHORT).show();
    }
}
