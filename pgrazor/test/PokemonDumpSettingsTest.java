package dev.pgrazor;

import java.lang.reflect.Field;

/** Boundary checks for the storage read snapshot and the separate file export. */
public final class PokemonDumpSettingsTest {
    private static final android.content.Context APP = new android.content.Context();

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

    private static void clear() {
        PokemonDumpSettings.reset();
        AccountProfiles.id = "A";
        Control.live = true;
        AndroidStubs.reset();
        android.os.Handler.queue.clear();
        android.os.Handler.accept = true;
    }

    private static void drainToasts() {
        android.os.Handler.drain();
    }

    public static void main(String[] args) throws Exception {
        scanCompletesWithoutFiles();
        scanRejectsOutOfOrderAndLateChunks();
        scanTimeoutClearsToken();
        scanProfileSwitchStartsNewRead();
        profileSwitchDoesNotBlockOtherOperations();
        scanFailedRefreshKeepsNoSnapshot();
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

    private static void exportWritesForActiveProfile() {
        clear();
        PokemonDumpSettings.request(APP);
        drainToasts();
        expect(AndroidStubs.toasts.toString().contains("Exporting owned Pokemon"), "export start is announced");
        long token = armedToken();
        String event = "{\"token\":" + token + ",\"phase\":\"done\",\"index\":0,\"count\":1,\"pokemon\":["
            + row(25, 100) + "],\"tags\":[{\"id\":\"1\",\"name\":\"PvP\",\"color\":\"BLUE\"}]}";
        PokemonDumpSettings.publish(event);
        expect(PokemonDumpSettings.config().isEmpty(), "export is disarmed after writing");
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
