package dev.pgrazor;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Machine-readable Platinum medal requirements plus an honest progress capability map.
 *
 * Requirement text/tiers come from the community wiki page recorded in the asset; that page is
 * tagged outdated, so the catalog carries its evidence level. Progress is reported only when the
 * running game build actually exposes a verified field for it. Partial storage counts are marked
 * partial and never presented as lifetime progress or completion.
 */
final class MedalCatalog {
    static final String ASSET = "pgrazor/collection/medals.json";
    private static final String[] TIER_NAMES = {"Bronze", "Silver", "Gold", "Platinum"};

    static final class Medal {
        final String id, name, section, task, requirement, metric, qualification, support,
            confidence, evidenceLevel, evidence, notes, source;
        final int[] tiers;
        final java.util.BitSet targets = new java.util.BitSet();
        List<Integer> region() {
            if (!"pokedex_region".equals(metric)) return Collections.emptyList();
            int first, last;
            switch (id) {
                case "kanto": first = 1; last = 151; break;
                case "johto": first = 152; last = 251; break;
                case "hoenn": first = 252; last = 386; break;
                case "sinnoh": first = 387; last = 493; break;
                case "unova": first = 494; last = 649; break;
                case "kalos": first = 650; last = 721; break;
                case "alola": first = 722; last = 807; break;
                case "galar": first = 810; last = 898; break;
                case "hisui": first = 899; last = 905; break;
                case "paldea": first = 906; last = 1008; break;
                default: return Collections.emptyList();
            }
            List<Integer> ids = new ArrayList<>();
            for (int dex = first; dex <= last; dex++) ids.add(dex);
            return ids;
        }
        boolean walkable() {
            return exact() && tiers.length == 4 && tiers[3] > 0
                && ("km".equals(metric) || "hatched".equals(metric) || "stops".equals(metric));
        }
        boolean huntable() {
            return tiers.length == 4 && tiers[3] > 0 && (exact() && "caught".equals(metric)
                || !targets.isEmpty() || "storage_xxs".equals(metric) || "storage_xxl".equals(metric));
        }
        final boolean exactProgress;
        final List<String> availableFields, missingDependencies;

        Medal(JSONObject o) {
            id = o.optString("id");
            name = o.optString("name");
            section = o.optString("section");
            task = o.optString("task");
            requirement = o.optString("requirement");
            metric = o.optString("metric", "unavailable");
            qualification = o.optString("qualification");
            support = o.optString("support", "UNAVAILABLE");
            confidence = o.optString("confidence");
            evidenceLevel = o.optString("evidenceLevel");
            evidence = o.optString("evidence");
            notes = o.optString("notes");
            source = o.optString("source");
            exactProgress = o.optBoolean("exactProgress", false);
            JSONArray t = o.optJSONArray("tiers");
            int n = t == null ? 0 : t.length();
            tiers = new int[n];
            for (int i = 0; i < n; i++) tiers[i] = t.isNull(i) ? -1 : (int) t.optLong(i);
            if ("pikachu-fan".equals(id)) targets.set(25);
            JSONArray species = o.optJSONArray("huntSpecies");
            if ("type_catch".equals(metric) && species != null) {
                for (int i = 0; i < species.length(); i++) {
                    long dex = species.optLong(i);
                    if (dex > 0 && dex <= 1025) targets.set((int) dex);
                }
            }
            availableFields = strings(o.optJSONArray("availableFields"));
            missingDependencies = strings(o.optJSONArray("missingDependencies"));
        }

        boolean exact() { return "EXACT".equals(support) && exactProgress; }
        boolean partial() { return "PARTIAL".equals(support); }
        boolean unavailable() { return !exact() && !partial(); }
    }

    static final class Progress {
        final Medal medal;
        final boolean exact;
        final double value;
        final String status, detail;
        Progress(Medal medal, boolean exact, double value, String status, String detail) {
            this.medal = medal; this.exact = exact; this.value = value; this.status = status; this.detail = detail;
        }
    }

    final List<Medal> medals;
    final String source, fetched, sourceCaveat;

    private MedalCatalog(List<Medal> medals, String source, String fetched, String sourceCaveat) {
        this.medals = Collections.unmodifiableList(new ArrayList<>(medals));
        this.source = source; this.fetched = fetched; this.sourceCaveat = sourceCaveat;
    }

    static MedalCatalog load(Context context) throws Exception {
        try (InputStream in = PgAssets.open(context, ASSET)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return parse(new String(out.toByteArray(), StandardCharsets.UTF_8));
        }
    }

    static MedalCatalog parse(String json) throws Exception {
        JSONObject root = new JSONObject(json);
        JSONArray array = root.optJSONArray("medals");
        List<Medal> list = new ArrayList<>();
        if (array != null) for (int i = 0; i < array.length(); i++) {
            JSONObject o = array.optJSONObject(i);
            if (o == null) continue;
            Medal m = new Medal(o);
            if (!m.name.isEmpty()) list.add(m);
        }
        return new MedalCatalog(list, root.optString("source", "https://bulbapedia.bulbagarden.net/wiki/Medal_(GO)"),
            root.optString("fetched"), root.optString("sourceCaveat"));
    }

    List<String> sections() {
        Set<String> out = new LinkedHashSet<>();
        for (Medal m : medals) out.add(m.section);
        return new ArrayList<>(out);
    }

    List<Medal> inSection(String section) {
        List<Medal> out = new ArrayList<>();
        for (Medal m : medals) if (m.section.equals(section)) out.add(m);
        return out;
    }

    int exactCount() { int n = 0; for (Medal m : medals) if (m.exact()) n++; return n; }
    int partialCount() { int n = 0; for (Medal m : medals) if (m.partial()) n++; return n; }
    int unavailableCount() { int n = 0; for (Medal m : medals) if (m.unavailable()) n++; return n; }

    /**
     * @param hasReading whether a lifetime session-stats reading exists
     * @param caught PlayerStats.NumPokemonCaptured, or NaN when absent
     * @param km PlayerStats.KmWalked, or NaN
     * @param hatched PlayerStats.NumEggsHatched, or NaN
     * @param stops PlayerStats.PokeStopVisits, or NaN
     */
    Progress progress(Medal m, CollectionData data, boolean hasReading, double caught, double km, double hatched, double stops) {
        if (m == null) throw new IllegalArgumentException("medal");
        if (m.exact()) {
            double v;
            String field;
            switch (m.metric) {
                case "caught": v = caught; field = "PlayerStats.NumPokemonCaptured (lifetime caught)"; break;
                case "km": v = km; field = "PlayerStats.KmWalked (lifetime walked km)"; break;
                case "hatched": v = hatched; field = "PlayerStats.NumEggsHatched (lifetime hatched)"; break;
                case "stops": v = stops; field = "PlayerStats.PokeStopVisits (lifetime stop visits; mapped by field name)"; break;
                default: v = Double.NaN; field = m.metric;
            }
            String detail = field + " · " + m.confidence + " confidence · requirement evidence: " + m.evidenceLevel
                + (m.notes.isEmpty() ? "" : " · " + m.notes);
            if (!hasReading || Double.isNaN(v) || !Double.isFinite(v)) {
                return new Progress(m, true, Double.NaN,
                    "Exact lifetime reading not available yet — the game publishes session stats about once a minute.", detail);
            }
            int listed = 0, reached = 0;
            double next = -1;
            for (int t : m.tiers) {
                if (t <= 0) continue;
                listed++;
                if (v >= t) reached++;
                else if (next < 0) next = t;
            }
            String max = listed > 0 ? format(highestTier(m)) : "—";
            StringBuilder s = new StringBuilder("Exact lifetime: ").append(format(v)).append(" / ").append(max);
            if (listed > 0) {
                s.append(" · ").append(reached).append(" of ").append(listed).append(" listed tiers reached");
                if (next >= 0) s.append(" · next ").append(tierName(reached)).append(" at ").append(format(next));
                else s.append(" · top listed tier reached");
            }
            return new Progress(m, true, v, s.toString(), detail);
        }
        if (m.partial()) {
            String detail = "Partial only: current storage snapshot count, not a lifetime catch counter. Requirement evidence: "
                + m.evidenceLevel + (m.notes.isEmpty() ? "" : " · " + m.notes);
            if (data == null) return new Progress(m, false, Double.NaN,
                "Partial storage count unavailable — read storage to count matching specimens.", detail);
            double v = "storage_xxl".equals(m.metric) ? data.xxlCount() : data.xxsCount();
            String label = "storage_xxl".equals(m.metric) ? "XXL" : "XXS";
            return new Progress(m, false, v, "Partial storage count: " + format(v) + " " + label
                + " in the current storage snapshot · lifetime tiers cannot be verified from storage" + (data.stale ? " (previous snapshot)" : "."), detail);
        }
        String missing = m.missingDependencies.isEmpty() ? "no verified game field is exposed" : CollectionData.join(m.missingDependencies, "; ");
        String detail = "Missing dependency: " + missing + " · requirement evidence: " + m.evidenceLevel
            + (m.qualification.isEmpty() ? "" : " · " + m.qualification)
            + (m.notes.isEmpty() ? "" : " · " + m.notes);
        return new Progress(m, false, Double.NaN, "Unavailable: " + missing + ". Progress is not estimated.", detail);
    }

    private static int highestTier(Medal m) {
        int max = 0;
        for (int t : m.tiers) if (t > max) max = t;
        return max;
    }

    static String tierName(int achievedBefore) {
        return achievedBefore >= 0 && achievedBefore < TIER_NAMES.length ? TIER_NAMES[achievedBefore] : "next tier";
    }

    static String tiersText(Medal m) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < m.tiers.length; i++) {
            if (i > 0) b.append(" / ");
            b.append(m.tiers[i] > 0 ? grouped(m.tiers[i]) : "—");
        }
        return b.toString();
    }

    static String grouped(long v) { return String.format(Locale.US, "%,d", v); }

    static String format(double v) {
        if (!Double.isFinite(v)) return "—";
        if (Math.abs(v - Math.rint(v)) < 0.000001) return grouped((long) Math.rint(v));
        String s = String.format(Locale.US, "%,.2f", v);
        while (s.endsWith("0")) s = s.substring(0, s.length() - 1);
        if (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        return s;
    }

    private static List<String> strings(JSONArray a) {
        if (a == null) return Collections.emptyList();
        List<String> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            String s = a.optString(i);
            if (!s.isEmpty()) out.add(s);
        }
        return Collections.unmodifiableList(out);
    }
}
