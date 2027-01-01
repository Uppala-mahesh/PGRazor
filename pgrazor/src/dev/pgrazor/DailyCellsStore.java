package dev.pgrazor;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.TimeZone;
import java.util.HashSet;

/**
 * Per-account storage for {@link DailyCells}, in its own preferences file outside the settings backup.
 * Only the signed-in account's confirmations are loaded; switching accounts saves the old set and loads
 * the new one. Nothing here is shared, exported or uploaded.
 */
public final class DailyCellsStore {
    private DailyCellsStore() {}
    private static final Object LOCK = new Object();
    private static final DailyCells cells = new DailyCells();
    private static SharedPreferences store;
    private static String account = "";
    private static boolean dirty;

    private static String key() {
        String id = AccountProfiles.currentId();
        return id == null || id.isEmpty() ? "unknown" : id;
    }

    static void prepare(Context context) {
        if (context == null) return;
        synchronized (LOCK) {
            if (store != null) return;
            try { store = context.getApplicationContext().getSharedPreferences("pgrazor-daily-cells", Context.MODE_PRIVATE); }
            catch (RuntimeException unavailable) { return; }
            account = "";
            follow(System.currentTimeMillis());
        }
    }

    // Under LOCK: switches to the signed-in account's set.
    private static void follow(long now) {
        String current = key();
        if (current.equals(account)) return;
        if (store != null && !account.isEmpty() && dirty) store.edit().putString(account, cells.save()).apply();
        account = current;
        cells.load(store == null ? "" : store.getString(current, ""), now, TimeZone.getDefault());
        dirty = false;
    }

    /** Records one player-confirmed Zygarde Cell for today and saves it right away. */
    static boolean confirmCell() {
        long now = System.currentTimeMillis();
        synchronized (LOCK) {
            follow(now);
            if (store == null || cells.goalMet(now, TimeZone.getDefault())) return false;
            cells.record(now, TimeZone.getDefault());
            store.edit().putString(account, cells.save()).apply();
            dirty = false;
            return true;
        }
    }

    static boolean goalMet() {
        synchronized (LOCK) {
            long now = System.currentTimeMillis();
            follow(now);
            return cells.goalMet(now, TimeZone.getDefault());
        }
    }

    static GameRoutesController.CellPlan plan(Context context, int limit) {
        prepare(context);
        String owner = key();
        String day = DailyCells.dayKey(System.currentTimeMillis(), TimeZone.getDefault());
        SharedPreferences prefs = AccountProfiles.preferences(context, "pgrazor-cell-routes");
        HashSet<String> done = new HashSet<>();
        if (day.equals(prefs.getString("day", ""))) done.addAll(prefs.getStringSet("done", new HashSet<>()));
        return new GameRoutesController.CellPlan() {
            private boolean valid() {
                return owner.equals(key()) && day.equals(DailyCells.dayKey(System.currentTimeMillis(), TimeZone.getDefault()));
            }
            public String stopReason() {
                if (!valid()) return "Day or profile changed. Start a new Cell run.";
                if ("unknown".equals(owner)) return "Wait for a verified profile.";
                return done.size() >= limit ? "Daily Route limit reached · " + done.size() + " rewarded today" : "";
            }
            public int rewardedToday() { return done.size(); }
            public boolean visitedToday(String id) { return done.contains(id); }
            public void rewarded(String id) {
                if (valid() && done.add(id))
                    prefs.edit().putString("day", day).putStringSet("done", new HashSet<>(done)).apply();
            }
        };
    }

    /** Today's confirmed count against the daily goal, for the signed-in account. */
    static String todayLine() {
        long now = System.currentTimeMillis();
        synchronized (LOCK) {
            follow(now);
            return cells.line(now, TimeZone.getDefault());
        }
    }
}
