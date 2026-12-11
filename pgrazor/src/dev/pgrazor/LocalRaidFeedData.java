package dev.pgrazor;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The compact local raid feed written by {@code tools/hundo-feed --source golbat-raid}. The feed is
 * optional and self-hosted: a webhook listener receives Golbat raids and publishes
 * {@code {"v":1,"source":"golbat-raid","raids":[...]}} for this parser. No Android types live here, so
 * the parser and merger run in the offline RaidLineup tests.
 */
final class LocalRaidFeedData {
    private LocalRaidFeedData() {}

    // The listener caps each webhook body at 1 MiB; its published list may hold several thousand raids.
    static final int LIMIT = 4 * 1024 * 1024;
    static final String SOURCE = "golbat-raid";

    /** One gym raid: an egg (dex 0) or a hatched boss, with optional shiny and catch-CP metadata. */
    static final class Raid {
        final String id, gymName, name;
        final int dex, level, fastMove, chargedMove;
        final double lat, lon;
        final long hatchAt, battleAt, endsAt;
        final Boolean shiny;
        final int[] cpNormal, cpBoosted;

        Raid(String id, String gymName, String name, int dex, int level, int fastMove, int chargedMove,
             double lat, double lon, long hatchAt, long battleAt, long endsAt, Boolean shiny,
             int[] cpNormal, int[] cpBoosted) {
            this.id = id; this.gymName = gymName; this.name = name;
            this.dex = dex; this.level = level; this.fastMove = fastMove; this.chargedMove = chargedMove;
            this.lat = lat; this.lon = lon;
            this.hatchAt = hatchAt; this.battleAt = battleAt; this.endsAt = endsAt;
            this.shiny = shiny; this.cpNormal = cpNormal; this.cpBoosted = cpBoosted;
        }

        boolean ended(long now) { return endsAt <= now; }

        /** Auto-Raid tier bits for this raid's level (and Shadow/Mega/Primal name, when present). */
        int tierMask() {
            int byName = RaidLineup.tier("", name == null ? "" : name);
            if (byName != 0) return byName;
            if (level == 1) return AutoRaidPreferences.TIER_ONE_STAR;
            if (level >= 2 && level <= 4) return AutoRaidPreferences.TIER_THREE_STAR;
            if (level == 5 || level == 9) return AutoRaidPreferences.TIER_FIVE_STAR;
            if (level == 6 || level == 7) return AutoRaidPreferences.TIER_MEGA;
            if (level == 8) return AutoRaidPreferences.TIER_ULTRA_BEAST;
            if (level == 10) return AutoRaidPreferences.TIER_PRIMAL;
            if (level >= 11 && level <= 15) return AutoRaidPreferences.TIER_SHADOW;
            return 0;
        }
    }

    static final class Feed {
        final List<Raid> raids;
        final long fetchedMs;
        final int intervalS;
        final String source;

        Feed(List<Raid> raids, long fetchedMs, int intervalS, String source) {
            this.raids = raids; this.fetchedMs = fetchedMs; this.intervalS = intervalS; this.source = source;
        }
    }

    /** Downloads and parses a local feed. Worker thread only. */
    static Feed fetch(String url, String token) throws Exception {
        return parse(download(url, token), System.currentTimeMillis());
    }

    /** Downloads the feed body without parsing it. Worker thread only. */
    static String download(String url, String token) throws Exception {
        HttpURLConnection http = (HttpURLConnection) new URL(url).openConnection();
        try {
            http.setConnectTimeout(8000);
            http.setReadTimeout(8000);
            http.setRequestProperty("User-Agent", "PGRazor");
            http.setRequestProperty("Accept", "application/json");
            if (token != null && !token.isEmpty()) http.setRequestProperty("Authorization", "Bearer " + token);
            if (http.getResponseCode() != 200) throw new IOException("HTTP " + http.getResponseCode());
            try (InputStream in = http.getInputStream()) { return read(in); }
        } finally {
            http.disconnect();
        }
    }

    private static String read(InputStream in) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) != -1) {
            if (bytes.size() + n > LIMIT) throw new IOException("too large");
            bytes.write(buffer, 0, n);
        }
        return bytes.toString("UTF-8");
    }

    /** Parses a published feed; throws when the body is not the expected v1 shape. */
    static Feed parse(String json, long now) throws Exception {
        if (json == null || json.trim().isEmpty()) throw new IOException("empty local raid feed");
        JSONObject root = new JSONObject(json);
        if (root.optInt("v", 0) != 1) throw new IOException("unsupported local raid feed version");
        JSONArray list = root.optJSONArray("raids");
        if (list == null) throw new IOException("local raid feed has no raids list");
        List<Raid> raids = new ArrayList<>();
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            Raid raid = o == null ? null : raid(o, now);
            if (raid != null && !raid.ended(now)) raids.add(raid);
        }
        return new Feed(raids, root.optLong("fetched_ms", now), root.optInt("interval_s", 60),
            root.optString("source", SOURCE));
    }

    private static Raid raid(JSONObject o, long now) {
        double lat = o.optDouble("lat", Double.NaN), lon = o.optDouble("lon", Double.NaN);
        long battleAt = millis(o.opt("battle_at")), endsAt = millis(o.opt("ends_at"));
        if (!Double.isFinite(lat) || !Double.isFinite(lon) || Math.abs(lat) > 90 || Math.abs(lon) > 180
            || battleAt <= 0 || endsAt <= now) return null;
        long hatchAt = millis(o.opt("hatch_at"));
        if (hatchAt <= 0) hatchAt = battleAt;
        int level = clamp(o.optInt("level", 0), 0, 20);
        int dex = clamp(o.optInt("dex", 0), 0, 2000);
        String id = o.optString("id", "");
        if (id.isEmpty()) id = String.format(java.util.Locale.US, "%.5f,%.5f#%d", lat, lon, battleAt);
        String name = o.optString("name", "").trim();
        if (name.length() > 80) name = name.substring(0, 80);
        String gymName = o.optString("gym_name", "").trim();
        if (gymName.length() > 120) gymName = gymName.substring(0, 120);
        JSONObject moves = o.optJSONObject("moveset");
        if (moves == null) moves = o.optJSONObject("moves");
        int fast = clamp(move(moves, o, "fast", "fast_move", "fastMove", "move_1"), 0, 100_000);
        int charged = clamp(move(moves, o, "charged", "charged_move", "chargedMove", "move_2"), 0, 100_000);
        Boolean shiny = o.has("shiny") && !o.isNull("shiny") ? o.optBoolean("shiny") : null;
        return new Raid(id, gymName, name, dex, level, fast, charged, lat, lon, hatchAt, battleAt, endsAt, shiny,
            range(o.opt("cp_normal")), range(o.opt("cp_boosted")));
    }

    private static int move(JSONObject moves, JSONObject raid, String key, String alias, String camel, String legacy) {
        int value = moves == null ? 0 : clamp(moves.optInt(key, moves.optInt(alias, moves.optInt(camel, 0))), 0, 100_000);
        return value != 0 ? value : clamp(raid.optInt(legacy, 0), 0, 100_000);
    }

    /** [min, max] from a two-item array or a {"min","max"} object; null when absent or malformed. */
    private static int[] range(Object value) {
        if (value instanceof JSONArray) {
            JSONArray a = (JSONArray) value;
            if (a.length() != 2) return null;
            return range(a.opt(0), a.opt(1));
        }
        if (value instanceof JSONObject) {
            JSONObject o = (JSONObject) value;
            if (!o.has("min") || !o.has("max")) return null;
            return range(o.opt("min"), o.opt("max"));
        }
        return null;
    }

    private static int[] range(Object low, Object high) {
        int min = number(low, 1, 100_000), max = number(high, 1, 100_000);
        return min > 0 && max >= min ? new int[] {min, max} : null;
    }

    private static int number(Object value, int min, int max) {
        if (!(value instanceof Number)) return 0;
        double n = ((Number) value).doubleValue();
        if (!Double.isFinite(n) || n != Math.rint(n) || n < min || n > max) return 0;
        return (int) n;
    }

    private static long millis(Object value) {
        if (!(value instanceof Number)) return 0;
        double n = ((Number) value).doubleValue();
        if (!Double.isFinite(n) || n <= 0) return 0;
        return n < 100_000_000_000D ? (long) (n * 1000) : (long) n;
    }

    private static int clamp(int value, int min, int max) { return Math.max(min, Math.min(max, value)); }

    /** A self-hosted feed address: http/https, a host, no embedded credentials. */
    static String normalizeUrl(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) return "";
        if (value.length() > 2048) throw new IllegalArgumentException("Feed URL is too long.");
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isWhitespace(c) || c < 0x20) throw new IllegalArgumentException("Feed URL has spaces.");
        }
        try {
            URI uri = new URI(value);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(java.util.Locale.US);
            if (!"http".equals(scheme) && !"https".equals(scheme)) throw new IllegalArgumentException("Use an http:// or https:// feed URL.");
            if (uri.getHost() == null || uri.getHost().isEmpty()) throw new IllegalArgumentException("Feed URL needs a host.");
            if (uri.getUserInfo() != null) throw new IllegalArgumentException("Put the token in its own field.");
            return value;
        } catch (URISyntaxException bad) {
            throw new IllegalArgumentException("Enter a valid feed URL.");
        }
    }

    /** An optional bearer token: no spaces or control characters, and not unbounded. */
    static String normalizeToken(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.length() > 1024) throw new IllegalArgumentException("Token is too long.");
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isWhitespace(c) || c < 0x20 || c == 0x7f) throw new IllegalArgumentException("Token cannot contain spaces.");
        }
        return value;
    }
}
