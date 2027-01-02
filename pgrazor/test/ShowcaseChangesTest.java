package dev.pgrazor;

import java.util.Arrays;
import java.util.Collections;

public final class ShowcaseChangesTest {
    private static PokemonDump.Entry row(String id, Boolean entered, int cp) {
        Object[] details = new Object[PokemonDump.DETAIL_FIELDS.size()];
        details[CollectionData.D_ID] = id;
        details[CollectionData.D_CONTEST] = entered;
        return new PokemonDump.Entry(25, "Pikachu", false, cp, 40, 1, 2, 3, "", "", "", "",
            details, Collections.emptyList());
    }

    private static CollectionData scan(String profile, long time, PokemonDump.Entry... rows) {
        return new CollectionData(Arrays.asList(rows), Collections.singletonMap(25, "Pikachu"), time, false, profile);
    }

    private static void silent(String summary) {
        if (!summary.isEmpty()) throw new AssertionError(summary);
    }

    public static void main(String[] args) {
        ShowcaseChanges changes = new ShowcaseChanges();
        String id = "18446744073709551615";
        PokemonDump.Entry active = row(id, true, 880), standby = row("2", false, 750);
        silent(changes.observe(scan("A", 100, active, standby)));
        silent(changes.observe(scan("A", 200, standby, row(id, true, 900))));
        CollectionData stale = scan("A", 300, row(id, false, 900));
        stale.stale = true;
        silent(changes.observe(stale));
        silent(changes.observe(scan("A", 400, row(id, null, 900))));
        silent(changes.observe(scan("A", 500, active, row(id, false, 900))));
        silent(changes.observe(scan("A", 600, row("0", true, 900))));
        CollectionData changed = scan("A", 700, row(id, false, 900), row("2", true, 750));
        String summary = changes.observe(changed);
        if (!summary.contains("Newly entered · Pikachu · CP 750")
                || !summary.contains("No longer entered · Pikachu · CP 900")
                || summary.contains(id) || !summary.equals(changes.observe(changed))) throw new AssertionError(summary);
        silent(changes.observe(scan("A", 601, active)));
        if (!changes.observe(scan("A", 800, active, standby)).contains("Newly entered")) throw new AssertionError("missed change");
        silent(changes.observe(scan("A", 900, standby)));
        silent(changes.observe(scan("B", 1000, active)));
    }
}
