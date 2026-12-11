package dev.pgrazor;

import com.sun.net.httpserver.HttpServer;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;

public final class CustomFeedClientTest {
    private CustomFeedClientTest() {}

    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }

    public static void main(String[] args) throws Exception {
        // URL validation: HTTPS anywhere, HTTP only on loopback.
        check(CustomFeedClient.validUrl("https://feeds.example.com/v1/hundos"), "https ok");
        check(CustomFeedClient.validUrl("http://127.0.0.1:8080/v1/hundos"), "loopback http ok");
        check(CustomFeedClient.validUrl("http://localhost/v1/hundos"), "localhost http ok");
        check(!CustomFeedClient.validUrl("http://feeds.example.com/v1/hundos"), "remote http refused");
        check(!CustomFeedClient.validUrl("ftp://127.0.0.1/x"), "ftp refused");
        check(!CustomFeedClient.validUrl(""), "empty refused");
        check(!CustomFeedClient.validUrl("not a url"), "garbage refused");
        check(!CustomFeedClient.validUrl(null), "null refused");
        check("Enter an endpoint URL".equals(CustomFeedClient.validationProblem("  ")), "empty message");

        // Authorization header formatting.
        check("".equals(CustomFeedClient.authorization(null)), "null token");
        check("".equals(CustomFeedClient.authorization("  ")), "blank token");
        check("Bearer abc".equals(CustomFeedClient.authorization("abc")), "token gets prefix");
        check("Bearer abc".equals(CustomFeedClient.authorization("Bearer abc")), "prefix kept");
        check("bearer abc".equals(CustomFeedClient.authorization("bearer abc")), "prefix case kept");

        long now = 1_800_000_000_000L;
        String json = "{\"hundos\":["
            // array row: [encounter, dex, form, lat, lon, despawnMs, cp, level]
            + "[\"123\",25,0,40.0,-74.0," + (now + 600_000) + ",500,20],"
            // expired array row: skipped
            + "[\"124\",25,0,40.0,-74.0," + (now - 1_000) + ",500,20],"
            // object row with IV components
            + "{\"encounter_id\":\"125\",\"pokemon_id\":1,\"latitude\":40.1,\"longitude\":-74.1,"
            + "\"despawn_ms\":" + (now + 600_000) + ",\"cp\":100,\"level\":10,"
            + "\"individual_attack\":15,\"individual_defense\":15,\"individual_stamina\":15},"
            // bad dex: skipped
            + "{\"pokemon_id\":9999,\"lat\":40.0,\"lon\":-74.0,\"despawn_ms\":" + (now + 600_000) + "},"
            // bad position: skipped
            + "{\"pokemon_id\":16,\"lat\":999,\"lon\":-74.0,\"despawn_ms\":" + (now + 600_000) + "},"
            // far outside the search radius: skipped
            + "{\"pokemon_id\":25,\"lat\":41.0,\"lon\":-74.0,\"despawn_ms\":" + (now + 600_000) + "}"
            + "]}";
        NearbyProvider.ProviderSnapshot snapshot = CustomFeedClient.parse(json, 7, 40.0, -74.0, 50.0, now, now);
        check("Custom feed".equals(snapshot.name), "snapshot name");
        check(snapshot.generation == 7, "snapshot generation");
        List<NearbyData.ProviderRecord> rows = snapshot.records;
        check(rows.size() == 2, "two rows survive filtering, got " + rows.size());
        check("123".equals(rows.get(0).recordId), "array record id");
        check(rows.get(0).speciesId == 25, "array dex");
        check(rows.get(0).details != null && rows.get(0).details.ivs != null
            && rows.get(0).details.ivs.attack == 15, "array rows are hundos");
        check(rows.get(0).details.cp != null && rows.get(0).details.cp == 500, "array cp");
        check(rows.get(0).details.level != null && rows.get(0).details.level == 20, "array level");
        check("125".equals(rows.get(1).recordId), "object record id");
        check(rows.get(1).details != null && rows.get(1).details.ivs != null
            && rows.get(1).details.ivs.defense == 15, "object ivs");

        // countEntries for the dialog's Test Connection.
        check(CustomFeedClient.countEntries(json) == 6, "countEntries counts raw rows");
        check(CustomFeedClient.countEntries("{\"spots\":[1,2]}") == 2, "spots counted");
        boolean threw = false;
        try {
            CustomFeedClient.countEntries("{}");
        } catch (Exception expected) {
            threw = true;
        }
        check(threw, "missing array throws");

        // download(): 200 returns the body, non-200 throws (and disconnects in finally).
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/hundos", exchange -> {
            byte[] body = "{\"hundos\":[]}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.createContext("/broken", exchange -> {
            byte[] body = "nope".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(500, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        try {
            int port = server.getAddress().getPort();
            String ok = CustomFeedClient.download("http://127.0.0.1:" + port + "/v1/hundos", "secret");
            check(ok.contains("\"hundos\""), "download 200 body");
            boolean failed = false;
            try {
                CustomFeedClient.download("http://127.0.0.1:" + port + "/broken", null);
            } catch (java.io.IOException expected) {
                failed = "HTTP 500".equals(expected.getMessage());
            }
            check(failed, "download non-200 throws HTTP 500");
        } finally {
            server.stop(0);
        }

        System.out.println("PASS: CustomFeed url/token validation, parsing/filtering, download cleanup");
    }
}
