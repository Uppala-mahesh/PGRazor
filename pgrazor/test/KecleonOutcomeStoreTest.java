package dev.pgrazor;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashMap;
import java.util.Map;

/** Offline checks for per-profile Kecleon outcome storage and failed saves. */
public final class KecleonOutcomeStoreTest {
    static void check(boolean ok, String label) { if (!ok) throw new AssertionError(label); }

    static final class FakePrefs implements SharedPreferences, SharedPreferences.Editor {
        final Map<String, String> memory = new HashMap<>();
        boolean failPut, failGet;
        public Editor edit() { return this; }
        public String getString(String key, String fallback) {
            if (failGet) throw new RuntimeException("preferences unavailable");
            return memory.containsKey(key) ? memory.get(key) : fallback;
        }
        public Editor putString(String key, String value) {
            if (failPut) throw new RuntimeException("preferences unavailable");
            memory.put(key, value);
            return this;
        }
        public Editor remove(String key) { memory.remove(key); return this; }
        public void apply() {}
        public boolean commit() { return true; }
    }

    static final class FakeContext extends Context {
        final FakePrefs prefs = new FakePrefs();
        public Context getApplicationContext() { return this; }
        public SharedPreferences getSharedPreferences(String name, int mode) { return prefs; }
    }

    public static void main(String[] args) {
        AccountProfiles.id = "profile-one";
        FakeContext context = new FakeContext();
        KecleonOutcomeStore.prepare(context);
        check(AccountProfiles.tracked, "preferences tracked for account-switch flush");
        long now = System.currentTimeMillis(), first = now + 90_000, second = now + 180_000;
        check(KecleonOutcomeStore.remember("stop:1", first, KecleonOutcomes.Outcome.SKIPPED), "remember skipped stop");
        check(KecleonOutcomeStore.remembered("stop:1", first), "same sighting found for profile");
        check(!KecleonOutcomeStore.remembered("stop:1", second), "new sighting at same stop is eligible");
        check(KecleonOutcomeStore.remember("stop:1", first, KecleonOutcomes.Outcome.CAUGHT), "second attempt remembered");
        KecleonOutcomes.Entry entry = KecleonOutcomeStore.find("stop:1", first);
        check(entry != null && entry.outcome == KecleonOutcomes.Outcome.CAUGHT && entry.attempts == 2,
            "attempt count and last outcome kept");
        check(context.prefs.memory.containsKey("profile-one")
            && context.prefs.memory.get("profile-one").contains("CAUGHT"),
            "outcome saved for signed-in profile");

        AccountProfiles.id = "profile-two";
        check(!KecleonOutcomeStore.remembered("stop:1", first), "other profile cannot see previous outcomes");
        check(KecleonOutcomeStore.remember("stop:2", second, KecleonOutcomes.Outcome.NO_SPAWN), "second profile records outcome");
        check(KecleonOutcomeStore.remembered("stop:2", second), "second profile reads own outcome");
        AccountProfiles.id = "profile-one";
        check(KecleonOutcomeStore.remembered("stop:1", first) && !KecleonOutcomeStore.remembered("stop:2", second),
            "switching profiles loads that profile's outcomes");
        KecleonOutcomes restored = new KecleonOutcomes();
        restored.load(context.prefs.memory.get("profile-one"), now);
        check(restored.remembered("stop:1", first, now), "saved outcomes reload for the profile");

        AccountProfiles.id = "profile-three";
        context.prefs.failGet = true;
        check(!KecleonOutcomeStore.remembered("stop:1", first), "unreadable profile starts empty");
        context.prefs.failGet = false;
        AccountProfiles.id = "profile-one";

        check(!KecleonOutcomeStore.remember("stop:3", now - 1, KecleonOutcomes.Outcome.CAUGHT), "expired sighting not stored");
        context.prefs.failPut = true;
        check(KecleonOutcomeStore.remember("stop:4", first, KecleonOutcomes.Outcome.FAILED), "write failure keeps outcome in memory");
        check(KecleonOutcomeStore.remembered("stop:4", first), "outcome readable after failed save");
        context.prefs.failPut = false;
        KecleonOutcomeStore.prepare(null);
        System.out.println("PASS Kecleon outcome store: profile isolation, attempts, expiry and failed writes");
    }
}
