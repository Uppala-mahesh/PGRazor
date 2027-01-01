package dev.pgrazor;

/** Offline checks for Kecleon sighting outcome retention, expiry, codec and malformed input. */
public final class KecleonOutcomesTest {
    static void check(boolean ok, String label) { if (!ok) throw new AssertionError(label); }

    public static void main(String[] args) {
        long now = 1_700_000_000_000L, first = now + 90_000, second = now + 180_000;
        KecleonOutcomes outcomes = new KecleonOutcomes();
        check(!outcomes.record("", first, KecleonOutcomes.Outcome.CAUGHT, now), "empty stop rejected");
        check(!outcomes.record("stop:1", now, KecleonOutcomes.Outcome.CAUGHT, now), "expired sighting not stored");
        check(!outcomes.record("stop:1", first, null, now), "null outcome rejected");
        check(outcomes.record("stop|1;%20", first, KecleonOutcomes.Outcome.SKIPPED, now), "record special stop identity");
        check(outcomes.remembered("stop|1;%20", first, now), "same sighting remembered");
        check(!outcomes.remembered("stop|1;%20", second, now), "new sighting at same stop is eligible");
        KecleonOutcomes.Entry skipped = outcomes.find("stop|1;%20", first, now);
        check(skipped != null && skipped.outcome == KecleonOutcomes.Outcome.SKIPPED && skipped.attempts == 1,
            "first outcome and attempt count stored");
        check(outcomes.record("stop|1;%20", first, KecleonOutcomes.Outcome.CAUGHT, now + 1000), "second attempt recorded");
        KecleonOutcomes.Entry caught = outcomes.find("stop|1;%20", first, now + 1000);
        check(caught != null && caught.outcome == KecleonOutcomes.Outcome.CAUGHT && caught.attempts == 2,
            "last outcome and attempt count updated");

        String saved = outcomes.save(now + 1000);
        check(saved.contains("|CAUGHT|2"), "saved text keeps outcome and attempts");
        KecleonOutcomes restored = new KecleonOutcomes();
        restored.load(saved, now + 1000);
        KecleonOutcomes.Entry again = restored.find("stop|1;%20", first, now + 1000);
        check(again != null && again.stop.equals("stop|1;%20") && again.expiry == first
            && again.outcome == KecleonOutcomes.Outcome.CAUGHT && again.attempts == 2,
            "roundtrip preserves identity, expiry, outcome and attempts");

        restored.load(saved + ";garbage;bad|line|0|0;x%ZZ|" + first + "|CAUGHT|1;"
            + "ok|" + first + "|NOPE|1;" + "zero|" + first + "|SKIPPED|0", now + 1000);
        check(restored.activeCount(now + 1000) == 1 && restored.remembered("stop|1;%20", first, now + 1000),
            "malformed and unknown lines skipped, valid line kept");

        check(outcomes.record("stop:2", first, KecleonOutcomes.Outcome.WRONG_SPECIES, now + 1000), "record wrong species");
        String withWrong = outcomes.save(now + 1000);
        check(withWrong.contains("|WRONG_SPECIES|1"), "wrong species serialized");
        KecleonOutcomes wrong = new KecleonOutcomes();
        wrong.load(withWrong, now + 1000);
        KecleonOutcomes.Entry wrongEntry = wrong.find("stop:2", first, now + 1000);
        check(wrongEntry != null && wrongEntry.outcome == KecleonOutcomes.Outcome.WRONG_SPECIES,
            "wrong species survives roundtrip");

        check(!outcomes.remembered("stop|1;%20", first, first), "entry expires at report expiry");
        check(outcomes.activeCount(first) == 0, "expired entries pruned");
        check(outcomes.save(first).isEmpty(), "expired entries not serialized");
        KecleonOutcomes stale = new KecleonOutcomes();
        stale.load(saved, first);
        check(stale.activeCount(first) == 0, "expired entries dropped on load");

        KecleonOutcomes bounded = new KecleonOutcomes();
        for (int i = 0; i < KecleonOutcomes.MAX_ENTRIES + 5; i++) {
            check(bounded.record("stop:" + i, first, KecleonOutcomes.Outcome.NO_SPAWN, now), "record bounded stop " + i);
        }
        check(bounded.activeCount(now) == KecleonOutcomes.MAX_ENTRIES, "entry count capped");
        check(!bounded.remembered("stop:0", first, now) && bounded.remembered("stop:" + (KecleonOutcomes.MAX_ENTRIES + 4), first, now),
            "oldest entries trimmed first");
        System.out.println("PASS Kecleon outcomes: per-sighting remember, attempts, expiry, codec and malformed input");
    }
}
