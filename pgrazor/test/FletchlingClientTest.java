package dev.pgrazor;

import android.content.SharedPreferences;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Offline checks for the Fletchling client: scheme/host validation, bbox URLs, preference storage and
 * polygon/species parsing. The only fetch exercised is rejected before a socket is opened.
 */
public final class FletchlingClientTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static final class Prefs implements SharedPreferences {
        private final Map<String, String> values = new HashMap<>();

        public String getString(String key, String defValue) {
            String value = values.get(key);
            return value == null ? defValue : value;
        }

        public Editor edit() {
            return new Editor() {
                public Editor putString(String key, String value) {
                    values.put(key, value);
                    return this;
                }

                public void apply() { }
            };
        }
    }

    public static void main(String[] args) throws Exception {
        check(args.length == 1, "Pass the Fletchling fixture path.");
        String fixture = new String(Files.readAllBytes(Paths.get(args[0])), StandardCharsets.UTF_8);

        // --- URL policy: HTTPS anywhere, HTTP only on loopback, no credentials/query/fragment ---
        check(FletchlingClient.validBaseUrl("https://nests.example.com"), "HTTPS host is valid");
        check(FletchlingClient.validBaseUrl("https://nests.example.com/base"), "HTTPS path prefix is valid");
        check(FletchlingClient.validBaseUrl("http://localhost:8080"), "HTTP localhost is valid");
        check(FletchlingClient.validBaseUrl("http://127.0.0.1:8080/"), "HTTP 127.0.0.1 is valid");
        check(!FletchlingClient.validBaseUrl("http://nests.example.com"), "HTTP is refused for a remote host");
        check(!FletchlingClient.validBaseUrl("ftp://nests.example.com"), "non-HTTP schemes are refused");
        check(!FletchlingClient.validBaseUrl("https://user:pass@nests.example.com"), "embedded credentials are refused");
        check(!FletchlingClient.validBaseUrl("https://nests.example.com/?a=1"), "a query string is refused");
        check(!FletchlingClient.validBaseUrl(""), "an empty URL is refused");
        check(!FletchlingClient.validBaseUrl("not a url"), "garbage is refused");
        check("https://nests.example.com".equals(FletchlingClient.normalizeBaseUrl(" https://nests.example.com/ ")),
            "trailing slash and spaces are trimmed");

        // --- bbox request shape and validation ---
        String url = FletchlingClient.nestUrl("https://nests.example.com", 51.5, -0.12, 51.51, -0.11).toString();
        check(url.startsWith("https://nests.example.com/api/nests?min_lat=51.500000&min_lon=-0.120000"),
            "request URL carries the ordered bbox: " + url);
        check(url.endsWith("&max_lat=51.510000&max_lon=-0.110000"), "request URL carries the max corner");
        check(!FletchlingClient.validBbox(51.6, -0.12, 51.5, -0.11), "an inverted latitude span is invalid");
        check(!FletchlingClient.validBbox(51.5, -0.12, 51.5, -0.11), "an empty span is invalid");
        check(!FletchlingClient.validBbox(51.5, -181, 51.6, -0.11), "an out-of-range longitude is invalid");
        boolean rejected = false;
        try {
            FletchlingClient.nestUrl("https://nests.example.com", 51.6, -0.12, 51.5, -0.11);
        } catch (IOException expected) {
            rejected = true;
        }
        check(rejected, "nestUrl refuses an inverted bbox");

        // --- fixture parsing: valid nests kept, malformed shapes skipped, percent rate normalised ---
        List<FletchlingClient.Nest> nests = FletchlingClient.parse(fixture);
        check(nests.size() == 2, "two valid nests survive parsing");
        FletchlingClient.Nest park = nests.get(0);
        check("park-1".equals(park.id) && "Riverside Park".equals(park.name), "nest identity and name survive");
        check(park.polygon.length == 4, "polygon point count survives");
        check(Math.abs(park.polygon[0][0] - 51.5) < 1e-9 && Math.abs(park.polygon[0][1] + 0.12) < 1e-9,
            "polygon points stay lat/lon ordered");
        check(park.species.length == 2 && park.species[0] == 16 && park.species[1] == 19, "species ids survive");
        check(Math.abs(park.spawnRate - 0.32) < 1e-9, "0..1 spawn rate survives");
        FletchlingClient.Nest hill = nests.get(1);
        check(hill.polygon.length == 3, "object-style polygon points are accepted");
        check(hill.species.length == 1 && hill.species[0] == 133, "object-style species ids are accepted");
        check(Math.abs(hill.spawnRate - 0.42) < 1e-9, "a percentage spawn rate is normalised to 0..1");
        check(nests.get(0).species.length == 2 && nests.get(0).polygon.length == 4, "no cross-nest mutation");

        // --- invalid payloads and fetches fail closed, never throw ---
        check(FletchlingClient.parse("[]").isEmpty(), "an empty list parses to no nests");
        boolean invalid = false;
        try {
            FletchlingClient.parse("not json");
        } catch (IOException expected) {
            invalid = true;
        }
        check(invalid, "invalid JSON is reported as an IOException by the parser");
        FletchlingClient.Snapshot offline = new FletchlingClient()
            .fetch("http://nests.example.com", "token", 51.5, -0.12, 51.51, -0.11);
        check(!offline.ok() && offline.nests.isEmpty(), "an invalid URL returns an error snapshot without I/O");
        FletchlingClient.Snapshot unset = new FletchlingClient().fetch("", "", 0, 0, 1, 1);
        check(!unset.ok() && unset.nests.isEmpty(), "an unconfigured client returns an error snapshot");

        // --- dedicated preferences ---
        Prefs prefs = new Prefs();
        FletchlingClient.save(prefs, "  https://nests.example.com  ", "  secret-token  ");
        check("https://nests.example.com".equals(FletchlingClient.baseUrl(prefs)), "base URL is stored trimmed");
        check("secret-token".equals(FletchlingClient.token(prefs)), "token is stored trimmed");
        FletchlingClient.save(prefs, "", "");
        check(FletchlingClient.baseUrl(prefs).isEmpty() && FletchlingClient.token(prefs).isEmpty(),
            "clearing both settings disables the optional client");

        System.out.println("PASS: Fletchling URL policy, bbox requests, preferences and polygon/species parsing");
    }
}
