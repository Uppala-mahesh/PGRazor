package dev.pgrazor;

/** Offline checks for the per-run Kecleon skip reason summary and bounded recent list. */
public final class KecleonReasonsTest {
    static void check(boolean ok, String label) { if (!ok) throw new AssertionError(label); }

    public static void main(String[] args) {
        KecleonReasons reasons = new KecleonReasons();
        check(!reasons.record("", "Park", KecleonReasons.Reason.EXPIRED), "empty key rejected");
        check(!reasons.record("k", "Park", null), "missing reason rejected");
        check(!reasons.record("bad\nkey", "Park", KecleonReasons.Reason.EXPIRED), "newline key rejected");
        check(reasons.record("stop:1", "Park", KecleonReasons.Reason.EXPIRED), "record expired");
        check(!reasons.record("stop:1", "Park", KecleonReasons.Reason.EXPIRED), "same sighting reason deduplicated");
        check(reasons.record("stop:1", "Park", KecleonReasons.Reason.COOLDOWN), "same sighting keeps separate reason");
        check(reasons.record("stop:2", "Oak\nSquare", KecleonReasons.Reason.NO_SPAWN), "record no spawn");
        check(reasons.record("stop:3", "Canal", KecleonReasons.Reason.WRONG_SPECIES), "record wrong species");
        check(reasons.record("stop:4", "Museum", KecleonReasons.Reason.SKIPPED), "record skipped");
        check(reasons.record("stop:5", "Tower", KecleonReasons.Reason.CAUGHT), "record caught");
        check(reasons.record("stop:6", "Library", KecleonReasons.Reason.FAILED), "record failed");
        check(reasons.count(KecleonReasons.Reason.EXPIRED) == 1, "expired counted once");
        check(reasons.count(KecleonReasons.Reason.COOLDOWN) == 1, "cooldown counted separately");
        check(reasons.total() == 7, "all categories separated");
        String detail = reasons.detail();
        for (KecleonReasons.Reason reason : KecleonReasons.Reason.values())
            check(detail.contains(reason.title + ": 1"), "detail separates " + reason.title);
        check(detail.contains("- Park - expired") && detail.contains("- Park - cooldown"), "recent shows reasons");
        check(detail.contains("- Oak Square - no spawn"), "recent name cleaned");
        check(!detail.contains("Oak\nSquare"), "recent list text has no embedded newline");

        KecleonReasons bounded = new KecleonReasons();
        for (int i = 0; i < KecleonReasons.MAX_ENTRIES + 5; i++)
            check(bounded.record("stop:" + i, "Stop " + i, KecleonReasons.Reason.COOLDOWN), "record bounded " + i);
        check(bounded.total() == KecleonReasons.MAX_ENTRIES + 5, "counts survive recent eviction");
        String boundedDetail = bounded.detail();
        check(!boundedDetail.contains("Stop 0 -") && boundedDetail.contains("Stop " + (KecleonReasons.MAX_ENTRIES + 4) + " -"),
            "recent list is bounded and newest first");
        int recent = boundedDetail.split("\n- ", -1).length - 1;
        check(recent == KecleonReasons.MAX_RECENT, "recent list capped at " + KecleonReasons.MAX_RECENT + ", got " + recent);

        reasons.clear();
        check(reasons.total() == 0 && reasons.detail().startsWith("Expired: 0\n"), "clear resets summary");
        System.out.println("PASS Kecleon reasons: separated counts, dedupe, cleaning, bounded recent and clear");
    }
}
