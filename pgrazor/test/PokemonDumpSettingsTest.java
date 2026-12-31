package dev.pgrazor;

import java.lang.reflect.Field;

/** Boundary checks for the storage read snapshot and the separate file export. */
public final class PokemonDumpSettingsTest {
    private static final android.app.Activity APP = new android.app.Activity();

    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static String row(int dex, int cp) {
        return "{\"dex\":" + dex + ",\"shadow\":false,\"cp\":" + cp + ",\"levelHalf\":40,"
            + "\"atk\":15,\"def\":14,\"hp\":13,\"fast\":\"THUNDER_SHOCK\","
            + "\"charged\":[\"WILD_CHARGE\",\"\"],\"nickname\":\"\"}";
    }

    private static String chunk(long token, String phase, int index, int count, String rows) {
        return "{\"token\":" + token + ",\"phase\":\"" + phase + "\",\"index\":" + index
            + ",\"count\":" + count + ",\"pokemon\":[" + rows + "]}";
    }

    private static NearbyItem species(int dex, int stat) {
        NearbyData.Details own = new NearbyData.Details(NearbyData.Source.OWN_ENCOUNTER, null, null,
            NearbyData.Ivs.of(stat, stat, stat), false, null);
        NearbyData.NativeRow row = new NearbyData.NativeRow("hunt", dex, null, null, null, 1, 2, null, 0, 50000, own);
        return NearbyItem.loaded(new NearbyData.Row(row, NearbyData.Match.NONE, null, false));
    }

    private static long armedToken() {
        String config = PokemonDumpSettings.config();
        expect(config.startsWith("D|"), "config should arm a token, was: " + config);
        return Long.parseLong(config.substring(2));
    }

    private static void setStartedAt(long value) throws Exception {
        Field field = PokemonDumpSettings.class.getDeclaredField("startedAt");
        field.setAccessible(true);
        field.setLong(null, value);
    }

    private static void awaitExport(){
        try { expect(android.os.Handler.saved.await(5,java.util.concurrent.TimeUnit.SECONDS),"export finished"); }
        catch(InterruptedException e){throw new AssertionError(e);}
    }

    private static void clear() {
        android.os.Handler.saved=new java.util.concurrent.CountDownLatch(1);
        PokemonDumpSettings.reset();
        AccountProfiles.id = "A";
        Control.live = true;
        DocumentExport.picked=null;DocumentExport.resume.countDown();
        AndroidStubs.reset();
        android.os.Handler.queue.clear();
        android.os.Handler.accept = true;
    }

    private static void drainToasts() {
        android.os.Handler.drain();
    }

    public static void main(String[] args) throws Exception {
        clear();
        expect(PokemonDumpSettings.ensureScan(APP), "hunt requests initial read");
        long huntToken = armedToken();
        expect(PokemonDumpSettings.ensureScan(APP) && armedToken() == huntToken, "hunt joins active read");
        AccountProfiles.id = "B";
        expect(!PokemonDumpSettings.ensureScan(APP), "different profile cannot join the read");
        scanCompletesWithoutFiles();
        scanRejectsOutOfOrderAndLateChunks();
        scanTimeoutClearsToken();
        scanProfileSwitchStartsNewRead();
        profileSwitchDoesNotBlockOtherOperations();
        scanFailedRefreshKeepsNoSnapshot();
        sameProfileFailedRefreshLabelsPreviousSnapshot();
        sameProfileTimeoutLabelsPreviousSnapshot();
        profileSwitchBackLabelsPreviousSnapshot();
        snapshotLabelsMarkPreviousRefresh();
        exportWritesForActiveProfile();
        exportRejectsProfileSwitch();
        exportRejectsMissingProfileAndErrors();
        exportTimeoutClearsToken();
        System.out.println("PokemonDumpSettings tests passed");
    }

    private static void scanCompletesWithoutFiles() {
        clear();
        PokemonDumpSettings.scan(APP);
        long token = armedToken();
        expect(PokemonDumpSettings.inventory() == null, "no snapshot before the read completes");
        expect(PokemonDumpSettings.scanStatus().contains("Reading storage"), "progress is shown while reading");
        PokemonDumpSettings.publish(chunk(token, "part", 0, 2, row(25, 100)));
        expect(PokemonDumpSettings.inventory() == null, "a part chunk is not a complete snapshot");
        expect(("D|" + token).equals(PokemonDumpSettings.config()), "the token stays armed between chunks");
        PokemonDumpSettings.publish(chunk(token, "done", 1, 2, row(1, 50)));
        expect(PokemonDumpSettings.config().isEmpty(), "the token is cleared after the final chunk");
        Hunt.Inventory bag = PokemonDumpSettings.inventory();
        expect(bag != null && bag.total == 2 && bag.size() == 2, "the verified snapshot is kept in memory");
        expect(bag.captured > 0, "the snapshot records when it was captured");
        expect(PokemonDumpSettings.scanStatus().isEmpty(), "scan status clears after completion");
        expect(AndroidStubs.writes.isEmpty() && AndroidStubs.deletes.isEmpty(), "collection scan must not write files");
        AccountProfiles.id = "B";
        expect(PokemonDumpSettings.inventory() == null, "another profile cannot read the snapshot");
        expect(PokemonDumpSettings.scanStatus().isEmpty(), "another profile gets no scan status");
    }

    private static void scanRejectsOutOfOrderAndLateChunks() {
        clear();
        PokemonDumpSettings.scan(APP);
        long token = armedToken();
        PokemonDumpSettings.publish(chunk(token, "part", 1, 2, row(25, 100)));
        expect(PokemonDumpSettings.config().isEmpty(), "an out-of-order chunk disarms the read");
        expect(PokemonDumpSettings.inventory() == null, "an out-of-order chunk creates no snapshot");
        expect(PokemonDumpSettings.scanStatus().contains("verify the full storage list"), "the failure is reported");
        PokemonDumpSettings.publish(chunk(token, "done", 0, 1, row(1, 50)));
        expect(PokemonDumpSettings.inventory() == null, "a late chunk for the failed token is ignored");
        expect(AndroidStubs.writes.isEmpty() && AndroidStubs.deletes.isEmpty(), "failed scan writes no files");
        PokemonDumpSettings.scan(APP);
        long next = armedToken();
        expect(next != token, "a fresh scan gets a new token");
        PokemonDumpSettings.publish(chunk(next, "done", 0, 1, row(1, 50)));
        expect(PokemonDumpSettings.inventory() != null, "the fresh scan can complete");
    }

    private static void scanTimeoutClearsToken() throws Exception {
        clear();
        PokemonDumpSettings.scan(APP);
        long token = armedToken();
        setStartedAt(System.currentTimeMillis() - 60001L);
        expect(PokemonDumpSettings.scanStatus().contains("timed out"), "a stale read reports a timeout");
        expect(PokemonDumpSettings.config().isEmpty(), "a timed-out read is disarmed");
        expect(PokemonDumpSettings.inventory() == null, "a timed-out read leaves no snapshot");
        PokemonDumpSettings.publish(chunk(token, "done", 0, 1, row(1, 50)));
        expect(PokemonDumpSettings.inventory() == null, "chunks from a timed-out token are ignored");
        PokemonDumpSettings.scan(APP);
        long next = armedToken();
        expect(next != token, "a scan after timeout gets a new token");
        PokemonDumpSettings.publish(chunk(next, "done", 0, 1, row(25, 100)));
        expect(PokemonDumpSettings.inventory() != null, "the new scan completes");
    }

    private static void scanProfileSwitchStartsNewRead() {
        clear();
        PokemonDumpSettings.scan(APP);
        long oldToken = armedToken();
        AccountProfiles.id = "B";
        PokemonDumpSettings.scan(APP);
        String config = PokemonDumpSettings.config();
        expect(config.startsWith("D|"), "the new profile can start its own read: " + config);
        long newToken = Long.parseLong(config.substring(2));
        expect(newToken != oldToken, "the new profile read gets a distinct token");
        PokemonDumpSettings.publish(chunk(oldToken, "done", 0, 1, row(25, 100)));
        expect(PokemonDumpSettings.inventory() == null, "the old profile chunk is ignored after switching");
        expect(config.equals(PokemonDumpSettings.config()), "ignoring the old chunk keeps the new token armed");
        PokemonDumpSettings.publish(chunk(newToken, "done", 0, 1, row(1, 50)));
        Hunt.Inventory bag = PokemonDumpSettings.inventory();
        expect(bag != null && bag.total == 1 && bag.get(1) != null && bag.get(25) == null,
            "only the current profile's snapshot is exposed");
    }

    private static void profileSwitchDoesNotBlockOtherOperations() {
        clear();
        PokemonDumpSettings.scan(APP);
        long oldScan = armedToken();
        AccountProfiles.id = "B";
        PokemonDumpSettings.request(APP);
        long export = armedToken();
        expect(export != oldScan, "a new profile export replaces the previous profile scan token");
        PokemonDumpSettings.publish(chunk(oldScan, "done", 0, 1, row(25, 100)));
        expect(AndroidStubs.writes.isEmpty(), "the old profile scan chunk writes no files");
        expect(("D|" + export).equals(PokemonDumpSettings.config()), "the new profile export stays armed");
        PokemonDumpSettings.publish(chunk(export, "done", 0, 1, row(1, 50)));
        awaitExport();
        expect(AndroidStubs.writes.size() == 2, "the new profile export writes its files: " + AndroidStubs.writes);

        clear();
        PokemonDumpSettings.request(APP);
        long oldExport = armedToken();
        AccountProfiles.id = "B";
        PokemonDumpSettings.scan(APP);
        long scan = armedToken();
        expect(scan != oldExport, "a new profile scan replaces the previous profile export token");
        PokemonDumpSettings.publish(chunk(oldExport, "done", 0, 1, row(25, 100)));
        expect(AndroidStubs.writes.isEmpty(), "the old profile export chunk writes no files");
        expect(("D|" + scan).equals(PokemonDumpSettings.config()), "the new profile scan stays armed");
        PokemonDumpSettings.publish(chunk(scan, "done", 0, 1, row(1, 50)));
        expect(PokemonDumpSettings.inventory() != null, "the new profile scan completes");
    }

    private static void scanFailedRefreshKeepsNoSnapshot() {
        clear();
        PokemonDumpSettings.scan(APP);
        long first = armedToken();
        PokemonDumpSettings.publish(chunk(first, "done", 0, 1, row(25, 100)));
        expect(PokemonDumpSettings.inventory() != null, "first profile snapshot is available");
        AccountProfiles.id = "B";
        PokemonDumpSettings.scan(APP);
        long second = armedToken();
        PokemonDumpSettings.publish(chunk(second, "part", 1, 2, row(1, 50)));
        expect(PokemonDumpSettings.inventory() == null, "a failed scan leaves the new profile without a snapshot");
        AccountProfiles.id = "A";
        expect(PokemonDumpSettings.inventory() == null, "the old profile snapshot does not reappear after a failed refresh");
    }

    private static void sameProfileFailedRefreshLabelsPreviousSnapshot() {
        clear();
        PokemonDumpSettings.scan(APP);
        long first = armedToken();
        PokemonDumpSettings.publish(chunk(first, "done", 0, 1, row(25, 100)));
        Hunt.Inventory snapshot = PokemonDumpSettings.inventory();
        NearbyItem absent = species(415, 15);
        expect(snapshot != null && !PokemonDumpSettings.snapshotStale(), "a completed read is current");
        expect(Hunt.matches(Hunt.ACTIVE | Hunt.MISSING, absent, snapshot), "current snapshot checks species absence");
        PokemonDumpSettings.scan(APP);
        long refresh = armedToken();
        expect(PokemonDumpSettings.inventory() == snapshot, "the previous snapshot stays available while refreshing");
        expect(PokemonDumpSettings.snapshotStale(), "the old snapshot is marked previous during a refresh");
        expect(!Hunt.matches(Hunt.ACTIVE | Hunt.MISSING, absent, PokemonDumpSettings.inventory(),
            PokemonDumpSettings.snapshotStale()), "storage rules wait while the refresh is pending");
        expect(PokemonDumpSettings.scanStatus().contains("Reading storage"), "the refresh progress is reported");
        PokemonDumpSettings.publish(chunk(refresh, "part", 1, 2, row(1, 50)));
        expect(PokemonDumpSettings.scanStatus().contains("verify the full storage list"), "the failed refresh reports an error");
        expect(PokemonDumpSettings.inventory() == snapshot, "a failed refresh leaves the previous snapshot available");
        expect(PokemonDumpSettings.snapshotStale(), "the kept snapshot is labelled previous after a failed refresh");
        expect(!Hunt.matches(Hunt.ACTIVE | Hunt.MISSING, absent, PokemonDumpSettings.inventory(),
            PokemonDumpSettings.snapshotStale()), "storage rules stay blocked after a failed refresh");
        expect(Hunt.snapshotLine(snapshot, PokemonDumpSettings.snapshotStale(), System.currentTimeMillis())
            .startsWith("Previous snapshot · "), "the status line marks the previous snapshot");
        PokemonDumpSettings.publish(chunk(refresh, "done", 0, 1, row(1, 50)));
        expect(PokemonDumpSettings.inventory() == snapshot, "a late chunk for the failed refresh is ignored");
        expect(AndroidStubs.writes.isEmpty() && AndroidStubs.deletes.isEmpty(), "a failed refresh writes no files");
        PokemonDumpSettings.scan(APP);
        long retry = armedToken();
        PokemonDumpSettings.publish(chunk(retry, "done", 0, 1, row(1, 50)));
        Hunt.Inventory fresh = PokemonDumpSettings.inventory();
        expect(fresh != null && fresh != snapshot && fresh.get(1) != null && fresh.get(25) == null,
            "a completed refresh replaces the previous snapshot");
        expect(!PokemonDumpSettings.snapshotStale(), "the replaced snapshot is current again");
        expect(Hunt.matches(Hunt.ACTIVE | Hunt.MISSING, absent, PokemonDumpSettings.inventory(),
            PokemonDumpSettings.snapshotStale()), "storage rules resume with the current snapshot");
        expect(Hunt.matches(Hunt.ACTIVE | Hunt.MISSING, species(1, 15), PokemonDumpSettings.inventory(),
            PokemonDumpSettings.snapshotStale()) == false, "the new snapshot still excludes stored species");
        expect(PokemonDumpSettings.scanStatus().isEmpty(), "scan status clears after the retry completes");
    }

    private static void sameProfileTimeoutLabelsPreviousSnapshot() throws Exception {
        clear();
        PokemonDumpSettings.scan(APP);
        long first = armedToken();
        PokemonDumpSettings.publish(chunk(first, "done", 0, 1, row(25, 100)));
        Hunt.Inventory snapshot = PokemonDumpSettings.inventory();
        PokemonDumpSettings.scan(APP);
        long refresh = armedToken();
        setStartedAt(System.currentTimeMillis() - 60001L);
        expect(PokemonDumpSettings.scanStatus().contains("timed out"), "the timed-out refresh reports a timeout");
        expect(PokemonDumpSettings.inventory() == snapshot, "a timed-out refresh keeps the previous snapshot available");
        expect(PokemonDumpSettings.snapshotStale(), "the kept snapshot is labelled previous after a timeout");
        expect(PokemonDumpSettings.config().isEmpty(), "the timed-out refresh is disarmed");
        PokemonDumpSettings.publish(chunk(refresh, "done", 0, 1, row(1, 50)));
        expect(PokemonDumpSettings.inventory() == snapshot, "a late chunk after a timeout is ignored");
        PokemonDumpSettings.scan(APP);
        long retry = armedToken();
        PokemonDumpSettings.publish(chunk(retry, "done", 0, 1, row(1, 50)));
        expect(PokemonDumpSettings.inventory() != snapshot, "a scan after a timeout replaces the snapshot");
        expect(!PokemonDumpSettings.snapshotStale(), "the snapshot after a timeout retry is current");
    }

    private static void profileSwitchBackLabelsPreviousSnapshot() {
        clear();
        PokemonDumpSettings.scan(APP);
        long first = armedToken();
        PokemonDumpSettings.publish(chunk(first, "done", 0, 1, row(25, 100)));
        Hunt.Inventory snapshot = PokemonDumpSettings.inventory();
        expect(snapshot != null && !PokemonDumpSettings.snapshotStale(), "a completed read is current");
        AccountProfiles.id = "B";
        expect(PokemonDumpSettings.inventory() == null, "another profile cannot see the snapshot");
        expect(!PokemonDumpSettings.snapshotStale(), "the other profile has no previous snapshot");
        expect(PokemonDumpSettings.scanStatus().isEmpty(), "the other profile gets no scan status");
        AccountProfiles.id = "A";
        expect(PokemonDumpSettings.inventory() == snapshot,
            "switching back without a new read keeps the earlier profile snapshot available");
        expect(PokemonDumpSettings.snapshotStale(), "the kept snapshot is marked previous after switching profiles");
        expect(!Hunt.matches(Hunt.ACTIVE | Hunt.MISSING, species(415, 15), PokemonDumpSettings.inventory(),
            PokemonDumpSettings.snapshotStale()), "storage rules wait for a current read after switching back");
        expect(PokemonDumpSettings.scanStatus().isEmpty(), "no refresh failure is reported for the kept snapshot");
        expect(Hunt.snapshotLine(snapshot, PokemonDumpSettings.snapshotStale(), System.currentTimeMillis())
            .startsWith("Previous snapshot · "), "the status line marks the switched-back snapshot previous");
        expect(Hunt.collectionSnapshotLine(snapshot, PokemonDumpSettings.snapshotStale(), System.currentTimeMillis())
            .startsWith("Previous snapshot captured "), "the collection header marks the switched-back snapshot previous");
        PokemonDumpSettings.scan(APP);
        long refresh = armedToken();
        expect(PokemonDumpSettings.snapshotStale(), "a new read keeps the previous label while it runs");
        PokemonDumpSettings.publish(chunk(refresh, "done", 0, 1, row(1, 50)));
        Hunt.Inventory fresh = PokemonDumpSettings.inventory();
        expect(fresh != null && fresh != snapshot && fresh.get(1) != null && fresh.get(25) == null,
            "a completed read after returning replaces the previous snapshot");
        expect(!PokemonDumpSettings.snapshotStale(), "the replaced snapshot is current again");
        expect(Hunt.matches(Hunt.ACTIVE | Hunt.MISSING, species(25, 15), PokemonDumpSettings.inventory(),
            PokemonDumpSettings.snapshotStale()), "storage rules resume after the read completes");
        expect(PokemonDumpSettings.scanStatus().isEmpty(), "scan status clears after the new read");
        expect(AndroidStubs.writes.isEmpty() && AndroidStubs.deletes.isEmpty(),
            "switching profiles and reading storage writes no files");
    }

    private static void snapshotLabelsMarkPreviousRefresh() {
        long now = 10_000_000L;
        Hunt.Inventory bag = new Hunt.Inventory();
        bag.total = 3;
        bag.shiny = 1;
        bag.perfect = 1;
        bag.captured = now - 5 * 60_000L;
        expect("5 minutes ago".equals(Hunt.snapshotAge(bag.captured, now)), "age shows elapsed minutes");
        expect("just now".equals(Hunt.snapshotAge(now - 20_000L, now)), "recent captures read as just now");
        expect("3 stored · 0 species · 5 minutes ago".equals(Hunt.snapshotLine(bag, false, now)),
            "a current snapshot line has no previous label");
        expect("Previous snapshot · 3 stored · 0 species · 5 minutes ago".equals(Hunt.snapshotLine(bag, true, now)),
            "a stale snapshot line is marked previous");
        String header = Hunt.collectionSnapshotLine(bag, true, now);
        expect(header.contains("Previous snapshot captured 5 minutes ago — latest refresh incomplete.") &&
            header.contains("3 stored · 1 shiny · 1 perfect"), "collection header marks the previous snapshot");
        expect(Hunt.collectionSnapshotLine(bag, false, now).startsWith("Snapshot captured 5 minutes ago."),
            "collection header labels a current snapshot");
    }

    private static void exportWritesForActiveProfile() {
        clear();
        PokemonDumpSettings.request(APP);
        drainToasts();
        expect(AndroidStubs.toasts.toString().contains("Exporting owned Pokemon"), "export start is announced");
        long exportToken = armedToken();
        expect(!PokemonDumpSettings.ensureScan(APP) && armedToken() == exportToken, "hunt waits for active export");
        long token = armedToken();
        String event = "{\"token\":" + token + ",\"phase\":\"done\",\"index\":0,\"count\":1,\"pokemon\":["
            + row(25, 100) + "],\"tags\":[{\"id\":\"1\",\"name\":\"PvP\",\"color\":\"BLUE\"}]}";
        PokemonDumpSettings.publish(event);
        expect(PokemonDumpSettings.config().isEmpty(), "export is disarmed after writing");
        awaitExport();
        expect(AndroidStubs.writes.size() == 3, "ordinary export writes dump, CSV and tags: " + AndroidStubs.writes);
        expect(AndroidStubs.writes.get(0).contains("pokemon-dump.json=") && AndroidStubs.writes.get(0).contains("Pikachu"),
            "dump file contains the exported species");
        expect(AndroidStubs.writes.get(1).contains("pokemon-pvpoke.csv=") && AndroidStubs.writes.get(1).contains("pikachu,"),
            "CSV file contains the PvPoke row");
        expect(AndroidStubs.writes.get(2).contains("pokemon-tags.json=") && AndroidStubs.writes.get(2).contains("PvP"),
            "tags file is written when present");
        drainToasts();
        expect(AndroidStubs.toasts.toString().contains("Exported 1 Pokemon"), "export summary is announced");
        expect(PokemonDumpSettings.inventory() == null, "an export does not replace the collection snapshot");
    }

    private static void exportRejectsProfileSwitch() {
        clear();
        PokemonDumpSettings.request(APP);
        long token = armedToken();
        AccountProfiles.id = "B";
        PokemonDumpSettings.publish(chunk(token, "done", 0, 1, row(25, 100)));
        expect(PokemonDumpSettings.config().isEmpty(), "a cross-profile export is disarmed");
        expect(AndroidStubs.writes.isEmpty() && AndroidStubs.deletes.isEmpty(), "a cross-profile export writes no files");
        drainToasts();
        expect(AndroidStubs.toasts.toString().contains("Export failed: account changed"), "the rejection is reported");
    }

    private static void exportRejectsMissingProfileAndErrors() {
        clear();
        AccountProfiles.id = "";
        PokemonDumpSettings.request(APP);
        expect(PokemonDumpSettings.config().isEmpty(), "no export is armed without an active profile");
        drainToasts();
        expect(AndroidStubs.toasts.toString().contains("Waiting for the active profile"), "missing profile is reported");

        clear();
        PokemonDumpSettings.request(APP);
        long token = armedToken();
        PokemonDumpSettings.publish("{\"token\":" + token + ",\"phase\":\"error\",\"message\":\"storage unavailable\"}");
        expect(PokemonDumpSettings.config().isEmpty(), "an error phase disarms the export");
        expect(AndroidStubs.writes.isEmpty(), "an error phase writes no files");
        drainToasts();
        expect(AndroidStubs.toasts.toString().contains("Export failed: storage unavailable"), "export error is reported");

        clear();
        PokemonDumpSettings.request(APP);
        token = armedToken();
        PokemonDumpSettings.publish(chunk(token, "part", 1, 2, row(25, 100)));
        expect(PokemonDumpSettings.config().isEmpty(), "an out-of-order export chunk disarms the export");
        expect(AndroidStubs.writes.isEmpty(), "an out-of-order export writes no files");
        drainToasts();
        expect(AndroidStubs.toasts.toString().contains("Export failed: incomplete export data"), "incomplete export is reported");
        PokemonDumpSettings.publish(chunk(token, "done", 0, 1, row(25, 100)));
        expect(AndroidStubs.writes.isEmpty(), "a late chunk after a failed export is ignored");
    }

    private static void exportTimeoutClearsToken() throws Exception {
        clear();
        PokemonDumpSettings.request(APP);
        long token = armedToken();
        setStartedAt(System.currentTimeMillis() - 60001L);
        expect(PokemonDumpSettings.config().isEmpty(), "a timed-out export is disarmed");
        PokemonDumpSettings.publish(chunk(token, "done", 0, 1, row(25, 100)));
        expect(AndroidStubs.writes.isEmpty(), "a timed-out export writes no files");
        PokemonDumpSettings.request(APP);
        long next = armedToken();
        expect(next != token, "a new export after timeout gets a new token");
    }
}
