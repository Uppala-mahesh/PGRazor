package dev.pgrazor;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.List;

/** Per-profile saved Collection Intelligence goals. Kept outside settings backups and transfer tools. */
final class CollectionStore {
    private CollectionStore() {}
    static final String SCOPE = "pgrazor-collection";
    static final String KEY_GOALS = "collectionGoalsV1";

    static List<CollectionGoals.Goal> goals(Context context) {
        if (context == null) return CollectionGoals.parse("");
        try {
            Context app = context.getApplicationContext() == null ? context : context.getApplicationContext();
            SharedPreferences prefs = AccountProfiles.preferences(app, SCOPE);
            return CollectionGoals.parse(prefs.getString(KEY_GOALS, ""));
        } catch (RuntimeException unavailable) { return CollectionGoals.parse(""); }
    }

    static void saveGoals(Context context, List<CollectionGoals.Goal> goals) {
        if (context == null) return;
        try {
            Context app = context.getApplicationContext() == null ? context : context.getApplicationContext();
            SharedPreferences prefs = AccountProfiles.preferences(app, SCOPE);
            prefs.edit().putString(KEY_GOALS, CollectionGoals.encode(goals)).apply();
        } catch (RuntimeException unavailable) { /* keep the in-memory list; do not crash the dialog */ }
    }
}
