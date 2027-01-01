package dev.pgrazor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Pure-Java tests for Collection Intelligence, goals, medal capability states and 50k storage stress. */
public final class CollectionIntelligenceTest {
    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void equal(Object expected, Object actual, String message) {
        if (expected == null ? actual != null : !expected.equals(actual))
            throw new AssertionError(message + " expected=" + expected + " actual=" + actual);
    }

    private static Object[] details(String form, String costume, String size, String background,
                                    boolean shiny, boolean favorite, boolean contest, long candy, long xl) {
        Object[] d = new Object[20];
        d[0] = "id"; d[1] = shiny; d[2] = false; d[3] = false;
        d[4] = form; d[5] = costume; d[6] = "GENDER_MALE"; d[7] = size;
        d[8] = 1_700_000_000_000L; d[9] = 0L; d[10] = favorite; d[11] = false;
        d[12] = "MAX_NONE"; d[13] = background; d[14] = Collections.emptyList();
        d[15] = Collections.emptyList(); d[16] = contest; d[17] = false;
        d[18] = candy; d[19] = xl;
        return d;
    }

    private static PokemonDump.Entry entry(int dex, String name, int cp, int atk, int def, int hp,
                                           boolean shadow, Object[] details, List<String> missing) {
        return new PokemonDump.Entry(dex, name, shadow, cp, 40, atk, def, hp,
            "FAST", "CHARGED", "", "", details, missing == null ? Collections.emptyList() : missing);
    }

    private static PokemonDump.Entry plain(int dex, String name, int cp, int iv) {
        return entry(dex, name, cp, iv, iv, iv, false,
            details("NONE", "NONE", "NONE", "NONE", false, false, false, 100, 10), null);
    }

    private static Map<Integer, String> names() {
        Map<Integer, String> names = new HashMap<>();
        names.put(1, "Bulbasaur"); names.put(4, "Charmander"); names.put(25, "Pikachu"); names.put(133, "Eevee");
        return names;
    }

    public static void main(String[] args) throws Exception {
        if (args.length > 0) {
            byte[] bytes = java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(args[0]));
            MedalCatalog bundled = MedalCatalog.parse(new String(bytes, java.nio.charset.StandardCharsets.UTF_8));
            int runs = 0, walks = 0, regions = 0;
            Set<Integer> covered = new HashSet<>();
            for (MedalCatalog.Medal medal : bundled.medals) {
                if ("pokedex_region".equals(medal.metric)) {
                    regions++;
                    equal(medal.tiers[3], medal.region().size(), "bundled region size");
                    for (int id : medal.region()) expect(covered.add(id), "unique regional target");
                }
                if (medal.walkable()) walks++;
                if (!medal.huntable()) continue;
                runs++;
                if ("pikachu-fan".equals(medal.id)) expect(medal.targets.cardinality() == 1 && medal.targets.get(25), "Pikachu only");
                if ("type_catch".equals(medal.metric)) expect(!medal.targets.isEmpty(), "target species required");
                for (int tier : medal.tiers) expect(tier > 0, "no unknown catch goal");
            }
            equal(10, regions, "regional storage hunts");
            equal(3, walks, "bundled automatic medal walks");
            equal(22, runs, "bundled automatic medal hunts");
        }
        overviewAndTraits();
        searchAndSpecies();
        cleanupProtectionAndMissingFields();
        goalsEvaluation();
        goalsPersistenceAndProposal();
        medalsParseAndProgress();
        stressFiftyThousand();
        System.out.println("CollectionIntelligence tests passed");
    }

    private static void overviewAndTraits() {
        List<PokemonDump.Entry> rows = new ArrayList<>();
        // Pikachu: shiny perfect XXL, entered, costume, background, candy 120/4
        rows.add(entry(25, "Pikachu", 1234, 15, 15, 15, false,
            details("PICHU", "HAT", "XXL", "STAR", true, true, true, 120, 4), null));
        // Pikachu plain
        rows.add(plain(25, "Pikachu", 500, 10));
        // Bulbasaur shiny not perfect
        rows.add(entry(1, "Bulbasaur", 800, 15, 14, 13, false,
            details("NONE", "NONE", "XXS", "NONE", true, false, false, 80, 2), null));
        // Eevee shadow plain
        rows.add(entry(133, "Eevee", 600, 12, 12, 12, true,
            details("NONE", "NONE", "NONE", "NONE", false, false, false, -1, -1), null));
        CollectionData d = new CollectionData(rows, names(), 1000L, false, "A");
        equal("{25}", d.showcaseTargets(true, 1025).toString(), "only entered species with no spare");
        equal("{}", d.showcaseTargets(true, 24).toString(), "skip unsupported species");
        equal(25, d.showcaseSpecies("pikachu"), "species by name");
        equal(4, d.showcaseSpecies("4"), "species outside storage");
        equal(0, d.showcaseSpecies("#1"), "ambiguous entry number");
        equal(0, d.showcaseSpecies("Pika"), "partial match cannot start travel");
        equal(Collections.emptyList(), d.showcaseIndices(true), "already entered hidden");
        equal(Arrays.asList(2), d.showcaseIndices(false), "known free XXS");
        equal(CollectionData.Candidate.ABSENT, d.showcaseCandidate(25, true), "entered does not count as free");
        equal(CollectionData.Candidate.PRESENT, d.showcaseCandidate(1, false), "available size skips hunt");
        Object[] missing = details("NONE", "NONE", "XXL", "NONE", false, false, false, 0, 0);
        missing[16] = null;
        Object[] busy = missing.clone();
        busy[11] = true;
        CollectionData incomplete = new CollectionData(Arrays.asList(
            entry(1, "Bulbasaur", 500, 10, 10, 10, false, missing, null),
            entry(25, "Pikachu", 500, 10, 10, 10, false, busy, null)), names(), 1000L, false, "A");
        equal(CollectionData.Candidate.UNKNOWN, incomplete.showcaseCandidate(1, true), "missing contest blocks hunt");
        equal(CollectionData.Candidate.ABSENT, incomplete.showcaseCandidate(25, true), "deployed unavailable");
        equal(Collections.emptyList(), incomplete.showcaseIndices(true), "missing and deployed hidden");
        equal(4, d.total(), "total rows");
        equal(3, d.speciesCount(), "species count");
        equal(2, d.shinyCount(), "shiny count");
        equal(1, d.perfectCount(), "perfect count");
        equal(1, d.xxlCount(), "xxl count");
        equal(1, d.xxsCount(), "xxs count");
        equal(1, d.costumeCount(), "costume count");
        equal(1, d.backgroundCount(), "background count");
        equal(1, d.shadowCount(), "shadow count");
        equal(1, d.contestCount(), "contest count");
        equal(1, d.favoriteCount(), "favorite count");
        equal(0, d.strongCount(), "strong count");
        equal(0, d.luckyCount(), "lucky count");
        equal(45, d.bestIv(), "best IV");
        equal(2, d.species(25).count, "Pikachu count");
        expect(d.hasShiny(25) && d.hasShundo(25) && d.hasXXL(25) && d.hasCostume(25), "Pikachu traits");
        expect(d.hasShiny(1) && !d.hasShundo(1) && d.hasXXS(1), "Bulbasaur traits");
        expect(d.owned(133) && !d.hasShiny(133), "Eevee traits");
        expect(!d.owned(4), "Charmander absent");
        expect(d.hasAlternateForm(25), "form counts as alternate");
        expect(!d.hasAlternateForm(133), "NONE form is default");
        equal("Pikachu", d.name(25), "species name from map");
        equal("#6", d.name(6), "name fallback for species absent from names map");
        equal("Charmander", d.name(4), "name from names map for absent species");
        expect(d.healthLine().contains("4 stored") && d.healthLine().contains("1 species with duplicates"),
            "health line: " + d.healthLine());
        expect(d.traitsLine().contains("1 in Showcases") && d.traitsLine().contains("1 shadow"),
            "traits line: " + d.traitsLine());
        expect(d.rareLines().toString().contains("Shiny + XXL") && d.rareLines().toString().contains("Shiny + costume"),
            "rare combinations: " + d.rareLines());
        expect(d.describeEntry(0).contains("CP 1234") && d.describeEntry(0).contains("Family Candy: 120")
            && d.describeEntry(0).contains("Candy XL: 4"), "entry detail: " + d.describeEntry(0));
        expect(!d.describeEntry(3).contains("Family Candy"),
            "missing candy is omitted rather than invented: " + d.describeEntry(3));
        expect(d.shortLine(0).contains("shiny") && d.shortLine(0).contains("in Showcase"), "short line traits");
        equal(Arrays.asList(0), d.enteredIndices(), "entered indices");
        equal(Arrays.asList(0), d.xxlIndices(), "xxl indices");
        equal(Arrays.asList(2), d.xxsIndices(), "xxs indices");
        equal(Arrays.asList(0, 2), d.shinyIndices(), "shiny indices");
        equal(Arrays.asList(0), d.costumeIndices(), "costume indices");
        equal(Arrays.asList(0), d.backgroundIndices(), "background indices");
        equal(0, d.bestIvIndices().get(0).intValue(), "best IV index first");
        equal(0, d.bestShinyIndices().get(0).intValue(), "best shiny index first");
        equal(2, d.bestShinyIndices().size(), "best shiny per species");
        expect(d.candyFamilyLines(d.species()).toString().contains("Pikachu #25"), "candy lines include species");
        expect(d.describeEntry(0).contains("Form: PICHU") && d.describeEntry(0).contains("Costume: HAT")
            && d.describeEntry(0).contains("Background: STAR"), "form costume background detail");
        d.stale = true;
        CollectionGoals.Progress stale = CollectionGoals.evaluate(CollectionGoals.kanto(1L, "k"), d, 2L);
        expect(stale.note.contains("previous snapshot"), "stale progress label");
    }

    private static void searchAndSpecies() {
        List<PokemonDump.Entry> rows = new ArrayList<>();
        rows.add(plain(25, "Pikachu", 500, 10));
        rows.add(plain(1, "Bulbasaur", 400, 8));
        rows.add(new PokemonDump.Entry(4, "Charmander", false, 300, 20, 10, 10, 10,
            "EMBER", "FLAME", "", "Sparky", details("NONE", "NONE", "NONE", "NONE", false, false, true, 5, 0),
            Collections.emptyList()));
        CollectionData d = new CollectionData(rows, names(), 1L, false, "A");
        equal(1, d.filterEntryIndices("pika", false, false, false).size(), "name search");
        equal(1, d.filterEntryIndices("#4", false, false, false).size(), "dex hash search");
        equal(1, d.filterEntryIndices("4", false, false, false).size(), "dex number search");
        equal(1, d.filterEntryIndices("spark", false, false, false).size(), "nickname search");
        equal(1, d.filterEntryIndices("#3", false, false, false).size(), "entry number search");
        equal(0, d.filterEntryIndices("missingno", false, false, false).size(), "no match");
        equal(1, d.filterEntryIndices("", true, false, false).size(), "contest filter");
        equal(0, d.filterEntryIndices("", false, true, false).size(), "xxl filter");
        equal(1, d.entriesForSpecies(25).size(), "species entries lookup");
        equal(1, d.entriesForSpecies(4).size(), "species entries lookup second species");
        equal(0, d.entriesForSpecies(133).size(), "absent species has no entries");
        expect(d.describeEntry(2).contains("Sparky"), "nickname in detail");
    }

    private static void cleanupProtectionAndMissingFields() {
        List<PokemonDump.Entry> rows = new ArrayList<>();
        // Duplicate plain Eevee: keep better IV, review lower plain entry.
        rows.add(plain(133, "Eevee", 500, 10));
        rows.add(plain(133, "Eevee", 600, 12));
        // Duplicate Pikachu: shiny protected, plain is reviewable if a keep candidate exists.
        rows.add(entry(25, "Pikachu", 900, 15, 15, 15, false,
            details("NONE", "NONE", "NONE", "NONE", true, false, false, 0, 0), null));
        rows.add(plain(25, "Pikachu", 300, 5));
        // Bulbasaur: one incomplete entry and one plain -> incomplete protected; plain is keep, no review.
        rows.add(entry(1, "Bulbasaur", 100, 1, 1, 1, false,
            details("NONE", "NONE", "NONE", "NONE", false, false, false, 0, 0),
            Arrays.asList("shiny", "size")));
        rows.add(plain(1, "Bulbasaur", 700, 14));
        // Charmander: two protected entries -> no cleanup group.
        rows.add(entry(4, "Charmander", 800, 15, 15, 15, false,
            details("NONE", "NONE", "XXL", "NONE", false, false, false, 0, 0), null));
        rows.add(entry(4, "Charmander", 700, 12, 12, 12, false,
            details("NONE", "HAT", "NONE", "NONE", false, false, false, 0, 0), null));
        CollectionData d = new CollectionData(rows, names(), 1000L, false, "A");
        equal(1, d.incompleteCount(), "incomplete entry count");
        expect(d.describeEntry(4).contains("Missing from this game build"), "missing fields shown");
        Map<Integer, CollectionData.CleanupGroup> groups = new HashMap<>();
        for (CollectionData.CleanupGroup g : d.cleanupGroups()) groups.put(g.species.dex, g);
        expect(groups.containsKey(133), "Eevee duplicate group");
        equal(1, groups.get(133).keepIndex, "better Eevee is kept");
        equal(Arrays.asList(0), groups.get(133).reviewIndices, "worse plain Eevee is review only");
        expect(groups.containsKey(25), "Pikachu duplicate group");
        equal(2, groups.get(25).keepIndex, "shiny perfect Pikachu is kept");
        equal(Arrays.asList(3), groups.get(25).reviewIndices, "plain Pikachu review only, shiny protected");
        expect(!groups.containsKey(1), "incomplete entry is protected, so Bulbasaur has no review suggestion");
        expect(!groups.containsKey(4), "protected trait entries are not cleanup candidates");
        for (CollectionData.CleanupGroup g : groups.values()) {
            for (int i : g.reviewIndices) {
                PokemonDump.Entry e = d.entries.get(i);
                expect(!CollectionData.isShiny(e) && !CollectionData.isPerfect(e) && !CollectionData.isXXL(e)
                    && !CollectionData.isXXS(e) && !CollectionData.isCostume(e) && !CollectionData.isBackground(e),
                    "protected entry leaked into review list: " + i);
            }
        }
    }

    private static void goalsEvaluation() {
        List<PokemonDump.Entry> rows = new ArrayList<>();
        rows.add(entry(25, "Pikachu", 900, 15, 15, 15, false,
            details("NONE", "HAT", "XXL", "NONE", true, false, false, 120, 3), null)); // shundo + costume + xxl + shiny
        rows.add(entry(1, "Bulbasaur", 500, 15, 14, 13, false,
            details("ALOLA", "NONE", "NONE", "NONE", true, false, false, 50, 0), null)); // shiny, form
        rows.add(plain(4, "Charmander", 400, 9)); // no shiny, no form, no xxl, no costume
        CollectionData d = new CollectionData(rows, names(), 1L, false, "A");

        CollectionGoals.Goal kanto = CollectionGoals.kanto(100L, "k1");
        equal(151, kanto.targets.size(), "Kanto has 151 targets");
        equal(1, kanto.targets.get(0).intValue(), "Kanto starts at 1");
        equal(151, kanto.targets.get(150).intValue(), "Kanto ends at 151");
        CollectionGoals.Progress kp = CollectionGoals.evaluate(kanto, d, 200L);
        equal(2, kp.current, "Kanto shinies found 1 and 25");
        equal(151, kp.total, "Kanto total");
        equal(149, kp.missing.size(), "Kanto missing");
        expect(kp.line.contains("2 / 151") && !kp.complete(), "Kanto line: " + kp.line);

        CollectionGoals.Goal shundos = CollectionGoals.fromSnapshot(CollectionGoals.Type.MISSING_SHUNDOS, d, 100L, "s1");
        equal(2, shundos.targets.size(), "missing shundos targets are owned species without shundo");
        expect(shundos.targets.contains(1) && shundos.targets.contains(4) && !shundos.targets.contains(25),
            "shundo target list: " + shundos.targets);
        CollectionGoals.Progress sp = CollectionGoals.evaluate(shundos, d, 200L);
        equal(0, sp.current, "no targets have shundos");
        equal(2, sp.total, "shundo total");
        List<PokemonDump.Entry> rows2 = new ArrayList<>(rows);
        rows2.add(entry(1, "Bulbasaur", 910, 15, 15, 15, false,
            details("NONE", "NONE", "NONE", "NONE", true, false, false, 10, 0), null));
        CollectionData d2 = new CollectionData(rows2, names(), 2L, false, "A");
        equal(1, CollectionGoals.evaluate(shundos, d2, 300L).current, "shundo target complete after scan");
        CollectionGoals.Progress noData = CollectionGoals.evaluate(shundos, null, 300L);
        expect(noData.current == 0 && noData.line.contains("Read storage"), "goal without snapshot is unevaluated");

        CollectionGoals.Goal forms = CollectionGoals.selected(CollectionGoals.Type.REGIONAL_FORMS,
            Arrays.asList(1, 4), 100L, "f1");
        equal(1, CollectionGoals.evaluate(forms, d, 200L).current, "regional form present for Bulbasaur");
        CollectionGoals.Goal xxl = CollectionGoals.selected(CollectionGoals.Type.XXL_SPECIES,
            Arrays.asList(1, 25), 100L, "x1");
        equal(1, CollectionGoals.evaluate(xxl, d, 200L).current, "XXL present for Pikachu");
        CollectionGoals.Goal costume = CollectionGoals.selected(CollectionGoals.Type.COSTUME_VARIANTS,
            Arrays.asList(1, 25, 4), 100L, "c1");
        CollectionGoals.Progress cp = CollectionGoals.evaluate(costume, d, 200L);
        equal(1, cp.current, "costume present for Pikachu");
        expect(cp.line.contains("1 named costume"), "costume count line: " + cp.line);
        CollectionGoals.Goal selected = CollectionGoals.selected(CollectionGoals.Type.SELECTED_SPECIES,
            Arrays.asList(1, 4, 25, 133), 100L, "sel1");
        CollectionGoals.Progress sel = CollectionGoals.evaluate(selected, d, 200L);
        equal(3, sel.current, "selected species present");
        equal(Arrays.asList(133), sel.missing, "selected species absent");
        expect(sel.line.contains("2 shiny entries") && sel.line.contains("1 perfect entries"),
            "selected summary counts: " + sel.line);

        boolean threw = false;
        try { CollectionGoals.selected(CollectionGoals.Type.SELECTED_SPECIES, Collections.emptyList(), 1L, "x"); }
        catch (IllegalArgumentException expected) { threw = true; }
        expect(threw, "empty selected goal rejected");
        threw = false;
        try { CollectionGoals.fromSnapshot(CollectionGoals.Type.MISSING_SHUNDOS, d2, 1L, "full"); }
        catch (IllegalArgumentException expected) { threw = false; } // d2 still has Charmander missing
        // Build a snapshot where every owned species has a shundo.
        List<PokemonDump.Entry> allShundo = new ArrayList<>();
        allShundo.add(entry(25, "Pikachu", 900, 15, 15, 15, false,
            details("NONE", "NONE", "NONE", "NONE", true, false, false, 0, 0), null));
        CollectionData d3 = new CollectionData(allShundo, names(), 1L, false, "A");
        threw = false;
        try { CollectionGoals.fromSnapshot(CollectionGoals.Type.MISSING_SHUNDOS, d3, 1L, "done"); }
        catch (IllegalArgumentException expected) { threw = true; }
        expect(threw, "no missing shundos target rejected");
    }

    private static void goalsPersistenceAndProposal() {
        List<PokemonDump.Entry> rows = new ArrayList<>();
        rows.add(entry(25, "Pikachu", 900, 15, 15, 15, false,
            details("NONE", "HAT", "XXL", "NONE", true, false, false, 120, 3), null));
        rows.add(plain(4, "Charmander", 400, 9));
        rows.add(plain(133, "Eevee", 300, 8));
        CollectionData d = new CollectionData(rows, names(), 1L, false, "A");

        CollectionGoals.Goal g1 = CollectionGoals.kanto(100L, "a");
        CollectionGoals.Goal g2 = CollectionGoals.selected(CollectionGoals.Type.COSTUME_VARIANTS,
            Arrays.asList(25, 4, 4, 0, -1, 99999), 200L, "b");
        equal(Arrays.asList(4, 25), g2.targets, "targets deduped sorted filtered");
        String encoded = CollectionGoals.encode(Arrays.asList(g1, g2));
        List<CollectionGoals.Goal> parsed = CollectionGoals.parse(encoded + "\nmalformed\n|||\nbad|TYPE|1|25\n");
        equal(2, parsed.size(), "round trip ignores malformed lines");
        equal(CollectionGoals.Type.KANTO_SHINY, parsed.get(0).type, "round trip type 1");
        equal(151, parsed.get(0).targets.size(), "round trip Kanto expanded");
        equal(Arrays.asList(4, 25), parsed.get(1).targets, "round trip targets");
        equal(200L, parsed.get(1).createdAt, "round trip createdAt");
        equal(0, CollectionGoals.parse(null).size(), "null parse empty");
        equal(Arrays.asList(25, 4), CollectionGoals.parseIds("25, 4,x,0,99999"), "parseIds validation");
        equal("25,4,133", CollectionGoals.normalizeTargets("25,4,25,bad,133"), "normalize targets");

        int merged = CollectionGoals.mergePrefill(Hunt.SHINY | Hunt.PERFECT, Hunt.DUST | Hunt.ZERO | Hunt.ACTIVE);
        expect((merged & Hunt.SHINY) != 0 && (merged & Hunt.PERFECT) != 0 && (merged & Hunt.DUST) != 0,
            "prefill keeps existing compatible rules: " + merged);
        expect((merged & Hunt.ZERO) == 0, "prefill perfect clears conflicting zero: " + merged);
        merged = CollectionGoals.mergePrefill(Hunt.MISSING, Hunt.UPGRADE | Hunt.DUST);
        expect((merged & Hunt.UPGRADE) == 0 && (merged & Hunt.DUST) != 0 && (merged & Hunt.MISSING) != 0,
            "prefill MISSING clears conflicting upgrade, keeps dust");
        merged = CollectionGoals.mergePrefill(Hunt.COSTUME, Hunt.ALERT);
        expect((merged & Hunt.ALERT) != 0 && (merged & Hunt.COSTUME) != 0, "prefill keeps alert");

        CollectionGoals.Proposal kp = CollectionGoals.proposal(g1, d, Hunt.DUST);
        expect(kp.supported, "Kanto proposal supported");
        expect((kp.mask & Hunt.SHINY) != 0 && (kp.mask & Hunt.DUST) != 0 && kp.focus, "Kanto proposal mask/focus");
        Set<Integer> kantoTargets = new HashSet<>(CollectionGoals.parseIds(kp.targets));
        expect(kantoTargets.size() == 150 && kantoTargets.contains(1) && kantoTargets.contains(4)
            && kantoTargets.contains(133) && !kantoTargets.contains(25),
            "Kanto proposal targets only missing shiny species: " + kp.targets);
        String ktext = CollectionGoals.proposalText(g1, kp, d, Hunt.DUST);
        expect(ktext.contains("Kanto shiny") && ktext.contains("Apply") && ktext.contains("Cancel leaves"), "proposal text");
        expect(ktext.contains("walking or teleporting"), "proposal text honest about Smart Hunt");
        expect(!CollectionGoals.proposal(g1, d, 0).notes.toString().contains("null"), "notes no null");

        CollectionGoals.Goal shundos = CollectionGoals.fromSnapshot(CollectionGoals.Type.MISSING_SHUNDOS, d, 100L, "s");
        CollectionGoals.Proposal sp = CollectionGoals.proposal(shundos, d, Hunt.ZERO | Hunt.DUST);
        expect(sp.supported && (sp.mask & Hunt.SHINY) != 0 && (sp.mask & Hunt.PERFECT) != 0 && (sp.mask & Hunt.SKIP_SHUNDO) != 0, "shundo proposal flags");
        expect((sp.mask & Hunt.ZERO) == 0 && (sp.mask & Hunt.DUST) != 0, "shundo proposal conflicts resolved");
        expect(sp.targets.equals("4,133"), "shundo proposal targets: " + sp.targets);

        CollectionGoals.Goal costume = CollectionGoals.selected(CollectionGoals.Type.COSTUME_VARIANTS,
            Arrays.asList(4, 133), 100L, "c");
        CollectionGoals.Proposal cp = CollectionGoals.proposal(costume, d, 0);
        expect(cp.supported && (cp.mask & Hunt.COSTUME) != 0 && cp.targets.equals("4,133"), "costume proposal");
        CollectionGoals.Goal selected = CollectionGoals.selected(CollectionGoals.Type.SELECTED_SPECIES,
            Arrays.asList(1, 25), 100L, "sel");
        CollectionGoals.Proposal selp = CollectionGoals.proposal(selected, d, Hunt.UPGRADE);
        expect(selp.supported && (selp.mask & Hunt.MISSING) != 0 && (selp.mask & Hunt.UPGRADE) == 0,
            "selected proposal");
        equal("1", selp.targets, "selected proposal targets absent only");
        CollectionGoals.Goal presentOnly = CollectionGoals.selected(CollectionGoals.Type.SELECTED_SPECIES,
            Collections.singletonList(25), 100L, "present");
        expect(!CollectionGoals.proposal(presentOnly, d, 0).supported, "present-only selected unsupported");
        CollectionGoals.Goal regional = CollectionGoals.selected(CollectionGoals.Type.REGIONAL_FORMS,
            Arrays.asList(4, 133), 100L, "r");
        expect(!CollectionGoals.proposal(regional, d, 0).supported, "regional form unsupported by Smart Hunt");
        CollectionGoals.Goal xxl = CollectionGoals.selected(CollectionGoals.Type.XXL_SPECIES,
            Arrays.asList(4), 100L, "x");
        expect(!CollectionGoals.proposal(xxl, d, 0).supported, "XXL unsupported by Smart Hunt");
        CollectionData stale = new CollectionData(rows, names(), 1L, true, "A");
        expect(!CollectionGoals.proposal(g1, stale, 0).supported, "stale snapshot blocks proposal");
        expect(!CollectionGoals.proposal(g1, null, 0).supported, "missing snapshot blocks proposal");
        CollectionGoals.Proposal allShiny = CollectionGoals.proposal(
            CollectionGoals.selected(CollectionGoals.Type.SELECTED_SPECIES, Collections.singletonList(25), 1L, "z"), d, 0);
        expect(!allShiny.supported, "all present selected unsupported");
    }

    private static void medalsParseAndProgress() throws Exception {
        String json = "{"
            + "\"schema\":1,\"source\":\"https://example.test/medals\",\"fetched\":\"2026-12-29\",\"sourceCaveat\":\"test caveat\","
            + "\"medals\":["
            + "{\"id\":\"collector\",\"name\":\"Collector\",\"section\":\"Standard medals\",\"task\":\"Catch ___ Pokémon.\","
            + "\"requirement\":\"Catch 30 / 500 / 2,000 / 50,000.\",\"tiers\":[30,500,2000,50000],\"metric\":\"caught\","
            + "\"qualification\":\"Catch 30 / 500 / 2,000 / 50,000.\",\"availableFields\":[\"lifetime caught\"],\"exactProgress\":true,"
            + "\"support\":\"EXACT\",\"missingDependencies\":[],\"confidence\":\"high\",\"evidenceLevel\":\"test\",\"evidence\":\"test evidence\","
            + "\"notes\":\"\",\"source\":\"https://example.test/medals\"},"
            + "{\"id\":\"jogger\",\"name\":\"Jogger\",\"section\":\"Standard medals\",\"task\":\"Walk ___ km.\","
            + "\"requirement\":\"Walk 10 / 100 / 1,000 / 10,000 km.\",\"tiers\":[10,100,1000,10000],\"metric\":\"km\","
            + "\"qualification\":\"Walk 10 / 100 / 1,000 / 10,000 km.\",\"availableFields\":[\"lifetime km\"],\"exactProgress\":true,"
            + "\"support\":\"EXACT\",\"missingDependencies\":[],\"confidence\":\"medium\",\"evidenceLevel\":\"test\",\"evidence\":\"test evidence\","
            + "\"notes\":\"rounded\",\"source\":\"https://example.test/medals\"},"
            + "{\"id\":\"ace\",\"name\":\"Ace Trainer\",\"section\":\"Standard medals\",\"task\":\"Train ___ times.\","
            + "\"requirement\":\"Train 10 / 100 / 1,000 / unknown times.\",\"tiers\":[10,100,1000,null],\"metric\":\"unavailable\","
            + "\"qualification\":\"Train.\",\"availableFields\":[],\"exactProgress\":false,"
            + "\"support\":\"UNAVAILABLE\",\"missingDependencies\":[\"training counter\"],\"confidence\":\"low\",\"evidenceLevel\":\"test\","
            + "\"evidence\":\"test evidence\",\"notes\":\"blank tier\",\"source\":\"https://example.test/medals\"},"
            + "{\"id\":\"jumbo\",\"name\":\"Jumbo\",\"section\":\"Special medals\",\"task\":\"Catch ___ XXL.\","
            + "\"requirement\":\"Catch 3 / 50 / 300 / 1,000 XXL.\",\"tiers\":[3,50,300,1000],\"metric\":\"storage_xxl\","
            + "\"qualification\":\"Catch 3 / 50 / 300 / 1,000 XXL.\",\"availableFields\":[\"storage XXL count\"],\"exactProgress\":false,"
            + "\"support\":\"PARTIAL\",\"missingDependencies\":[\"lifetime counter\"],\"confidence\":\"high\",\"evidenceLevel\":\"test\","
            + "\"evidence\":\"test evidence\",\"notes\":\"\",\"source\":\"https://example.test/medals\"},"
            + "{\"id\":\"mystery\",\"name\":\"Mystery\",\"section\":\"Other medals\",\"task\":\"Do ___.\","
            + "\"requirement\":\"Do 1 / 2 / 3 / 4.\",\"tiers\":[1,2,3,4],\"metric\":\"unknown_metric\",\"qualification\":\"Do it.\","
            + "\"availableFields\":[\"none\"],\"exactProgress\":true,\"support\":\"EXACT\",\"missingDependencies\":[],\"confidence\":\"low\","
            + "\"evidenceLevel\":\"test\",\"evidence\":\"test evidence\",\"notes\":\"\",\"source\":\"https://example.test/medals\"}"
            + "]}";
        MedalCatalog catalog = MedalCatalog.parse(json);
        equal(5, catalog.medals.size(), "parsed medal count");
        equal(3, catalog.exactCount(), "exact count parse");
        equal(1, catalog.partialCount(), "partial count parse");
        equal(1, catalog.unavailableCount(), "unavailable count parse (mystery has EXACT support though unknown metric)");
        equal("https://example.test/medals", catalog.source, "source root");
        equal("test caveat", catalog.sourceCaveat, "caveat");
        equal(Arrays.asList("Standard medals", "Special medals", "Other medals"), catalog.sections(), "sections order");
        equal(3, catalog.inSection("Standard medals").size(), "section entries");
        MedalCatalog.Medal ace = catalog.medals.get(2);
        equal(Integer.valueOf(-1), Integer.valueOf(ace.tiers[3]), "null tier becomes -1");
        expect(ace.unavailable(), "ACE unavailable");
        equal("10 / 100 / 1,000 / —", MedalCatalog.tiersText(ace), "tiers text shows unknown/dash");
        equal("30 / 500 / 2,000 / 50,000", MedalCatalog.tiersText(catalog.medals.get(0)), "tiers text grouped");
        expect(MedalCatalog.grouped(50000).equals("50,000"), "grouped number");
        equal("1,234.5", MedalCatalog.format(1234.5), "fraction format");
        equal("1,234", MedalCatalog.format(1234.0), "integer format");
        equal("—", MedalCatalog.format(Double.NaN), "NaN format");

        MedalCatalog.Medal collector = catalog.medals.get(0);
        MedalCatalog.Progress missingReading = catalog.progress(collector, null, false, Double.NaN, Double.NaN, Double.NaN, Double.NaN);
        expect(missingReading.exact && Double.isNaN(missingReading.value) && missingReading.status.contains("not available yet"),
            "missing reading state: " + missingReading.status);
        MedalCatalog.Progress missingCounter = catalog.progress(collector, null, true, Double.NaN, 10, 20, 30);
        expect(Double.isNaN(missingCounter.value) && missingCounter.status.contains("not available yet"),
            "missing counter state: " + missingCounter.status);
        MedalCatalog.Progress p = catalog.progress(collector, null, true, 750, 0, 0, 0);
        expect(p.status.contains("Exact lifetime: 750 / 50,000") && p.status.contains("2 of 4 listed tiers reached")
            && p.status.contains("next Gold at 2,000"), "exact progress: " + p.status);
        expect(p.detail.contains("high confidence") && p.detail.contains("test"), "exact detail: " + p.detail);
        MedalCatalog.Progress bronze = catalog.progress(collector, null, true, 30, 0, 0, 0);
        expect(bronze.status.contains("1 of 4") && bronze.status.contains("next Silver at 500"), "bronze state: " + bronze.status);
        MedalCatalog.Progress top = catalog.progress(collector, null, true, 50000, 0, 0, 0);
        expect(top.status.contains("4 of 4 listed tiers reached") && top.status.contains("top listed tier reached"),
            "top state: " + top.status);
        MedalCatalog.Progress jog = catalog.progress(catalog.medals.get(1), null, true, 0, 1234.5, 0, 0);
        expect(jog.status.contains("1,234.5 / 10,000") && jog.status.contains("3 of 4"), "km fractional state: " + jog.status);
        MedalCatalog.Progress zero = catalog.progress(collector, null, true, 0, 0, 0, 0);
        expect(zero.status.contains("0 of 4") && zero.status.contains("next Bronze at 30"), "zero state: " + zero.status);
        MedalCatalog.Progress negative = catalog.progress(collector, null, true, -5, 0, 0, 0);
        expect(negative.status.contains("Exact lifetime: -5 "), "negative reading is shown honestly, not clamped: " + negative.status);

        MedalCatalog.Medal jumbo = catalog.medals.get(3);
        MedalCatalog.Progress noStorage = catalog.progress(jumbo, null, true, 0, 0, 0, 0);
        expect(!noStorage.exact && Double.isNaN(noStorage.value) && noStorage.status.contains("Partial storage count unavailable"),
            "partial unavailable state: " + noStorage.status);
        CollectionData oneXxl = new CollectionData(Arrays.asList(
            entry(25, "Pikachu", 900, 15, 15, 15, false,
                details("NONE", "NONE", "XXL", "NONE", false, false, false, 0, 0), null)), names(), 1L, false, "A");
        MedalCatalog.Progress partial = catalog.progress(jumbo, oneXxl, true, 0, 0, 0, 0);
        expect(!partial.exact && partial.value == 1.0 && partial.status.contains("Partial storage count: 1 XXL")
            && partial.status.contains("not") && !partial.status.contains("tier reached"), "partial state: " + partial.status);
        oneXxl.stale = true;
        MedalCatalog.Progress partialStale = catalog.progress(jumbo, oneXxl, true, 0, 0, 0, 0);
        expect(partialStale.status.contains("previous snapshot"), "stale partial label: " + partialStale.status);

        MedalCatalog.Progress unavailable = catalog.progress(ace, null, true, 0, 0, 0, 0);
        expect(unavailable.status.startsWith("Unavailable:") && unavailable.status.contains("training counter")
            && unavailable.status.contains("not estimated"), "unavailable state: " + unavailable.status);
        expect(unavailable.detail.contains("Missing dependency") && unavailable.detail.contains("blank tier"),
            "unavailable detail: " + unavailable.detail);
        MedalCatalog.Progress unknownMetric = catalog.progress(catalog.medals.get(4), null, true, 10, 10, 10, 10);
        expect(Double.isNaN(unknownMetric.value) && unknownMetric.status.contains("not available yet"),
            "unknown exact metric does not fabricate: " + unknownMetric.status);

        MedalCatalog empty = MedalCatalog.parse("{\"medals\":[]}");
        equal(0, empty.medals.size(), "empty catalog");
        equal("https://bulbapedia.bulbagarden.net/wiki/Medal_(GO)", empty.source, "default source");
        boolean parseFailed = false;
        try { MedalCatalog.parse("not json"); } catch (Exception expected) { parseFailed = true; }
        expect(parseFailed, "invalid JSON rejected");
    }

    private static void stressFiftyThousand() {
        long started = System.nanoTime();
        Map<Integer, String> names = new HashMap<>();
        List<PokemonDump.Entry> rows = new ArrayList<>(50000);
        for (int i = 0; i < 50000; i++) {
            int dex = (i % 100) + 1;
            String name = names.get(dex);
            if (name == null) { name = "Species" + dex; names.put(dex, name); }
            int iv = 1 + (i % 15);
            boolean shiny = i % 97 == 0;
            String size = i % 113 == 0 ? "XXL" : i % 127 == 0 ? "XXS" : "NONE";
            Object[] d = details("NONE", "NONE", size, "NONE", shiny, false, false, i % 300, i % 50);
            rows.add(new PokemonDump.Entry(dex, name, i % 101 == 0, 100 + (i % 2000), 40,
                iv, Math.max(0, iv - (i % 3)), Math.max(0, iv - (i % 4)), "FAST", "CHARGED", "", "",
                d, Collections.emptyList()));
        }
        CollectionData data = new CollectionData(rows, names, 1234L, false, "A");
        equal(50000, data.total(), "stress total");
        equal(100, data.speciesCount(), "stress species");
        expect(data.cleanupGroups().size() == 100, "stress cleanup groups");
        expect(data.bestIvIndices().size() == 100, "stress best IV list");
        expect(data.bestShinyIndices().size() > 0, "stress best shiny list");
        expect(data.filterEntryIndices("Species25", false, false, false).size() > 300, "stress search");
        expect(data.enteredIndices().isEmpty(), "stress contest");
        expect(data.rareLines() != null && data.candyFamilyLines(data.species()).size() == 100, "stress trait lists");
        long ms = (System.nanoTime() - started) / 1_000_000L;
        expect(ms < 15000, "50k stress took too long: " + ms + " ms");
        System.out.println("50k stress passed in " + ms + " ms");
    }
}
