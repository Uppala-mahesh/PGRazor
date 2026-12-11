package dev.pgrazor;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * Optional client for a self-hosted Fletchling park-nest service.
 *
 * <p>The user supplies a base URL and an optional Bearer token in the dedicated {@link #PREFS}
 * preferences. HTTPS is required everywhere except loopback development servers, which may use plain
 * HTTP. A request is {@code GET <base>/api/nests?min_lat=...&min_lon=...&max_lat=...&max_lon=...}
 * and the response is either {@code {"nests":[...]}} or a bare array:
 *
 * <pre>
 * {"nests":[{"id":"park-1","name":"Riverside Park","spawn_rate":0.32,
 *            "species":[16,19],"polygon":[[51.50,-0.12],[51.50,-0.11],[51.51,-0.11]]}]}
 * </pre>
 *
 * <p>Polygon points are {@code [lat, lon]} pairs (or {@code {"lat":..,"lon":..}} objects),
 * {@code species} may contain dex numbers or {@code {"pokemon_id":16}} objects, and
 * {@code spawn_rate} is either a 0..1 share or a 0..100 percentage. Malformed nests are skipped.
 *
 * <p>All methods are synchronous and must be called off the UI thread. {@link #fetch} never throws:
 * offline, timeout, HTTP and parse failures come back as an error {@link Snapshot} so the map can
 * keep its last successful polygons and show an honest status line.
 */
public final class FletchlingClient {
    /** Dedicated preferences scope; the token never leaves app-private storage. */
    public static final String PREFS = "pgrazor-nests";
    public static final String KEY_URL = "fletchling_url";
    public static final String KEY_TOKEN = "fletchling_token";
    public static final int CONNECT_TIMEOUT_MS = 8000;
    public static final int READ_TIMEOUT_MS = 8000;
    /** A nest response is small; anything larger is treated as an error rather than parsed. */
    static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final int MAX_NESTS = 400;
    private static final int MAX_POLYGON_POINTS = 512;
    private static final int MAX_SPECIES = 64;
    private static final int MAX_DEX = 2000;
    private static final int MAX_URL_LENGTH = 2048;
    private static final int MAX_TOKEN_LENGTH = 4096;
    private static final int NAME_LIMIT = 120;
    private static final String USER_AGENT = "PGRazor-Nests/1.0 (+https://github.com/jpitty03/PGRazor)";

    private final Object lock = new Object();
    private HttpURLConnection active;
    private boolean closed;

    /** One park nest: an ordered polygon, the species seen there and their share of spawns. */
    public static final class Nest {
        public final String id;
        public final String name;
        public final double spawnRate;
        public final int[] species;
        public final double[][] polygon;

        Nest(String id, String name, double spawnRate, int[] species, double[][] polygon) {
            this.id = id;
            this.name = name;
            this.spawnRate = spawnRate;
            this.species = species;
            this.polygon = polygon;
        }
    }

    /** A successful list or a user-safe error message; never both. */
    public static final class Snapshot {
        public final List<Nest> nests;
        public final String error;

        Snapshot(List<Nest> nests, String error) {
            this.nests = nests == null ? Collections.<Nest>emptyList() : Collections.unmodifiableList(nests);
            this.error = error;
        }

        public boolean ok() { return error == null; }

        static Snapshot error(String message) {
            return new Snapshot(Collections.<Nest>emptyList(), message == null ? "Nest service unavailable." : message);
        }
    }

    // ------------------------------------------------------------------ preferences

    /** The saved base URL, or an empty string when nests are not configured. */
    public static String baseUrl(SharedPreferences prefs) {
        if (prefs == null) return "";
        String value = prefs.getString(KEY_URL, "");
        return value == null ? "" : value.trim();
    }

    /** The saved Bearer token, or an empty string when anonymous access is used. */
    public static String token(SharedPreferences prefs) {
        if (prefs == null) return "";
        String value = prefs.getString(KEY_TOKEN, "");
        return value == null ? "" : value.trim();
    }

    /** Stores the base URL and token; an empty URL means nests are off. */
    public static void save(SharedPreferences prefs, String url, String token) {
        if (prefs == null) return;
        String cleanUrl = url == null ? "" : url.trim();
        String cleanToken = token == null ? "" : token.trim();
        if (cleanUrl.length() > MAX_URL_LENGTH) cleanUrl = cleanUrl.substring(0, MAX_URL_LENGTH);
        if (cleanToken.length() > MAX_TOKEN_LENGTH) cleanToken = cleanToken.substring(0, MAX_TOKEN_LENGTH);
        prefs.edit().putString(KEY_URL, cleanUrl).putString(KEY_TOKEN, cleanToken).apply();
    }

    // ------------------------------------------------------------------ URL validation

    /** HTTPS for any host, plus plain HTTP for localhost/127.0.0.1/::1 development servers. */
    public static boolean validBaseUrl(String value) {
        try {
            normalizeBaseUrl(value);
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Validates and trims the configured base URL. Rejects non-HTTP schemes, plain HTTP for a
     * non-loopback host, embedded credentials, queries and fragments so a pasted link cannot turn
     * into a different request than the one shown to the user.
     */
    static String normalizeBaseUrl(String raw) throws IOException {
        String value = raw == null ? "" : raw.trim();
        while (value.endsWith("/")) value = value.substring(0, value.length() - 1);
        if (value.isEmpty()) throw new IOException("Enter the Fletchling URL.");
        if (value.length() > MAX_URL_LENGTH) throw new IOException("The Fletchling URL is too long.");
        URL url;
        try {
            url = new URL(value);
        } catch (MalformedURLException e) {
            throw new IOException("Enter a valid Fletchling URL.");
        }
        String protocol = url.getProtocol() == null ? "" : url.getProtocol().toLowerCase(Locale.US);
        String host = url.getHost() == null ? "" : url.getHost().toLowerCase(Locale.US);
        if (host.isEmpty()) throw new IOException("The Fletchling URL needs a host.");
        if ("https".equals(protocol)) {
            // HTTPS anywhere.
        } else if ("http".equals(protocol) && isLoopback(host)) {
            // Plain HTTP is only allowed for local development.
        } else {
            throw new IOException("Use HTTPS, or HTTP only for localhost or 127.0.0.1.");
        }
        if (url.getUserInfo() != null) throw new IOException("Remove the username and password from the URL.");
        if (url.getQuery() != null || url.getRef() != null) throw new IOException("Use the base URL without a query.");
        return value;
    }

    private static boolean isLoopback(String host) {
        return "localhost".equals(host) || "127.0.0.1".equals(host) || "::1".equals(host) || "[::1]".equals(host);
    }

    /** Builds the bbox request URL, rejecting an inverted or non-finite search area. */
    static URL nestUrl(String baseUrl, double minLat, double minLon, double maxLat, double maxLon) throws IOException {
        if (!validBbox(minLat, minLon, maxLat, maxLon)) throw new IOException("The nest search area is invalid.");
        String base = normalizeBaseUrl(baseUrl);
        String query = String.format(Locale.US,
            "?min_lat=%.6f&min_lon=%.6f&max_lat=%.6f&max_lon=%.6f", minLat, minLon, maxLat, maxLon);
        try {
            return new URL(base + "/api/nests" + query);
        } catch (MalformedURLException e) {
            throw new IOException("Could not build the nest request.", e);
        }
    }

    static boolean validBbox(double minLat, double minLon, double maxLat, double maxLon) {
        if (!Double.isFinite(minLat) || !Double.isFinite(minLon) || !Double.isFinite(maxLat) || !Double.isFinite(maxLon)) return false;
        if (minLat < -90 || maxLat > 90 || minLon < -180 || maxLon > 180) return false;
        return minLat < maxLat && minLon < maxLon;
    }

    // ------------------------------------------------------------------ request

    /** Fetches the nests inside the bbox. Never throws; call from a worker thread. */
    public Snapshot fetch(String baseUrl, String token, double minLat, double minLon, double maxLat, double maxLon) {
        final URL url;
        try {
            url = nestUrl(baseUrl, minLat, minLon, maxLat, maxLon);
        } catch (IOException e) {
            return Snapshot.error(e.getMessage());
        }
        synchronized (lock) {
            if (closed) return Snapshot.error("The nest client is closed.");
        }
        HttpURLConnection http = null;
        try {
            http = (HttpURLConnection) url.openConnection();
            synchronized (lock) {
                if (closed) {
                    http.disconnect();
                    return Snapshot.error("The nest client is closed.");
                }
                active = http;
            }
            http.setConnectTimeout(CONNECT_TIMEOUT_MS);
            http.setReadTimeout(READ_TIMEOUT_MS);
            http.setInstanceFollowRedirects(false); // Never forward the Bearer token to another host.
            http.setRequestProperty("Accept", "application/json");
            http.setRequestProperty("User-Agent", USER_AGENT);
            if (token != null && !token.trim().isEmpty()) {
                http.setRequestProperty("Authorization", "Bearer " + token.trim());
            }
            int code = http.getResponseCode();
            if (code >= 300 && code < 400) return Snapshot.error("The nest service redirected the request; refusing to continue.");
            if (code == 401) return Snapshot.error("The nest service rejected the token.");
            if (code == 403) return Snapshot.error("The nest service does not allow this token.");
            if (code == 429) return Snapshot.error("The nest service is busy. Try again shortly.");
            if (code != 200) return Snapshot.error("Nest service unavailable (HTTP " + code + ").");
            if (http.getContentLengthLong() > MAX_BYTES) return Snapshot.error("The nest response is too large.");
            byte[] body;
            try (InputStream in = http.getInputStream()) {
                body = readBounded(in);
            }
            synchronized (lock) {
                if (closed) return Snapshot.error("The nest client is closed.");
            }
            return new Snapshot(parse(new String(body, java.nio.charset.StandardCharsets.UTF_8)), null);
        } catch (SocketTimeoutException e) {
            return Snapshot.error("The nest service timed out.");
        } catch (IOException e) {
            synchronized (lock) {
                if (closed) return Snapshot.error("The nest client is closed.");
            }
            return Snapshot.error("Could not reach the nest service.");
        } catch (RuntimeException e) {
            return Snapshot.error("Could not read the nest response.");
        } finally {
            if (http != null) {
                try {
                    http.disconnect();
                } catch (RuntimeException ignored) {
                    // Nothing useful to report while tearing down.
                }
                synchronized (lock) {
                    if (active == http) active = null;
                }
            }
        }
    }

    /** Aborts an in-flight request, if any. */
    public void close() {
        HttpURLConnection http;
        synchronized (lock) {
            closed = true;
            http = active;
            active = null;
        }
        if (http != null) {
            try {
                http.disconnect();
            } catch (RuntimeException ignored) {
                // The blocked call already failed.
            }
        }
    }

    // ------------------------------------------------------------------ parsing

    /** Parses {@code {"nests":[...]}} or a bare array, skipping nests with an unusable shape. */
    static List<Nest> parse(String json) throws IOException {
        if (json == null) throw new IOException("Invalid nest response.");
        final JSONArray array;
        try {
            String text = json.trim();
            if (text.startsWith("[")) {
                array = new JSONArray(text);
            } else {
                JSONObject root = new JSONObject(text);
                array = root.optJSONArray("nests") != null ? root.optJSONArray("nests") : root.optJSONArray("data");
            }
        } catch (JSONException e) {
            throw new IOException("Invalid nest response.", e);
        }
        if (array == null) throw new IOException("Invalid nest response.");
        List<Nest> nests = new ArrayList<>();
        int limit = Math.min(array.length(), MAX_NESTS);
        for (int i = 0; i < limit; i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            double[][] polygon = parsePolygon(item.opt("polygon"));
            if (polygon == null) continue;
            int[] species = parseSpecies(item.opt("species"));
            String id = text(item, "id");
            if (id.isEmpty()) id = "nest-" + i;
            String name = text(item, "name");
            nests.add(new Nest(limit(id, 80), limit(name, NAME_LIMIT), parseRate(item), species, polygon));
        }
        return nests;
    }

    private static double[][] parsePolygon(Object raw) {
        if (!(raw instanceof JSONArray)) return null;
        JSONArray points = (JSONArray) raw;
        if (points.length() < 3) return null;
        List<double[]> out = new ArrayList<>();
        int limit = Math.min(points.length(), MAX_POLYGON_POINTS);
        for (int i = 0; i < limit; i++) {
            Object point = points.opt(i);
            double lat = Double.NaN;
            double lon = Double.NaN;
            if (point instanceof JSONArray) {
                JSONArray pair = (JSONArray) point;
                if (pair.length() >= 2) {
                    lat = pair.optDouble(0, Double.NaN);
                    lon = pair.optDouble(1, Double.NaN);
                }
            } else if (point instanceof JSONObject) {
                JSONObject o = (JSONObject) point;
                lat = firstDouble(o, "lat", "latitude");
                lon = firstDouble(o, "lon", "lng", "longitude");
            }
            if (!Double.isFinite(lat) || !Double.isFinite(lon) || lat < -90 || lat > 90 || lon < -180 || lon > 180) return null;
            out.add(new double[]{lat, lon});
        }
        return out.size() >= 3 ? out.toArray(new double[0][]) : null;
    }

    private static int[] parseSpecies(Object raw) {
        if (!(raw instanceof JSONArray)) return new int[0];
        JSONArray array = (JSONArray) raw;
        LinkedHashSet<Integer> ids = new LinkedHashSet<>();
        int limit = Math.min(array.length(), MAX_SPECIES);
        for (int i = 0; i < limit; i++) {
            Object item = array.opt(i);
            double value = Double.NaN;
            if (item instanceof Number) {
                value = ((Number) item).doubleValue();
            } else if (item instanceof String) {
                try { value = Double.parseDouble(((String) item).trim()); } catch (NumberFormatException ignored) { }
            } else if (item instanceof JSONObject) {
                JSONObject o = (JSONObject) item;
                value = firstDouble(o, "pokemon_id", "id", "dex");
            }
            if (Double.isFinite(value) && Math.floor(value) == value && value >= 1 && value <= MAX_DEX) ids.add((int) value);
        }
        int[] out = new int[ids.size()];
        int index = 0;
        for (Integer id : ids) out[index++] = id;
        return out;
    }

    private static double parseRate(JSONObject item) {
        double rate = firstDouble(item, "spawn_rate", "spawnRate", "rate");
        if (!Double.isFinite(rate) || rate <= 0) return 0;
        if (rate > 1 && rate <= 100) rate /= 100; // percentage
        return Math.min(1, rate);
    }

    private static double firstDouble(JSONObject object, String... keys) {
        for (String key : keys) {
            Object value = object.opt(key);
            if (value instanceof Number) return ((Number) value).doubleValue();
            if (value instanceof String) {
                try { return Double.parseDouble(((String) value).trim()); } catch (NumberFormatException ignored) { }
            }
        }
        return Double.NaN;
    }

    private static String text(JSONObject object, String key) {
        Object value = object.opt(key);
        if (!(value instanceof String)) return "";
        return limit(((String) value).replaceAll("[\\p{Cntrl}]", " ").trim(), NAME_LIMIT);
    }

    private static String limit(String value, int maximum) {
        return value.length() > maximum ? value.substring(0, maximum) : value;
    }

    private static byte[] readBounded(InputStream input) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (out.size() + count > MAX_BYTES) throw new IOException("Nest response is too large.");
            out.write(buffer, 0, count);
        }
        return out.toByteArray();
    }
}
