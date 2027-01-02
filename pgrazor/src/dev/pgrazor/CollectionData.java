package dev.pgrazor;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Read-only collection intelligence computed from a validated storage snapshot.
 * No Android calls and no transfer actions: every row here is derived only from fields the
 * native dump actually supplied. Unknown or missing fields are left unknown.
 */
final class CollectionData {
    static final int D_ID = 0, D_SHINY = 1, D_LUCKY = 2, D_PURIFIED = 3, D_FORM = 4,
        D_COSTUME = 5, D_GENDER = 6, D_SIZE = 7, D_CAUGHT = 8, D_TRADED = 9,
        D_FAVORITE = 10, D_DEPLOYED = 11, D_MAX = 12, D_BACKGROUND = 13, D_TAGS = 14,
        D_ORIGINS = 15, D_CONTEST = 16, D_STRONG = 17, D_CANDY = 18, D_CANDY_XL = 19;

    static final class Species {
        final int dex, count, shinyCount, perfectCount, xxlCount, xxsCount, costumeCount, backgroundCount;
        final int bestIv, bestCp, bestIndex;
        final String name;
        final boolean hasShiny, hasShundo, hasXXL, hasXXS, hasCostume, hasAlternateForm;
        final Set<String> forms, costumes;
        final List<Integer> indices;
        Species(int dex, String name, List<Integer> indices, CollectionData d) {
            this.dex = dex; this.name = name; this.indices = Collections.unmodifiableList(new ArrayList<>(indices));
            int best = -1, cp = -1, bestAt = -1, shiny = 0, perfect = 0, xxl = 0, xxs = 0, costume = 0, background = 0;
            boolean shundo = false, alt = false;
            Set<String> namedForms = new TreeSet<>(), namedCostumes = new TreeSet<>();
            for (int i : indices) {
                PokemonDump.Entry e = d.entries.get(i);
                int iv = ivSum(e);
                if (iv > best || (iv == best && e.cp > cp)) { best = iv; cp = e.cp; bestAt = i; }
                boolean s = isShiny(e);
                if (s) shiny++;
                if (isPerfect(e)) { perfect++; if (s) shundo = true; }
                if (isXXL(e)) xxl++;
                if (isXXS(e)) xxs++;
                if (isCostume(e)) { costume++; String c = costumeName(e); if (!c.isEmpty()) namedCostumes.add(c); }
                if (isBackground(e)) background++;
                String form = formName(e);
                if (!form.isEmpty()) { alt = true; namedForms.add(form); }
            }
            this.count = indices.size(); this.bestIv = Math.max(best, 0); this.bestCp = Math.max(cp, 0);
            this.bestIndex = bestAt; this.shinyCount = shiny; this.perfectCount = perfect;
            this.xxlCount = xxl; this.xxsCount = xxs; this.costumeCount = costume; this.backgroundCount = background;
            this.hasShiny = shiny > 0; this.hasShundo = shundo; this.hasXXL = xxl > 0; this.hasXXS = xxs > 0;
            this.hasCostume = costume > 0; this.hasAlternateForm = alt;
            this.forms = Collections.unmodifiableSet(namedForms); this.costumes = Collections.unmodifiableSet(namedCostumes);
        }
    }

    static final class CleanupGroup {
        final Species species;
        final int keepIndex;
        final List<Integer> reviewIndices;
        CleanupGroup(Species species, int keepIndex, List<Integer> reviewIndices) {
            this.species = species; this.keepIndex = keepIndex;
            this.reviewIndices = Collections.unmodifiableList(new ArrayList<>(reviewIndices));
        }
    }

    final List<PokemonDump.Entry> entries;
    final Map<Integer, String> names;
    final long capturedAt;
    volatile boolean stale;
    final String profile;
    private final Map<Integer, Species> byDex = new TreeMap<>();
    private final List<Species> speciesList;
    private final int shinyCount, perfectCount, xxlCount, xxsCount, costumeCount, backgroundCount,
        shadowCount, luckyCount, contestCount, strongCount, favoriteCount, deployedCount, incompleteCount;
    private final int bestIv;

    CollectionData(List<PokemonDump.Entry> entries, Map<Integer, String> names, long capturedAt,
                   boolean stale, String profile) {
        this.entries = Collections.unmodifiableList(new ArrayList<>(entries));
        Map<Integer, String> copy = new TreeMap<>();
        if (names != null) copy.putAll(names);
        this.names = Collections.unmodifiableMap(copy);
        this.capturedAt = capturedAt; this.stale = stale; this.profile = profile == null ? "" : profile;
        Map<Integer, List<Integer>> grouped = new TreeMap<>();
        int shiny = 0, perfect = 0, xxl = 0, xxs = 0, costume = 0, background = 0, shadow = 0,
            lucky = 0, contest = 0, strong = 0, favorite = 0, deployed = 0, incomplete = 0, top = 0;
        for (int i = 0; i < this.entries.size(); i++) {
            PokemonDump.Entry e = this.entries.get(i);
            grouped.computeIfAbsent(e.dex, k -> new ArrayList<>()).add(i);
            if (isShiny(e)) shiny++;
            if (isPerfect(e)) perfect++;
            if (isXXL(e)) xxl++;
            if (isXXS(e)) xxs++;
            if (isCostume(e)) costume++;
            if (isBackground(e)) background++;
            if (e.shadow) shadow++;
            if (bool(e, D_LUCKY)) lucky++;
            if (bool(e, D_CONTEST)) contest++;
            if (bool(e, D_STRONG)) strong++;
            if (bool(e, D_FAVORITE)) favorite++;
            if (bool(e, D_DEPLOYED)) deployed++;
            if (e.missing != null && !e.missing.isEmpty()) incomplete++;
            top = Math.max(top, ivSum(e));
        }
        this.shinyCount = shiny; this.perfectCount = perfect; this.xxlCount = xxl; this.xxsCount = xxs;
        this.costumeCount = costume; this.backgroundCount = background; this.shadowCount = shadow;
        this.luckyCount = lucky; this.contestCount = contest; this.strongCount = strong;
        this.favoriteCount = favorite; this.deployedCount = deployed; this.incompleteCount = incomplete;
        this.bestIv = top;
        for (Map.Entry<Integer, List<Integer>> group : grouped.entrySet()) {
            String name = nameFor(group.getKey(), group.getValue());
            byDex.put(group.getKey(), new Species(group.getKey(), name, group.getValue(), this));
        }
        this.speciesList = Collections.unmodifiableList(new ArrayList<>(byDex.values()));
    }

    private String nameFor(int dex, List<Integer> indices) {
        String n = names.get(dex);
        if (n != null && !n.isEmpty()) return n;
        for (int i : indices) {
            PokemonDump.Entry e = entries.get(i);
            if (e.name != null && !e.name.isEmpty() && !e.name.equals("#" + dex)) return e.name;
        }
        return "#" + dex;
    }

    int total() { return entries.size(); }
    int speciesCount() { return byDex.size(); }
    int shinyCount() { return shinyCount; }
    int perfectCount() { return perfectCount; }
    int xxlCount() { return xxlCount; }
    int xxsCount() { return xxsCount; }
    int costumeCount() { return costumeCount; }
    int backgroundCount() { return backgroundCount; }
    int shadowCount() { return shadowCount; }
    int luckyCount() { return luckyCount; }
    int contestCount() { return contestCount; }
    int strongCount() { return strongCount; }
    int favoriteCount() { return favoriteCount; }
    int deployedCount() { return deployedCount; }
    int incompleteCount() { return incompleteCount; }
    int bestIv() { return bestIv; }
    boolean isEmpty() { return entries.isEmpty(); }

    List<Species> species() { return speciesList; }
    Species species(int dex) { return byDex.get(dex); }
    String name(int dex) {
        Species s = byDex.get(dex);
        if (s != null) return s.name;
        String n = names.get(dex);
        return n == null || n.isEmpty() ? "#" + dex : n;
    }
    boolean owned(int dex) { Species s = byDex.get(dex); return s != null && s.count > 0; }
    boolean hasShiny(int dex) { Species s = byDex.get(dex); return s != null && s.hasShiny; }
    boolean hasPerfect(int dex) { Species s = byDex.get(dex); return s != null && s.perfectCount > 0; }
    boolean hasShundo(int dex) { Species s = byDex.get(dex); return s != null && s.hasShundo; }
    boolean hasXXL(int dex) { Species s = byDex.get(dex); return s != null && s.hasXXL; }
    boolean hasXXS(int dex) { Species s = byDex.get(dex); return s != null && s.hasXXS; }
    boolean hasCostume(int dex) { Species s = byDex.get(dex); return s != null && s.hasCostume; }
    boolean hasAlternateForm(int dex) { Species s = byDex.get(dex); return s != null && s.hasAlternateForm; }
    int count(int dex) { Species s = byDex.get(dex); return s == null ? 0 : s.count; }
    int shinyCount(int dex) { Species s = byDex.get(dex); return s == null ? 0 : s.shinyCount; }
    int perfectCount(int dex) { Species s = byDex.get(dex); return s == null ? 0 : s.perfectCount; }
    Set<String> costumes(int dex) { Species s = byDex.get(dex); return s == null ? Collections.emptySet() : s.costumes; }
    Set<String> alternateForms(int dex) { Species s = byDex.get(dex); return s == null ? Collections.emptySet() : s.forms; }

    List<Integer> missingShundosTargets() {
        List<Integer> out = new ArrayList<>();
        for (Species s : speciesList) if (!s.hasShundo) out.add(s.dex);
        return out;
    }
    int showcaseSpecies(String search) {
        String q = search.trim();
        if (q.isEmpty() || q.startsWith("#")) return 0;
        int match = 0;
        for (Map.Entry<Integer, String> row : names.entrySet()) {
            int dex = row.getKey();
            if (!q.equals(String.valueOf(dex)) && !q.equalsIgnoreCase(row.getValue())) continue;
            if (match != 0 && match != dex) return 0;
            match = dex;
        }
        return match;
    }

    enum Candidate { PRESENT, UNKNOWN, ABSENT }

    private static Candidate showcaseCandidate(PokemonDump.Entry e, boolean large) {
        if (bool(e, D_CONTEST) || bool(e, D_DEPLOYED)) return Candidate.ABSENT;
        String size = text(e, D_SIZE);
        if (size.isEmpty() || size.equalsIgnoreCase("UNSET")) return Candidate.UNKNOWN;
        if (!(large ? isXXL(e) : isXXS(e))) return Candidate.ABSENT;
        if (e.details.length <= D_CONTEST || !Boolean.FALSE.equals(e.details[D_CONTEST])
                || !Boolean.FALSE.equals(e.details[D_DEPLOYED])) return Candidate.UNKNOWN;
        return Candidate.PRESENT;
    }

    Candidate showcaseCandidate(int dex, boolean large) {
        Species group = byDex.get(dex);
        Candidate result = Candidate.ABSENT;
        if (group != null) for (int index : group.indices) {
            Candidate state = showcaseCandidate(entries.get(index), large);
            if (state == Candidate.PRESENT) return state;
            if (state == Candidate.UNKNOWN) result = state;
        }
        return result;
    }

    java.util.BitSet showcaseTargets(boolean large, int maxDex) {
        java.util.BitSet targets = new java.util.BitSet();
        for (PokemonDump.Entry e : entries)
            if (e.dex > 0 && e.dex <= maxDex && bool(e, D_CONTEST)) targets.set(e.dex);
        for (int dex = targets.nextSetBit(1); dex >= 0; dex = targets.nextSetBit(dex + 1))
            if (showcaseCandidate(dex, large) != Candidate.ABSENT) targets.clear(dex);
        return targets;
    }

    List<Integer> showcaseIndices(boolean large) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            PokemonDump.Entry e = entries.get(i);
            if ((large ? isXXL(e) : isXXS(e)) && showcaseCandidate(e, large) == Candidate.PRESENT) out.add(i);
        }
        return out;
    }

    List<Integer> enteredIndices() {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) if (bool(entries.get(i), D_CONTEST)) out.add(i);
        return out;
    }
    List<Integer> xxlIndices() {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) if (isXXL(entries.get(i))) out.add(i);
        return out;
    }
    List<Integer> xxsIndices() {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) if (isXXS(entries.get(i))) out.add(i);
        return out;
    }
    List<Integer> shinyIndices() {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) if (isShiny(entries.get(i))) out.add(i);
        return out;
    }
    List<Integer> costumeIndices() {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) if (isCostume(entries.get(i))) out.add(i);
        return out;
    }
    List<Integer> backgroundIndices() {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) if (isBackground(entries.get(i))) out.add(i);
        return out;
    }
    /** Best-IV specimen per species, highest IV sum first. */
    List<Integer> bestIvIndices() {
        List<Species> copy = new ArrayList<>(speciesList);
        Collections.sort(copy, (a, b) -> {
            int byIv = Integer.compare(b.bestIv, a.bestIv);
            if (byIv != 0) return byIv;
            int byCp = Integer.compare(b.bestCp, a.bestCp);
            return byCp != 0 ? byCp : Integer.compare(a.dex, b.dex);
        });
        List<Integer> out = new ArrayList<>();
        for (Species s : copy) if (s.bestIndex >= 0) out.add(s.bestIndex);
        return out;
    }
    /** Best shiny specimen per species, highest IV sum first. */
    List<Integer> bestShinyIndices() {
        List<Integer> out = new ArrayList<>();
        for (Species s : speciesList) {
            int best = -1, bestIv = -1, bestCp = -1;
            for (int i : s.indices) {
                PokemonDump.Entry e = entries.get(i);
                if (!isShiny(e)) continue;
                int iv = ivSum(e);
                if (iv > bestIv || (iv == bestIv && e.cp > bestCp)) { best = i; bestIv = iv; bestCp = e.cp; }
            }
            if (best >= 0) out.add(best);
        }
        Collections.sort(out, (a, b) -> {
            PokemonDump.Entry ea = entries.get(a), eb = entries.get(b);
            int byIv = Integer.compare(ivSum(eb), ivSum(ea));
            if (byIv != 0) return byIv;
            int byCp = Integer.compare(eb.cp, ea.cp);
            return byCp != 0 ? byCp : Integer.compare(ea.dex, eb.dex);
        });
        return out;
    }
    List<Integer> entriesForSpecies(int dex) {
        Species s = byDex.get(dex);
        return s == null ? Collections.emptyList() : s.indices;
    }

    List<Integer> filterEntryIndices(String query, boolean enteredOnly, boolean xxlOnly, boolean xxsOnly) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            PokemonDump.Entry e = entries.get(i);
            if (enteredOnly && !bool(e, D_CONTEST)) continue;
            if (xxlOnly && !isXXL(e)) continue;
            if (xxsOnly && !isXXS(e)) continue;
            if (!q.isEmpty()) {
                String name = name(e.dex).toLowerCase(Locale.ROOT);
                boolean hit = name.contains(q) || String.valueOf(e.dex).equals(q) || ("#" + e.dex).equals(q)
                    || ("#" + (i + 1)).equals(q) || (e.nickname != null && e.nickname.toLowerCase(Locale.ROOT).contains(q));
                if (!hit) continue;
            }
            out.add(i);
        }
        return out;
    }

    String healthLine() {
        int duplicateSpecies = 0, extra = 0;
        for (Species s : speciesList) if (s.count > 1) { duplicateSpecies++; extra += s.count - 1; }
        return entries.size() + " stored · " + byDex.size() + " species · " + shinyCount + " shiny · "
            + perfectCount + " perfect · " + xxlCount + " XXL · " + xxsCount + " XXS\n"
            + duplicateSpecies + " species with duplicates (" + extra + " extra entries) · "
            + costumeCount + " costume · " + backgroundCount + " background · " + shadowCount + " shadow";
    }

    String traitsLine() {
        return luckyCount + " lucky · " + shadowCount + " shadow · " + contestCount + " in Showcases · "
            + strongCount + " strong · " + favoriteCount + " favorite · " + deployedCount + " deployed"
            + (incompleteCount > 0 ? " · " + incompleteCount + " entries with fields this game build did not supply" : "");
    }

    /** Read-only cleanup considerations. Protected traits are never listed; nothing here transfers or mutates. */
    List<CleanupGroup> cleanupGroups() {
        List<CleanupGroup> out = new ArrayList<>();
        for (Species s : speciesList) {
            if (s.count < 2) continue;
            int keep = -1, keepScore = Integer.MIN_VALUE;
            for (int i : s.indices) {
                int score = keepScore(entries.get(i));
                if (score > keepScore || (score == keepScore && (keep < 0 || i < keep))) { keepScore = score; keep = i; }
            }
            List<Integer> review = new ArrayList<>();
            for (int i : s.indices) {
                if (i == keep) continue;
                if (!protectedEntry(entries.get(i))) review.add(i);
            }
            if (!review.isEmpty()) out.add(new CleanupGroup(s, keep, review));
        }
        return out;
    }

    private static boolean protectedEntry(PokemonDump.Entry e) {
        if (e.missing != null && !e.missing.isEmpty()) return true;
        return isShiny(e) || isPerfect(e) || isXXL(e) || isXXS(e) || isCostume(e) || isBackground(e)
            || e.shadow || bool(e, D_LUCKY) || bool(e, D_STRONG) || bool(e, D_CONTEST)
            || bool(e, D_FAVORITE) || bool(e, D_DEPLOYED) || meaningful(text(e, D_MAX));
    }
    private static int keepScore(PokemonDump.Entry e) {
        int score = ivSum(e) * 10 + e.cp / 100;
        if (isShiny(e)) score += 100000;
        if (isPerfect(e)) score += 30000;
        if (isXXL(e)) score += 15000;
        if (isXXS(e)) score += 8000;
        if (isCostume(e)) score += 12000;
        if (isBackground(e)) score += 12000;
        if (e.shadow) score += 8000;
        if (bool(e, D_LUCKY)) score += 7000;
        if (bool(e, D_STRONG)) score += 5000;
        if (bool(e, D_FAVORITE)) score += 4000;
        if (bool(e, D_DEPLOYED)) score += 4000;
        if (bool(e, D_CONTEST)) score += 4000;
        return score;
    }

    List<String> rareLines() {
        List<String> out = new ArrayList<>();
        combo(out, "Shiny + XXL", e -> isShiny(e) && isXXL(e));
        combo(out, "Shiny + costume", e -> isShiny(e) && isCostume(e));
        combo(out, "Shiny + background", e -> isShiny(e) && isBackground(e));
        combo(out, "Shiny + shadow", e -> isShiny(e) && e.shadow);
        combo(out, "Perfect + shadow", e -> isPerfect(e) && e.shadow);
        combo(out, "Costume + background", e -> isCostume(e) && isBackground(e));
        combo(out, "Lucky + perfect", e -> bool(e, D_LUCKY) && isPerfect(e));
        return out;
    }
    private interface Match { boolean test(PokemonDump.Entry e); }
    private void combo(List<String> out, String label, Match match) {
        int count = 0;
        List<String> examples = new ArrayList<>();
        for (int i = 0; i < entries.size(); i++) {
            PokemonDump.Entry e = entries.get(i);
            if (!match.test(e)) continue;
            count++;
            if (examples.size() < 3) examples.add(name(e.dex) + " #" + (i + 1));
        }
        if (count > 0) out.add(label + ": " + count + " (" + join(examples, ", ") + ")");
    }

    /**
     * Family candy balances are attached to each storage row by the native export. They describe the
     * shared candy family, not one Pokémon, so values are shown per species and never summed.
     * The full evolution graph is unavailable. Single-branch candy checks use verified per-entry costs in Storage.
     */
    List<String> candyFamilyLines(List<Species> list) {
        List<String> out = new ArrayList<>();
        for (Species s : list) {
            int i = s.bestIndex >= 0 ? s.bestIndex : (s.indices.isEmpty() ? -1 : s.indices.get(0));
            if (i < 0) continue;
            PokemonDump.Entry e = entries.get(i);
            long candy = number(e, D_CANDY), xl = number(e, D_CANDY_XL);
            if (candy < 0 && xl < 0) continue;
            out.add(s.name + " #" + s.dex + " — family Candy " + (candy < 0 ? "unknown" : String.valueOf(candy))
                + " · Candy XL " + (xl < 0 ? "unknown" : String.valueOf(xl)) + " · " + s.count + " stored");
        }
        return out;
    }

    String describeEntry(int index) {
        if (index < 0 || index >= entries.size()) return "";
        PokemonDump.Entry e = entries.get(index);
        StringBuilder b = new StringBuilder();
        b.append("#").append(index + 1).append(" · ").append(name(e.dex)).append(" #").append(e.dex);
        if (e.nickname != null && !e.nickname.isEmpty()) b.append(" (“").append(e.nickname).append("”)");
        b.append("\nCP ").append(e.cp).append(" · IV ").append(e.atk).append("/").append(e.def).append("/").append(e.hp)
            .append(" (").append(ivSum(e)).append("/45 · ").append(ivPercent(e)).append("%)");
        if (e.levelHalf >= 0) b.append(" · Level ").append(PokemonDump.levelText(e.levelHalf));
        b.append("\n").append(flags(e));
        if (!e.fast.isEmpty() || !e.charged1.isEmpty() || !e.charged2.isEmpty())
            b.append("\nMoves: ").append(e.fast.isEmpty() ? "—" : e.fast).append(" · ")
                .append(e.charged1.isEmpty() ? "—" : e.charged1).append(" · ")
                .append(e.charged2.isEmpty() ? "—" : e.charged2);
        String form = formName(e), costume = costumeName(e), background = text(e, D_BACKGROUND);
        if (!form.isEmpty() || !costume.isEmpty() || !background.isEmpty() || bool(e, D_PURIFIED))
            b.append("\n").append("Form: ").append(form.isEmpty() ? "default" : form)
                .append(" · Costume: ").append(costume.isEmpty() ? "none" : costume)
                .append(" · Background: ").append(background.isEmpty() ? "none" : background)
                .append(bool(e, D_PURIFIED) ? " · Purified" : "");
        long candy = number(e, D_CANDY), xl = number(e, D_CANDY_XL);
        if (candy >= 0 || xl >= 0)
            b.append("\nFamily Candy: ").append(candy < 0 ? "unknown" : candy)
                .append(" · Candy XL: ").append(xl < 0 ? "unknown" : xl)
                .append(" (shared by the species family; not this entry alone)");
        long caught = number(e, D_CAUGHT), traded = number(e, D_TRADED);
        if (caught > 0) b.append("\nCaught: ").append(date(caught));
        if (traded > 0) b.append("\nTraded: ").append(date(traded));
        List<String> tags = strings(e, D_TAGS), origins = strings(e, D_ORIGINS);
        if (!tags.isEmpty()) b.append("\nTags: ").append(join(tags, ", "));
        if (!origins.isEmpty()) b.append("\nOrigin events: ").append(join(origins, ", "));
        if (e.missing != null && !e.missing.isEmpty())
            b.append("\nMissing from this game build: ").append(join(e.missing, ", "));
        return b.toString();
    }

    String shortLine(int index) {
        if (index < 0 || index >= entries.size()) return "";
        PokemonDump.Entry e = entries.get(index);
        return "#" + (index + 1) + " " + name(e.dex) + " #" + e.dex + " · CP " + e.cp + " · IV "
            + e.atk + "/" + e.def + "/" + e.hp + " (" + ivPercent(e) + "%) · " + flags(e);
    }

    static String flags(PokemonDump.Entry e) {
        List<String> f = new ArrayList<>();
        if (isShiny(e)) f.add("shiny");
        if (e.shadow) f.add("shadow");
        if (bool(e, D_LUCKY)) f.add("lucky");
        if (bool(e, D_PURIFIED)) f.add("purified");
        if (isPerfect(e)) f.add("perfect");
        if (isXXL(e)) f.add("XXL");
        if (isXXS(e)) f.add("XXS");
        if (isCostume(e)) f.add("costume " + costumeName(e));
        String form = formName(e);
        if (!form.isEmpty()) f.add("form " + form);
        if (isBackground(e)) f.add("background " + text(e, D_BACKGROUND));
        String max = text(e, D_MAX);
        if (!max.isEmpty() && !isDefault(max)) f.add("max " + max);
        if (bool(e, D_CONTEST)) f.add("in Showcase");
        if (bool(e, D_STRONG)) f.add("strong");
        if (bool(e, D_FAVORITE)) f.add("favorite");
        if (bool(e, D_DEPLOYED)) f.add("deployed");
        return f.isEmpty() ? "no special traits reported" : join(f, " · ");
    }

    static int ivSum(PokemonDump.Entry e) { return e.atk + e.def + e.hp; }
    static int ivPercent(PokemonDump.Entry e) { return Math.round(ivSum(e) * 100f / 45f); }
    static boolean isPerfect(PokemonDump.Entry e) { return e.atk == 15 && e.def == 15 && e.hp == 15; }
    static boolean isShiny(PokemonDump.Entry e) { return bool(e, D_SHINY); }
    static boolean isXXL(PokemonDump.Entry e) { return "XXL".equalsIgnoreCase(text(e, D_SIZE)); }
    static boolean isXXS(PokemonDump.Entry e) { return "XXS".equalsIgnoreCase(text(e, D_SIZE)); }
    static boolean isCostume(PokemonDump.Entry e) { return meaningful(text(e, D_COSTUME)); }
    static boolean isBackground(PokemonDump.Entry e) { return meaningful(text(e, D_BACKGROUND)); }
    static String costumeName(PokemonDump.Entry e) { return meaningful(text(e, D_COSTUME)) ? text(e, D_COSTUME) : ""; }
    static String formName(PokemonDump.Entry e) {
        String form = text(e, D_FORM);
        if (!meaningful(form) || "NORMAL".equalsIgnoreCase(form) || "_NORMAL".equalsIgnoreCase(form)) return "";
        return form;
    }
    private static boolean meaningful(String s) { return s != null && !s.isEmpty() && !isDefault(s); }
    private static boolean isDefault(String s) {
        String u = s.toUpperCase(Locale.ROOT);
        return u.equals("0") || u.equals("NONE") || u.equals("NORMAL") || u.equals("UNSET")
            || u.endsWith("_NONE") || u.endsWith("_UNSET") || u.endsWith("_NORMAL");
    }

    static String text(PokemonDump.Entry e, int index) {
        Object v = index >= 0 && index < e.details.length ? e.details[index] : null;
        return v instanceof String ? (String) v : "";
    }
    static boolean bool(PokemonDump.Entry e, int index) {
        Object v = index >= 0 && index < e.details.length ? e.details[index] : null;
        return v instanceof Boolean && (Boolean) v;
    }
    static long number(PokemonDump.Entry e, int index) {
        Object v = index >= 0 && index < e.details.length ? e.details[index] : null;
        return v instanceof Number ? ((Number) v).longValue() : -1;
    }
    static List<String> strings(PokemonDump.Entry e, int index) {
        Object v = index >= 0 && index < e.details.length ? e.details[index] : null;
        if (!(v instanceof List)) return Collections.emptyList();
        List<String> out = new ArrayList<>();
        for (Object o : (List<?>) v) if (o != null) out.add(String.valueOf(o));
        return out;
    }

    static String join(List<String> list, String sep) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < list.size(); i++) { if (i > 0) b.append(sep); b.append(list.get(i)); }
        return b.toString();
    }
    private static String date(long millis) {
        try { return new SimpleDateFormat("MMM d, yyyy", Locale.US).format(new Date(millis)); }
        catch (RuntimeException e) { return String.valueOf(millis); }
    }
    static String flagsOrUnknown(PokemonDump.Entry e) { return flags(e); }
}
