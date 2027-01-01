package dev.pgrazor;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Per-profile storage for short-lived Kecleon stop outcomes, in its own preferences file outside the
 * settings backup. Only the signed-in account's unexpired sightings are loaded; switching loads the
 * new profile's records and each recorded outcome is saved right away. A failed save keeps the
 * in-memory outcome for this process without crashing. Nothing here shares, exports or starts work.
 */
final class KecleonOutcomeStore {
    private KecleonOutcomeStore() {}
    private static final Object LOCK = new Object();
    private static final KecleonOutcomes outcomes = new KecleonOutcomes();
    private static SharedPreferences store;
    private static String account = "";
    static final String FILE = "pgrazor-kecleon-outcomes";

    private static String key() {
        String id = AccountProfiles.currentId();
        return id == null || id.isEmpty() ? "unknown" : id;
    }

    static void prepare(Context context) {
        if (context == null) return;
        synchronized (LOCK) {
            if (store != null) return;
            try {
                Context app = context.getApplicationContext();
                store = (app == null ? context : app).getSharedPreferences(FILE, Context.MODE_PRIVATE);
            } catch (RuntimeException unavailable) { return; }
            AccountProfiles.trackPreferences(store);
            account = "";
            follow(System.currentTimeMillis());
        }
    }

    // Under LOCK: switches to the signed-in account's records.
    private static void follow(long now) {
        String current = key();
        if (current.equals(account)) return;
        account = current;
        String text = "";
        if (store != null) {
            try { text = store.getString(current, ""); }
            catch (RuntimeException unavailable) { text = ""; }
        }
        outcomes.load(text, now);
    }

    /** Whether this stop sighting already has a remembered outcome for the signed-in profile. */
    static boolean remembered(String stop, long expiry) {
        long now = System.currentTimeMillis();
        synchronized (LOCK) {
            follow(now);
            return outcomes.remembered(stop, expiry, now);
        }
    }

    /** Remembers one outcome for this stop sighting; expired sightings are not kept. */
    static boolean remember(String stop, long expiry, KecleonOutcomes.Outcome outcome) {
        long now = System.currentTimeMillis();
        synchronized (LOCK) {
            follow(now);
            if (!outcomes.record(stop, expiry, outcome, now)) return false;
            if (store != null) {
                try { store.edit().putString(account, outcomes.save(now)).apply(); }
                catch (RuntimeException unavailable) { /* keep the in-memory outcome */ }
            }
            return true;
        }
    }

    static KecleonOutcomes.Entry find(String stop, long expiry) {
        long now = System.currentTimeMillis();
        synchronized (LOCK) {
            follow(now);
            return outcomes.find(stop, expiry, now);
        }
    }

    static int activeCount() {
        long now = System.currentTimeMillis();
        synchronized (LOCK) {
            follow(now);
            return outcomes.activeCount(now);
        }
    }
}
