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
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Iterator;
import java.util.Set;
import java.util.TreeSet;

/**
 * The current park-nesting species pool published by PoGoAPI.
 *
 * <p>The pool changes only when the game rotates its nesting species, so the response is cached on
 * disk for 24 hours and revalidated with an {@code ETag} after that. A positive result is also kept
 * in memory for the rest of the 24-hour window. The cache is bounded to 1 MiB and every request uses
 * 8-second connect/read timeouts.
 *
 * <p>Failure is deliberately silent for callers: an unreachable service, a malformed or oversized
 * payload, or a missing cache directory yields an empty pool. Nothing here throws to the UI, and no
 * method touches Android or the main thread. {@link #nestingDex()} may perform one bounded network
 * request, so call it from a worker thread.
 */
public final class PogoApiNesting {
    /** The public PoGoAPI endpoint for the nesting pool. */
    public static final String SOURCE = "https://pogoapi.net/api/v1/nesting_pokemon.json";
    /** How long a fetched pool stays authoritative before an ETag revalidation. */
    public static final long TTL_MS = 24L * 60L * 60L * 1000L;
    /** Hard cap for the download and for the cached body. */
    public static final int MAX_BYTES = 1024 * 1024;
    public static final int TIMEOUT_MS = 8000;
    static final String CACHE_FILE = "nesting_pokemon.cache";
    private static final String HEADER = "PGRN1";
    /** Regional dex values above the current National Dex are rejected rather than guessed at. */
    private static final int MAX_DEX = 2000;

    /** Injectable clock so the 24-hour window can be exercised without waiting. */
    interface Clock {
        long now();
    }

    private static final Clock SYSTEM_CLOCK = System::currentTimeMillis;

    /** Injectable transport so tests can simulate a slow fetch without any network. */
    interface Fetcher {
        Fetched fetch(String knownEtag);
    }

    static volatile Fetcher fetcher = PogoApiNesting::fetchHttp;

    /** Held only while a genuine miss downloads; fresh memory/disk hits never take it. */
    private static final Object FETCH_LOCK = new Object();
    private static final Set<Integer> EMPTY = Collections.emptySet();

    private static volatile File directory;
    private static volatile long ttl = TTL_MS;
    private static volatile Clock clock = SYSTEM_CLOCK;
    private static volatile Set<Integer> memory = EMPTY;
    private static volatile long memoryAt;
    private static volatile boolean hasMemory;

    private PogoApiNesting() {}

    /** Points the disk cache at the app's private cache directory. Safe to call repeatedly. */
    public static void install(File cacheDirectory) {
        install(cacheDirectory, TTL_MS, SYSTEM_CLOCK);
    }

    /** Test seam: also controls the TTL and the clock. */
    static void install(File cacheDirectory, long ttlMillis, Clock time) {
        directory = cacheDirectory;
        ttl = ttlMillis > 0 ? ttlMillis : TTL_MS;
        clock = time != null ? time : SYSTEM_CLOCK;
        memory = EMPTY;
        memoryAt = 0;
        hasMemory = false;
    }

    /** The nesting species dex numbers, sorted and unmodifiable; empty when unavailable. */
    public static Set<Integer> nestingDex() {
        long now = clock.now();
        if (hasMemory && fresh(memoryAt, now, ttl)) return memory;
        File folder = directory;
        if (folder == null) return EMPTY;

        Cached cached = readCache(folder);
        if (cached != null && fresh(cached.fetchedAt, now, ttl)) {
            memory = cached.dex;
            memoryAt = cached.fetchedAt;
            hasMemory = true;
            return memory;
        }

        synchronized (FETCH_LOCK) {
            long recheck = clock.now();
            if (hasMemory && fresh(memoryAt, recheck, ttl)) return memory;
            Fetched fetched = fetcher.fetch(cached == null ? "" : cached.etag);
            if (fetched == null) return EMPTY;
            long fetchedAt = clock.now();
            if (fetched.notModified) {
                if (cached == null) return EMPTY;
                writeCache(folder, fetchedAt, cached.etag, cached.body);
                memory = cached.dex;
                memoryAt = fetchedAt;
                hasMemory = true;
                return memory;
            }
            String body = new String(fetched.body, StandardCharsets.UTF_8);
            Set<Integer> dex = parse(body);
            if (dex.isEmpty()) return EMPTY;
            writeCache(folder, fetchedAt, fetched.etag, body);
            memory = dex;
            memoryAt = fetchedAt;
            hasMemory = true;
            return memory;
        }
    }

    /** True when {@code dex} is part of the current nesting pool. */
    public static boolean isEligible(int dex) {
        return dex > 0 && dex <= MAX_DEX && nestingDex().contains(dex);
    }

    /** The TTL comparison used for both memory and disk entries; a fresh entry is strictly younger. */
    static boolean fresh(long fetchedAt, long now, long window) {
        return fetchedAt > 0 && now >= fetchedAt && now - fetchedAt < window;
    }

    // ------------------------------------------------------------------ parsing

    /**
     * Reads either PoGoAPI's array of {@code pokemon_id} objects, a bare array of ids, or an object
     * containing such an array. Unknown/malformed entries are skipped; a bad payload yields an empty
     * set instead of an exception.
     */
    static Set<Integer> parse(String json) {
        if (json == null) return EMPTY;
        TreeSet<Integer> dex = new TreeSet<>();
        try {
            String text = json.trim();
            if (text.startsWith("[")) {
                addAll(new JSONArray(text), dex);
            } else {
                JSONObject root = new JSONObject(text);
                JSONArray array = root.optJSONArray("nesting_pokemon");
                if (array == null) array = root.optJSONArray("pokemon");
                if (array == null) array = root.optJSONArray("data");
                if (array != null) {
                    addAll(array, dex);
                } else {
                    // A map keyed by dex number is accepted too.
                    for (Iterator<String> keys = root.keys(); keys.hasNext(); ) addId(keys.next(), dex);
                }
            }
        } catch (JSONException | RuntimeException ignored) {
            // Empty pool: callers treat an unknown pool as "nothing to filter".
        }
        return dex.isEmpty() ? EMPTY : Collections.unmodifiableSet(dex);
    }

    private static void addAll(JSONArray array, Set<Integer> out) {
        int limit = Math.min(array.length(), 4096);
        for (int i = 0; i < limit; i++) {
            Object item = array.opt(i);
            if (item instanceof JSONObject) {
                JSONObject o = (JSONObject) item;
                addId(o.opt("pokemon_id"), out);
                addId(o.opt("id"), out);
                addId(o.opt("dex"), out);
            } else {
                addId(item, out);
            }
        }
    }

    private static void addId(Object value, Set<Integer> out) {
        if (value instanceof Number) {
            double number = ((Number) value).doubleValue();
            if (Double.isFinite(number) && Math.floor(number) == number) addDex((int) number, out);
        } else if (value instanceof String) {
            addId((String) value, out);
        }
    }

    private static void addId(String value, Set<Integer> out) {
        if (value == null) return;
        try {
            addDex(Integer.parseInt(value.trim()), out);
        } catch (NumberFormatException ignored) {
            // Not a dex number (for example a name key).
        }
    }

    private static void addDex(int dex, Set<Integer> out) {
        if (dex > 0 && dex <= MAX_DEX) out.add(dex);
    }

    // ------------------------------------------------------------------ disk cache

    private static final class Cached {
        final long fetchedAt;
        final String etag;
        final String body;
        final Set<Integer> dex;

        Cached(long fetchedAt, String etag, String body, Set<Integer> dex) {
            this.fetchedAt = fetchedAt;
            this.etag = etag;
            this.body = body;
            this.dex = dex;
        }
    }

    private static Cached readCache(File folder) {
        File file = new File(folder, CACHE_FILE);
        if (!file.isFile() || file.length() <= 0 || file.length() > MAX_BYTES + 128) return null;
        try (InputStream in = new FileInputStream(file)) {
            String text = new String(readBounded(in, MAX_BYTES + 128), StandardCharsets.UTF_8);
            int first = text.indexOf('\n');
            if (first < 0 || !HEADER.equals(text.substring(0, first))) return null;
            int second = text.indexOf('\n', first + 1);
            if (second < 0) return null;
            long fetchedAt;
            try {
                fetchedAt = Long.parseLong(text.substring(first + 1, second).trim());
            } catch (NumberFormatException e) {
                return null;
            }
            int third = text.indexOf('\n', second + 1);
            if (third < 0) return null;
            String etag = text.substring(second + 1, third).trim();
            String body = text.substring(third + 1);
            if (body.isEmpty() || body.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) return null;
            Set<Integer> dex = parse(body);
            if (dex.isEmpty()) return null;
            return new Cached(fetchedAt, etag, body, dex);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    static boolean writeCache(File folder, long fetchedAt, String etag, String body) {
        if (folder == null || body == null) return false;
        byte[] payload = body.getBytes(StandardCharsets.UTF_8);
        if (payload.length == 0 || payload.length > MAX_BYTES) return false;
        File temporary = new File(folder, CACHE_FILE + ".part");
        File file = new File(folder, CACHE_FILE);
        try {
            if (!folder.isDirectory() && !folder.mkdirs() && !folder.isDirectory()) return false;
            String header = HEADER + "\n" + fetchedAt + "\n" + (etag == null ? "" : etag) + "\n";
            try (FileOutputStream out = new FileOutputStream(temporary)) {
                out.write(header.getBytes(StandardCharsets.UTF_8));
                out.write(payload);
            }
            if (file.exists() && !file.delete()) {
                temporary.delete();
                return false;
            }
            if (!temporary.renameTo(file)) {
                temporary.delete();
                return false;
            }
            return true;
        } catch (IOException e) {
            temporary.delete();
            return false;
        }
    }

    // ------------------------------------------------------------------ transport

    static final class Fetched {
        final byte[] body;
        final String etag;
        final boolean notModified;

        Fetched(byte[] body, String etag, boolean notModified) {
            this.body = body;
            this.etag = etag;
            this.notModified = notModified;
        }

        static Fetched notModified() {
            return new Fetched(new byte[0], "", true);
        }
    }

    static Fetched fetchHttp(String knownEtag) {
        HttpURLConnection http = null;
        try {
            URL url = new URL(SOURCE);
            http = (HttpURLConnection) url.openConnection();
            http.setConnectTimeout(TIMEOUT_MS);
            http.setReadTimeout(TIMEOUT_MS);
            http.setInstanceFollowRedirects(false);
            http.setRequestProperty("Accept", "application/json");
            http.setRequestProperty("User-Agent", "PGRazor-Nesting/1.0 (+https://github.com/jpitty03/PGRazor)");
            if (knownEtag != null && !knownEtag.isEmpty()) http.setRequestProperty("If-None-Match", knownEtag);
            int code = http.getResponseCode();
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED) return Fetched.notModified();
            if (code != HttpURLConnection.HTTP_OK) return null;
            if (http.getContentLengthLong() > MAX_BYTES) return null;
            byte[] body;
            try (InputStream in = http.getInputStream()) {
                body = readBounded(in, MAX_BYTES);
            }
            if (body.length == 0) return null;
            String etag = http.getHeaderField("ETag");
            return new Fetched(body, etag == null ? "" : etag.trim(), false);
        } catch (IOException | RuntimeException e) {
            return null;
        } finally {
            if (http != null) {
                try {
                    http.disconnect();
                } catch (RuntimeException ignored) {
                    // Disconnecting a failed connection has nothing left to report.
                }
            }
        }
    }

    private static byte[] readBounded(InputStream input, int limit) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (out.size() + count > limit) throw new IOException("Nesting payload is too large.");
            out.write(buffer, 0, count);
        }
        return out.toByteArray();
    }
}
