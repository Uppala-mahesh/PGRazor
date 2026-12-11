package dev.pgrazor;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Opt-in OpenStreetMap park/grass areas for the world map, loaded from the public Overpass API.
 * Queries are bounded to the visible viewport, cached on disk, and paced with a shared backoff so a
 * busy or offline service never blocks the map or turns into a retry loop.
 */
final class OverpassParkOverlay {
    static final String ENDPOINT = "https://overpass-api.de/api/interpreter";
    static final int MAX_BYTES = 8 * 1024 * 1024;
    static final int MAX_AREAS = 400;
    static final int MAX_POINTS_PER_WAY = 4000;
    static final int MAX_TOTAL_POINTS = 80000;
    static final double MAX_SPAN_DEGREES = 0.75;
    static final double MAX_AREA_DEGREES = 0.20;
    private static final long CACHE_TTL = 7L * 24 * 60 * 60 * 1000;
    private static final int CACHE_FILES = 96;
    private static final String USER_AGENT = "PGRazor-Map/1.0 (+https://github.com/jpitty03/PGRazor)";

    // One pause for every overlay instance: Overpass etiquette is per client, not per map.
    private static volatile long quietUntilNanos;

    private final File cacheDirectory;
    private final Executor main;
    private final Runnable onChange;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private volatile double[] viewport;
    private volatile List<double[][]> polygons = Collections.emptyList();
    private volatile boolean enabled, closed;
    private volatile int generation;
    private ScheduledFuture<?> timer;

    OverpassParkOverlay(File cacheDirectory, Executor main, Runnable onChange) {
        this.cacheDirectory = cacheDirectory;
        this.main = main;
        this.onChange = onChange;
    }

    List<double[][]> polygons() { return polygons; }

    void setEnabled(boolean on) {
        if (closed) return;
        enabled = on;
        generation++;
        if (!on) {
            polygons = Collections.emptyList();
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
        if (enabled) schedule(600);
    }

    private void schedule(long delayMillis) {
        synchronized (this) {
            if (closed) return;
            if (timer != null) timer.cancel(false);
            timer = scheduler.schedule(this::attempt, delayMillis, TimeUnit.MILLISECONDS);
        }
    }

    private void attempt() {
        if (closed || !enabled) return;
        double[] bounds = viewport;
        if (bounds == null) return;
        final int revision = generation;
        final double[] expanded = expand(bounds[0], bounds[1], bounds[2], bounds[3]);
        if (expanded == null || !validBounds(expanded[0], expanded[1], expanded[2], expanded[3])) {
            main.execute(() -> {
                if (closed || !enabled || revision != generation) return;
                polygons = Collections.emptyList();
                onChange.run();
            });
            return;
        }
        final String key = cacheKey(expanded[0], expanded[1], expanded[2], expanded[3]);
        worker.execute(() -> {
            List<double[][]> result;
            try {
                result = load(key, expanded);
            } catch (IOException | RuntimeException error) {
                result = Collections.emptyList();
            }
            final List<double[][]> loaded = result;
            main.execute(() -> {
                if (closed || !enabled || revision != generation) return;
                polygons = loaded;
                onChange.run();
            });
        });
    }

    private List<double[][]> load(String key, double[] bounds) throws IOException {
        String cached = readCache(key);
        if (cached != null) {
            try {
                return parse(cached);
            } catch (IOException invalid) {
                deleteCache(key);
            }
        }
        if (System.nanoTime() < quietUntilNanos) throw new IOException("Overpass paused");
        String query = query(bounds[0], bounds[1], bounds[2], bounds[3]);
        byte[] body = ("data=" + URLEncoder.encode(query, "UTF-8")).getBytes(StandardCharsets.UTF_8);
        HttpURLConnection http = (HttpURLConnection) new URL(ENDPOINT).openConnection();
        try {
            http.setRequestMethod("POST");
            http.setConnectTimeout(10000);
            http.setReadTimeout(30000);
            http.setInstanceFollowRedirects(false);
            http.setDoOutput(true);
            http.setFixedLengthStreamingMode(body.length);
            http.setRequestProperty("User-Agent", USER_AGENT);
            http.setRequestProperty("Accept", "application/json");
            http.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            try (OutputStream out = http.getOutputStream()) { out.write(body); }
            int code = http.getResponseCode();
            if (code == 429 || code >= 500) {
                long delay = backoffMillis(code, http.getHeaderField("Retry-After"));
                if (delay > 0) {
                    synchronized (OverpassParkOverlay.class) {
                        long until = System.nanoTime() + delay * 1_000_000L;
                        if (until > quietUntilNanos) quietUntilNanos = until;
                    }
                }
                throw new IOException("Overpass HTTP " + code);
            }
            if (code != 200) throw new IOException("Overpass HTTP " + code);
            if (http.getContentLength() > MAX_BYTES) throw new IOException("Overpass response too large");
            byte[] bytes;
            try (InputStream input = http.getInputStream()) { bytes = readBounded(input); }
            String text = new String(bytes, StandardCharsets.UTF_8);
            List<double[][]> polygons = parse(text);
            writeCache(key, text);
            return polygons;
        } finally {
            http.disconnect();
        }
    }

    /** Overpass QL for both tags in the visible box, with full member geometry. */
    static String query(double south, double west, double north, double east) {
        String box = String.format(Locale.US, "%.5f,%.5f,%.5f,%.5f", south, west, north, east);
        return "[out:json][timeout:25];(way[\"leisure\"=\"park\"](" + box + ");"
            + "way[\"landuse\"=\"grass\"](" + box + ");"
            + "relation[\"leisure\"=\"park\"](" + box + ");"
            + "relation[\"landuse\"=\"grass\"](" + box + "););out geom;";
    }

    /** Ways and relation outer members become polygons of {latitude, longitude} rings. */
    static List<double[][]> parse(String json) throws IOException {
        try {
            JSONArray elements = new JSONObject(json).optJSONArray("elements");
            if (elements == null) throw new IOException("Invalid Overpass response");
            List<double[][]> polygons = new ArrayList<>();
            long[] points = {0};
            for (int i = 0; i < elements.length() && polygons.size() < MAX_AREAS; i++) {
                JSONObject element = elements.optJSONObject(i);
                if (element == null) continue;
                String type = element.optString("type", "");
                if ("way".equals(type)) {
                    addGeometry(polygons, element.optJSONArray("geometry"), points);
                } else if ("relation".equals(type)) {
                    JSONArray members = element.optJSONArray("members");
                    if (members == null) continue;
                    for (int m = 0; m < members.length() && polygons.size() < MAX_AREAS; m++) {
                        JSONObject member = members.optJSONObject(m);
                        if (member == null || !"way".equals(member.optString("type", ""))) continue;
                        // Inner rings are holes; the overlay fills only the outer park shape.
                        if ("inner".equals(member.optString("role", ""))) continue;
                        addGeometry(polygons, member.optJSONArray("geometry"), points);
                    }
                }
            }
            return Collections.unmodifiableList(polygons);
        } catch (JSONException error) {
            throw new IOException("Invalid Overpass response", error);
        }
    }

    private static void addGeometry(List<double[][]> out, JSONArray geometry, long[] points) {
        if (geometry == null) return;
        List<double[]> ring = new ArrayList<>();
        for (int i = 0; i < geometry.length() && ring.size() < MAX_POINTS_PER_WAY
            && points[0] < MAX_TOTAL_POINTS; i++) {
            JSONObject node = geometry.optJSONObject(i);
            if (node == null) continue;
            double latitude = node.optDouble("lat", Double.NaN);
            double longitude = node.optDouble("lon", Double.NaN);
            if (!validCoordinate(latitude, longitude)) continue;
            if (!ring.isEmpty()) {
                double[] last = ring.get(ring.size() - 1);
                if (Math.abs(last[0] - latitude) < 1e-12 && Math.abs(last[1] - longitude) < 1e-12) continue;
            }
            ring.add(new double[] {latitude, longitude});
            points[0]++;
        }
        if (ring.size() > 1) {
            double[] first = ring.get(0), last = ring.get(ring.size() - 1);
            if (Math.abs(first[0] - last[0]) < 1e-12 && Math.abs(first[1] - last[1]) < 1e-12) {
                ring.remove(ring.size() - 1);
            }
        }
        if (ring.size() >= 3) out.add(ring.toArray(new double[ring.size()][]));
    }

    static boolean validCoordinate(double latitude, double longitude) {
        return Double.isFinite(latitude) && Double.isFinite(longitude)
            && Math.abs(latitude) <= 90 && Math.abs(longitude) <= 180;
    }

    /** A viewport small enough for one Overpass request; the antimeridian is skipped. */
    static boolean validBounds(double south, double west, double north, double east) {
        if (!validCoordinate(south, west) || !validCoordinate(north, east)) return false;
        if (!(south < north) || !(west < east)) return false;
        double latitudeSpan = north - south, longitudeSpan = east - west;
        return latitudeSpan <= MAX_SPAN_DEGREES && longitudeSpan <= MAX_SPAN_DEGREES
            && latitudeSpan * longitudeSpan <= MAX_AREA_DEGREES;
    }

    /** Round the query outward to 0.001 degrees so small pans reuse the same cached response. */
    static double[] expand(double south, double west, double north, double east) {
        if (!validCoordinate(south, west) || !validCoordinate(north, east)) return null;
        double lowLat = Math.max(-90, Math.floor(south * 1000) / 1000);
        double highLat = Math.min(90, Math.ceil(north * 1000) / 1000);
        double lowLng = Math.max(-180, Math.floor(west * 1000) / 1000);
        double highLng = Math.min(180, Math.ceil(east * 1000) / 1000);
        if (!(lowLat < highLat)) highLat = Math.min(90, lowLat + 0.001);
        if (!(lowLng < highLng)) highLng = Math.min(180, lowLng + 0.001);
        if (!(lowLat < highLat) || !(lowLng < highLng)) return null;
        return new double[] {lowLat, lowLng, highLat, highLng};
    }

    static String cacheKey(double south, double west, double north, double east) {
        return String.format(Locale.US, "%.3f_%.3f_%.3f_%.3f", south, west, north, east);
    }

    static long backoffMillis(int code, String retryAfter) {
        if (code == 429) {
            long seconds = 60;
            if (retryAfter != null) {
                try {
                    seconds = Long.parseLong(retryAfter.trim());
                } catch (NumberFormatException ignored) {
                    // HTTP-date Retry-After values keep the conservative default.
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
            if (Thread.currentThread().isInterrupted()) throw new IOException("Parks cancelled");
            if (System.nanoTime() - started > 30_000_000_000L) throw new IOException("Overpass timed out");
            if (out.size() + count > MAX_BYTES) throw new IOException("Overpass response too large");
            out.write(buffer, 0, count);
        }
        return out.toByteArray();
    }

    private String readCache(String key) {
        File file = new File(cacheDirectory, key + ".json");
        if (!file.isFile()) return null;
        if (System.currentTimeMillis() - file.lastModified() > CACHE_TTL || file.length() > MAX_BYTES) {
            file.delete();
            return null;
        }
        try (InputStream input = new FileInputStream(file)) {
            return new String(readBounded(input), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException error) {
            file.delete();
            return null;
        }
    }

    private void writeCache(String key, String text) {
        try {
            if (!cacheDirectory.isDirectory() && !cacheDirectory.mkdirs()) return;
            byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
            if (bytes.length > MAX_BYTES) return;
            File file = new File(cacheDirectory, key + ".json");
            File temporary = new File(cacheDirectory, key + ".part");
            try (OutputStream out = new FileOutputStream(temporary)) { out.write(bytes); }
            if (file.exists()) file.delete();
            if (!temporary.renameTo(file)) temporary.delete();
            trimCache();
        } catch (IOException | RuntimeException ignored) {
            // Parks are optional; a cache failure must not affect the map.
        }
    }

    private void deleteCache(String key) {
        new File(cacheDirectory, key + ".json").delete();
    }

    private void trimCache() {
        File[] files = cacheDirectory.listFiles();
        if (files == null) return;
        long now = System.currentTimeMillis();
        for (File file : files) {
            if (now - file.lastModified() > CACHE_TTL) file.delete();
        }
        files = cacheDirectory.listFiles();
        if (files == null || files.length <= CACHE_FILES) return;
        Arrays.sort(files, Comparator.comparingLong(File::lastModified));
        for (int i = 0; i < files.length - CACHE_FILES; i++) files[i].delete();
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
