package dev.pgrazor;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/**
 * Opt-in self-hosted hundo feed provider. Reads the endpoint saved by
 * {@link CustomFeedDialog} and merges its {@code /v1/hundos} rows into the
 * Nearby feed. When no valid URL is saved the provider reports
 * {@link #ready()} {@code false}, so {@code NearbyFeeds} skips it silently:
 * existing feeds keep working unchanged and nothing is fetched.
 */
final class CustomFeedClient implements NearbyProvider {
    static final String NAME = "Custom feed";
    static final String PREFS = "pgrazor-custom-feed";
    static final String KEY_URL = "url";
    static final String KEY_TOKEN = "token";
    static final int MAX_BODY = 1024 * 1024;
    private static final int TIMEOUT_MS = 8000;

    private final Context app;
    private volatile HttpURLConnection inFlight;

    CustomFeedClient(Context context) {
        app = context == null ? null : context.getApplicationContext();
    }

    @Override public String name() { return NAME; }

    @Override public boolean networked() { return true; }

    @Override public NearbyData.Capabilities capabilities() {
        return new NearbyData.Capabilities(false, false);
    }

    @Override public boolean ready() {
        return app != null && validUrl(savedUrl());
    }

    @Override public String notReadyReason() {
        return "add a URL under Feeds > Custom / self-hosted feed";
    }

    @Override public ProviderSnapshot fetch(int generation, double lat, double lon,
            double radiusKm, Object natives, long nowUnixMs, long nowMonotonicMs) throws Exception {
        if (app == null) throw new Failure("Custom feed is unavailable", 0, 0);
        SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String url = prefs.getString(KEY_URL, "").trim();
        String token = prefs.getString(KEY_TOKEN, "").trim();
        if (!validUrl(url)) throw new Failure("Custom feed URL is not set", 0, 0);
        String body;
        try {
            body = fetchBody(url, token, this);
        } catch (IOException error) {
            throw new Failure(error.getMessage(), httpCode(error.getMessage()), 0);
        }
        return parse(body, generation, lat, lon, radiusKm, nowMonotonicMs, nowUnixMs);
    }

    @Override public void cancel() {
        HttpURLConnection connection = inFlight;
        if (connection != null) {
            try { connection.disconnect(); } catch (Exception ignored) {}
        }
    }

    private String savedUrl() {
        if (app == null) return "";
        try {
            SharedPreferences prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            String url = prefs.getString(KEY_URL, "");
            return url == null ? "" : url.trim();
        } catch (Exception ignored) {
            return "";
        }
    }

    static boolean validUrl(String raw) {
        return validationProblem(raw) == null;
    }

    static String validationProblem(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "Enter an endpoint URL";
        try {
            URI uri = URI.create(raw.trim());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) return "Enter a complete URL";
            boolean local = "127.0.0.1".equals(host) || "localhost".equalsIgnoreCase(host);
            if (!"https".equalsIgnoreCase(scheme) && !("http".equalsIgnoreCase(scheme) && local)) {
                return "Use https:// (http:// is allowed only for localhost)";
            }
            return null;
        } catch (IllegalArgumentException error) {
            return "Enter a valid URL";
        }
    }

    static String authorization(String token) {
        if (token == null) return "";
        String trimmed = token.trim();
        if (trimmed.isEmpty()) return "";
        return trimmed.regionMatches(true, 0, "Bearer ", 0, 7) ? trimmed : "Bearer " + trimmed;
    }

    static String download(String endpoint, String token) throws IOException {
        return fetchBody(endpoint, token, null);
    }

    private static String fetchBody(String endpoint, String token, CustomFeedClient tracker)
            throws IOException {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(endpoint).openConnection();
            if (tracker != null) tracker.inFlight = connection;
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestMethod("GET");
            connection.setRequestProperty("Accept", "application/json");
            String auth = authorization(token);
            if (!auth.isEmpty()) connection.setRequestProperty("Authorization", auth);
            int code = connection.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                throw new IOException("HTTP " + code);
            }
            try (InputStream input = connection.getInputStream()) {
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int total = 0;
                int read;
                while ((read = input.read(buffer)) != -1) {
                    total += read;
                    if (total > MAX_BODY) throw new IOException("response is too large");
                    output.write(buffer, 0, read);
                }
                return output.toString("UTF-8");
            }
        } finally {
            if (tracker != null && tracker.inFlight == connection) tracker.inFlight = null;
            if (connection != null) connection.disconnect();
        }
    }

    private static int httpCode(String message) {
        if (message == null || !message.startsWith("HTTP ")) return 0;
        try {
            return Integer.parseInt(message.substring(5).trim());
        } catch (NumberFormatException error) {
            return 0;
        }
    }

    static int countEntries(String json) throws Exception {
        JSONObject root = new JSONObject(json);
        JSONArray rows = root.optJSONArray("hundos");
        if (rows == null) rows = root.optJSONArray("spots");
        if (rows == null) throw new IOException("missing hundos array");
        return rows.length();
    }

    static ProviderSnapshot parse(String json, int generation, double centerLat, double centerLon,
            double radiusKm, long fetchedMs, long nowUnixMs) throws JSONException {
        List<NearbyData.ProviderRecord> records = new ArrayList<>();
        JSONObject root = new JSONObject(json);
        JSONArray rows = root.optJSONArray("hundos");
        if (rows == null) rows = root.optJSONArray("spots");
        if (rows == null) rows = root.optJSONArray("pokemon");
        if (rows != null) {
            for (int i = 0; i < rows.length() && records.size() < NearbyProvider.MAX_RECORDS; i++) {
                NearbyData.ProviderRecord record = rowRecord(rows.opt(i), centerLat, centerLon,
                    radiusKm, fetchedMs, nowUnixMs);
                if (record != null) records.add(record);
            }
        }
        return new ProviderSnapshot(NAME, generation, fetchedMs, centerLat, centerLon, radiusKm,
            new NearbyData.Capabilities(false, false), records);
    }

    private static NearbyData.ProviderRecord rowRecord(Object raw, double centerLat, double centerLon,
            double radiusKm, long fetchedMs, long nowUnixMs) {
        int dex;
        int form = 0;
        double lat;
        double lon;
        long despawnMs = 0;
        int cp = 0;
        double level = 0;
        NearbyData.Ivs ivs = null;
        String encounter = null;
        if (raw instanceof JSONArray) {
            JSONArray row = (JSONArray) raw;
            if (row.length() < 6) return null;
            encounter = row.optString(0, "");
            dex = row.optInt(1, 0);
            form = row.optInt(2, 0);
            lat = row.optDouble(3, Double.NaN);
            lon = row.optDouble(4, Double.NaN);
            despawnMs = row.optLong(5, 0);
            cp = row.optInt(6, 0);
            level = row.optDouble(7, 0);
            if (despawnMs > 0) ivs = NearbyData.Ivs.of(15, 15, 15);
        } else if (raw instanceof JSONObject) {
            JSONObject row = (JSONObject) raw;
            dex = firstInt(row, "pokemon_id", "pokemonId", "dex", "species_id");
            lat = firstDouble(row, Double.NaN, "latitude", "lat");
            lon = firstDouble(row, Double.NaN, "longitude", "lon", "lng");
            despawnMs = firstLong(row, "despawn_ms", "despawnMs", "despawn_time",
                "disappear_time", "expires_at", "expiresAt", "expires");
            cp = firstInt(row, "cp");
            level = firstDouble(row, 0, "level");
            ivs = ivsOf(row);
            encounter = firstString(row, "encounter_id", "encounterId");
        } else {
            return null;
        }
        if (dex < 1 || dex > NearbyData.MAX_SPECIES) return null;
        if (!NearbyData.validPosition(lat, lon)) return null;
        if (despawnMs > 0 && despawnMs <= nowUnixMs) return null;
        if (Double.isFinite(centerLat) && Double.isFinite(centerLon)
                && Double.isFinite(radiusKm) && radiusKm > 0
                && NearbyData.distanceMeters(centerLat, centerLon, lat, lon) > radiusKm * 1000.0) {
            return null;
        }
        Integer levelValue = level >= 1 && level == Math.rint(level) ? (int) level : null;
        NearbyData.Details details;
        if (ivs != null) {
            details = new NearbyData.Details(NearbyData.Source.PROVIDER,
                cp > 0 ? cp : null, levelValue, ivs, null, null);
        } else {
            details = new NearbyData.Details(NearbyData.Source.PROVIDER,
                cp > 0 ? cp : null, levelValue, null, null, 100.0);
        }
        if (details.empty()) details = null;
        String recordId = encounter == null ? "" : encounter.trim();
        if (recordId.isEmpty()) {
            recordId = dex + "@" + lat + "," + lon + "@" + despawnMs;
        }
        if (recordId.length() > 200) recordId = recordId.substring(0, 200);
        return new NearbyData.ProviderRecord(NAME, recordId, null, dex, null, null, null,
            lat, lon, NearbyData.Accuracy.EXACT, Math.max(0, despawnMs), fetchedMs, details);
    }

    private static NearbyData.Ivs ivsOf(JSONObject row) {
        Integer attack = firstIntOrNull(row, "individual_attack", "atk_iv", "attack_iv");
        Integer defense = firstIntOrNull(row, "individual_defense", "def_iv", "defense_iv");
        Integer stamina = firstIntOrNull(row, "individual_stamina", "sta_iv", "stamina_iv");
        if (attack != null && defense != null && stamina != null) {
            return NearbyData.Ivs.of(attack, defense, stamina);
        }
        double percent = firstDouble(row, -1, "iv_percent", "ivPercent", "iv");
        if (percent >= 100) return NearbyData.Ivs.of(15, 15, 15);
        return null;
    }

    private static int firstInt(JSONObject row, String... names) {
        Integer value = firstIntOrNull(row, names);
        return value == null ? 0 : value;
    }

    private static Integer firstIntOrNull(JSONObject row, String... names) {
        for (String name : names) {
            if (row.has(name) && !row.isNull(name)) {
                try {
                    return row.optInt(name, 0);
                } catch (Exception ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    private static long firstLong(JSONObject row, String... names) {
        for (String name : names) {
            if (row.has(name) && !row.isNull(name)) return row.optLong(name, 0);
        }
        return 0;
    }

    private static double firstDouble(JSONObject row, double fallback, String... names) {
        for (String name : names) {
            if (row.has(name) && !row.isNull(name)) return row.optDouble(name, fallback);
        }
        return fallback;
    }

    private static String firstString(JSONObject row, String... names) {
        for (String name : names) {
            if (row.has(name) && !row.isNull(name)) {
                String value = row.optString(name, "");
                if (value != null && !value.trim().isEmpty()) return value;
            }
        }
        return null;
    }
}
