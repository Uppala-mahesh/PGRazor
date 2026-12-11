package dev.pgrazor;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Opt-in ReactMap (Golbat) points of interest for the world map.
 *
 * <p>The configured base URL is queried through ReactMap's GraphQL endpoint for the visible bounding
 * box: PokéStops, Gyms, spawnpoints, routes and Power Spots (ReactMap's stations). A bearer token is
 * optional. The client is deliberately fail-soft: an unconfigured, offline or erroring server simply
 * yields no markers and leaves the OpenStreetMap tile layer untouched. All network work happens on a
 * private worker, and the caller must run {@link #testConnection} off the UI thread too.
 */
final class ReactMapClient {
    static final String SCOPE = "pgrazor-reactmap", PREF_URL = "url", PREF_TOKEN = "token";
    static final int MAX_BYTES = 4 * 1024 * 1024;
    static final int MAX_POIS = 3000;
    static final int MAX_ROUTE_POINTS = 600;
    static final double MAX_SPAN_DEGREES = 3.0;
    static final double MAX_AREA_DEGREES = 9.0;
    private static final String USER_AGENT = "PGRazor-Map/1.0 (+https://github.com/jpitty03/PGRazor)";

    // A 429/5xx pause is shared by every map instance, like Overpass etiquette.
    private static volatile long quietUntilNanos;

    /** One map marker, or a route polyline with its own point list. */
    static final class Poi {
        final String kind, label;
        final double latitude, longitude;
        /** Route vertices as {latitude, longitude}; null for point markers. */
        final double[][] path;

        Poi(String kind, String label, double latitude, double longitude, double[][] path) {
            this.kind = kind; this.label = label;
            this.latitude = latitude; this.longitude = longitude; this.path = path;
        }
    }

    private final Executor main;
    private final Runnable onChange;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private volatile double[] viewport;
    private volatile List<Poi> pois = Collections.emptyList();
    private volatile String baseUrl = "", bearerToken = "";
    private volatile boolean enabled, closed;
    private volatile int generation;
    private ScheduledFuture<?> timer;

    ReactMapClient(Executor main, Runnable onChange) {
        this.main = main;
        this.onChange = onChange;
    }

    /** Base URL and token from preferences; invalid values disable the layer instead of failing. */
    void configure(String url, String token) {
        if (closed) return;
        String normalized = normalizeUrl(url);
        String safeToken = normalizeToken(token);
        baseUrl = normalized == null ? "" : normalized;
        bearerToken = safeToken == null ? "" : safeToken;
        generation++;
        pois = Collections.emptyList();
        if (enabled) schedule(0);
        else onChange.run();
    }

    List<Poi> pois() { return pois; }

    void setEnabled(boolean on) {
        if (closed) return;
        enabled = on;
        generation++;
        if (!on) {
            pois = Collections.emptyList();
            onChange.run();
            return;
        }
        schedule(0);
    }

    /** Latest visible bounds; requests are debounced until the map settles. */
    void setViewport(double south, double west, double north, double east) {
        if (closed) return;
        viewport = new double[] {south, west, north, east};
        generation++;
        if (enabled) schedule(650);
    }

    private void schedule(long delayMillis) {
        synchronized (this) {
            if (closed) return;
            if (timer != null) timer.cancel(false);
            timer = scheduler.schedule(this::attempt, delayMillis, TimeUnit.MILLISECONDS);
        }
    }

    private void attempt() {
        if (closed || !enabled || baseUrl.isEmpty()) return;
        final double[] bounds = viewport;
        final int revision = generation;
        if (bounds == null || !validBounds(bounds[0], bounds[1], bounds[2], bounds[3])) {
            main.execute(() -> {
                if (closed || !enabled || revision != generation) return;
                pois = Collections.emptyList();
                onChange.run();
            });
            return;
        }
        worker.execute(() -> {
            List<Poi> loaded = Collections.emptyList();
            try {
                loaded = load(baseUrl, bearerToken, bounds);
            } catch (IOException | RuntimeException ignored) {
                // Offline or rejected: keep the ordinary OSM tiles and draw no ReactMap markers.
            }
            final List<Poi> result = loaded;
            main.execute(() -> {
                if (closed || !enabled || revision != generation) return;
                pois = result;
                onChange.run();
            });
        });
    }

    private List<Poi> load(String base, String token, double[] bounds) throws IOException {
        try {
            JSONObject variables = new JSONObject();
            variables.put("minLat", bounds[0]);
            variables.put("minLon", bounds[1]);
            variables.put("maxLat", bounds[2]);
            variables.put("maxLon", bounds[3]);
            variables.put("filters", new JSONObject());
            JSONObject body = new JSONObject();
            body.put("query", query());
            body.put("variables", variables);
            return parse(request(base, token, body.toString()));
        } catch (JSONException error) {
            throw new IOException("Invalid ReactMap request", error);
        }
    }

    private static String request(String base, String token, String body) throws IOException {
        if (System.nanoTime() < quietUntilNanos) throw new IOException("ReactMap paused");
        HttpURLConnection http = (HttpURLConnection) new URL(endpoint(base)).openConnection();
        try {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            http.setRequestMethod("POST");
            http.setConnectTimeout(10000);
            http.setReadTimeout(20000);
            http.setInstanceFollowRedirects(false);
            http.setDoOutput(true);
            http.setFixedLengthStreamingMode(bytes.length);
            http.setRequestProperty("User-Agent", USER_AGENT);
            http.setRequestProperty("Accept", "application/json");
            http.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            String safeToken = normalizeToken(token);
            if (safeToken != null && !safeToken.isEmpty()) {
                http.setRequestProperty("Authorization", "Bearer " + safeToken);
            }
            try (OutputStream out = http.getOutputStream()) { out.write(bytes); }
            int code = http.getResponseCode();
            if (code == 401 || code == 403) throw new IOException("ReactMap rejected the token");
            if (code == 429 || code >= 500) {
                long delay = backoffMillis(code, http.getHeaderField("Retry-After"));
                if (delay > 0) {
                    synchronized (ReactMapClient.class) {
                        long until = System.nanoTime() + delay * 1_000_000L;
                        if (until > quietUntilNanos) quietUntilNanos = until;
                    }
                }
                throw new IOException("ReactMap HTTP " + code);
            }
            if (code != 200) throw new IOException("ReactMap HTTP " + code);
            if (http.getContentLength() > MAX_BYTES) throw new IOException("ReactMap response too large");
            try (InputStream input = http.getInputStream()) {
                return new String(readBounded(input), StandardCharsets.UTF_8);
            }
        } finally {
            http.disconnect();
        }
    }

    /** GraphQL query for every POI category the map understands, bounded by the viewport. */
    static String query() {
        return "query PGRazorMap($minLat:Float!,$minLon:Float!,$maxLat:Float!,$maxLon:Float!,$filters:JSON) {"
            + " pokestops(minLat:$minLat,minLon:$minLon,maxLat:$maxLat,maxLon:$maxLon,filters:$filters) { id name lat lon }"
            + " gyms(minLat:$minLat,minLon:$minLon,maxLat:$maxLat,maxLon:$maxLon,filters:$filters) { id name lat lon }"
            + " spawnpoints(minLat:$minLat,minLon:$minLon,maxLat:$maxLat,maxLon:$maxLon,filters:$filters) { id lat lon }"
            + " routes(minLat:$minLat,minLon:$minLon,maxLat:$maxLat,maxLon:$maxLon,filters:$filters)"
            + " { id name start_lat start_lon end_lat end_lon waypoints { lat_degrees lng_degrees } }"
            + " stations(minLat:$minLat,minLon:$minLon,maxLat:$maxLat,maxLon:$maxLon,filters:$filters) { id name lat lon }"
            + " }";
    }

    /** Parses a GraphQL envelope ({@code data}) or a plain REST-shaped object. */
    static List<Poi> parse(String json) throws IOException {
        try {
            JSONObject root = new JSONObject(json);
            JSONObject data = root.optJSONObject("data");
            JSONObject source = data == null ? root : data;
            List<Poi> out = new ArrayList<>();
            Set<String> seen = new LinkedHashSet<>();
            add(source, "pokestops", "pokestop", "PokéStop", out, seen);
            add(source, "gyms", "gym", "Gym", out, seen);
            add(source, "spawnpoints", "spawnpoint", "Spawn", out, seen);
            add(source, "routes", "route", "Route", out, seen);
            add(source, "stations", "station", "Power Spot", out, seen);
            // Older ReactMap/Golbat deployments expose Power Spots under these names.
            add(source, "powerspots", "station", "Power Spot", out, seen);
            add(source, "power_spots", "station", "Power Spot", out, seen);
            add(source, "powerSpots", "station", "Power Spot", out, seen);
            return Collections.unmodifiableList(out);
        } catch (JSONException error) {
            throw new IOException("Invalid ReactMap response", error);
        }
    }

    private static void add(JSONObject source, String key, String kind, String fallback,
                            List<Poi> out, Set<String> seen) {
        JSONArray array = source.optJSONArray(key);
        if (array == null) return;
        for (int i = 0; i < array.length() && out.size() < MAX_POIS; i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            double[][] path = "route".equals(kind) ? routePath(item) : null;
            double latitude = number(item, "lat", "latitude");
            double longitude = number(item, "lon", "lng", "longitude");
            if ((!validCoordinate(latitude, longitude)) && path != null) {
                latitude = path[0][0];
                longitude = path[0][1];
            }
            if (!validCoordinate(latitude, longitude)) continue;
            String label = text(item, "name");
            if (label.isEmpty()) label = text(item, "id");
            if (label.isEmpty()) label = fallback;
            String identity = kind + "|" + String.format(Locale.US, "%.6f,%.6f", latitude, longitude)
                + "|" + label;
            if (!seen.add(identity)) continue;
            out.add(new Poi(kind, label, latitude, longitude, path));
        }
    }

    private static double[][] routePath(JSONObject item) {
        List<double[]> points = new ArrayList<>();
        JSONArray waypoints = item.optJSONArray("waypoints");
        if (waypoints != null) {
            for (int i = 0; i < waypoints.length() && points.size() < MAX_ROUTE_POINTS; i++) {
                JSONObject point = waypoints.optJSONObject(i);
                if (point == null) continue;
                addPoint(points, number(point, "lat_degrees", "lat", "latitude"),
                    number(point, "lng_degrees", "lon", "lng", "longitude"));
            }
        }
        if (points.size() < 2) {
            points.clear();
            decodeCoordinates(item.optJSONArray("coordinates"), points);
        }
        if (points.size() < 2) {
            points.clear();
            decodeCoordinates(item.optJSONArray("path"), points);
        }
        if (points.size() < 2) {
            points.clear();
            addPoint(points, number(item, "start_lat", "startLatitude"),
                number(item, "start_lon", "startLng", "startLongitude"));
            addPoint(points, number(item, "end_lat", "endLatitude"),
                number(item, "end_lon", "endLng", "endLongitude"));
        }
        return points.size() >= 2 ? points.toArray(new double[points.size()][]) : null;
    }

    /** Accepts both {lat,lon} objects and GeoJSON-style [longitude, latitude] pairs. */
    private static void decodeCoordinates(JSONArray array, List<double[]> points) {
        if (array == null) return;
        for (int i = 0; i < array.length() && points.size() < MAX_ROUTE_POINTS; i++) {
            JSONObject object = array.optJSONObject(i);
            if (object != null) {
                addPoint(points, number(object, "lat_degrees", "lat", "latitude"),
                    number(object, "lng_degrees", "lon", "lng", "longitude"));
                continue;
            }
            JSONArray pair = array.optJSONArray(i);
            if (pair == null || pair.length() < 2) continue;
            addPoint(points, pair.optDouble(1, Double.NaN), pair.optDouble(0, Double.NaN));
        }
    }

    private static void addPoint(List<double[]> points, double latitude, double longitude) {
        if (validCoordinate(latitude, longitude)) points.add(new double[] {latitude, longitude});
    }

    static boolean validCoordinate(double latitude, double longitude) {
        return Double.isFinite(latitude) && Double.isFinite(longitude)
            && Math.abs(latitude) <= 90 && Math.abs(longitude) <= 180;
    }

    /** ReactMap requests stay moderate; the antimeridian is skipped rather than split. */
    static boolean validBounds(double south, double west, double north, double east) {
        if (!validCoordinate(south, west) || !validCoordinate(north, east)) return false;
        if (!(south < north) || !(west < east)) return false;
        double latitudeSpan = north - south, longitudeSpan = east - west;
        return latitudeSpan <= MAX_SPAN_DEGREES && longitudeSpan <= MAX_SPAN_DEGREES
            && latitudeSpan * longitudeSpan <= MAX_AREA_DEGREES;
    }

    static String endpoint(String base) {
        String normalized = normalizeUrl(base);
        if (normalized == null) throw new IllegalArgumentException("Invalid ReactMap URL");
        return normalized.endsWith("/graphql") ? normalized : normalized + "/graphql";
    }

    /**
     * The base URL without a trailing slash, or null when it is not acceptable. HTTPS is required
     * everywhere except plain HTTP to this device (localhost, 127.0.0.1 or [::1]).
     */
    static String normalizeUrl(String raw) {
        if (raw == null) return null;
        String value = raw.trim();
        if (value.length() < 8 || value.length() > 2048) return null;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isISOControl(c) || Character.isWhitespace(c)) return null;
        }
        try {
            URI uri = new URI(value);
            String scheme = uri.getScheme();
            if (scheme == null) return null;
            scheme = scheme.toLowerCase(Locale.US);
            String host = uri.getHost();
            if (host == null || host.isEmpty() || uri.getRawUserInfo() != null) return null;
            if (uri.getRawQuery() != null || uri.getRawFragment() != null) return null;
            boolean secure = "https".equals(scheme);
            if (!secure && !("http".equals(scheme) && localHost(host))) return null;
            int port = uri.getPort();
            if (port == 0 || port > 65535) return null;
            String path = uri.getRawPath();
            if (path == null) path = "";
            while (path.endsWith("/") && path.length() > 1) path = path.substring(0, path.length() - 1);
            if ("/".equals(path)) path = "";
            String authority = host.toLowerCase(Locale.US) + (port > 0 ? ":" + port : "");
            return scheme + "://" + authority + path;
        } catch (URISyntaxException error) {
            return null;
        }
    }

    private static boolean localHost(String host) {
        return "localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host)
            || "::1".equals(host) || "[::1]".equals(host);
    }

    /** Null when the token contains a control character or is absurdly long; empty is allowed. */
    static String normalizeToken(String raw) {
        if (raw == null) return "";
        String value = raw.trim();
        if (value.length() > 4096) return null;
        for (int i = 0; i < value.length(); i++) {
            if (Character.isISOControl(value.charAt(i))) return null;
        }
        return value;
    }

    static long backoffMillis(int code, String retryAfter) {
        if (code == 429) {
            long seconds = 60;
            if (retryAfter != null) {
                try {
                    seconds = Long.parseLong(retryAfter.trim());
                } catch (NumberFormatException ignored) {
                    // HTTP-date values keep the conservative default.
                }
            }
            return Math.max(30, Math.min(3600, seconds)) * 1000L;
        }
        return code >= 500 && code <= 599 ? 60000L : 0;
    }

    static byte[] readBounded(InputStream input) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        long started = System.nanoTime();
        while ((count = input.read(buffer)) != -1) {
            if (Thread.currentThread().isInterrupted()) throw new IOException("ReactMap cancelled");
            if (System.nanoTime() - started > 20_000_000_000L) throw new IOException("ReactMap timed out");
            if (out.size() + count > MAX_BYTES) throw new IOException("ReactMap response too large");
            out.write(buffer, 0, count);
        }
        return out.toByteArray();
    }

    private static double number(JSONObject object, String... keys) {
        for (String key : keys) {
            Object value = object.opt(key);
            if (value instanceof Number) return ((Number) value).doubleValue();
            if (value instanceof String) {
                try {
                    return Double.parseDouble(((String) value).trim());
                } catch (NumberFormatException ignored) {
                    // Try the next alias.
                }
            }
        }
        return Double.NaN;
    }

    private static String text(JSONObject object, String key) {
        Object value = object.opt(key);
        if (value == null || value == JSONObject.NULL) return "";
        String text = String.valueOf(value).replaceAll("[\\p{Cntrl}]", " ").trim();
        return text.length() > 80 ? text.substring(0, 80) : text;
    }

    /**
     * Checks the URL/token without touching the map. Synchronous; call from a worker thread and show
     * the returned message on the UI thread. Never includes the token in its result.
     */
    static String testConnection(String rawUrl, String rawToken) {
        String base = normalizeUrl(rawUrl);
        if (base == null) return "Enter a valid HTTPS URL (HTTP is allowed only for localhost).";
        String token = normalizeToken(rawToken);
        if (token == null) return "The token contains invalid characters.";
        String body;
        try {
            body = new JSONObject().put("query", "query PGRazorPing { __typename }").toString();
        } catch (JSONException error) {
            return "The connection test could not be prepared.";
        }
        try {
            String response = request(base, token, body);
            JSONObject object = new JSONObject(response);
            JSONArray errors = object.optJSONArray("errors");
            if (errors != null && errors.length() > 0) {
                return "ReactMap answered, but rejected the request. Check the URL and token.";
            }
            return "Connected to ReactMap.";
        } catch (JSONException error) {
            return "ReactMap answered with an invalid response.";
        } catch (IOException | RuntimeException error) {
            String message = error.getMessage();
            if (message == null) message = "unavailable";
            return "Connection failed: " + message + ".";
        }
    }

    void close() {
        if (closed) return;
        closed = true;
        generation++;
        synchronized (this) {
            if (timer != null) timer.cancel(false);
        }
        scheduler.shutdownNow();
        worker.shutdownNow();
    }
}
