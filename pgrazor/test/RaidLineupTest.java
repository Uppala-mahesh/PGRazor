package dev.pgrazor;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

/** Offline RaidLineup parser checks on a small ScrapedDuck-shaped fixture; no network. */
public final class RaidLineupTest {
    static int checks;
    static void eq(Object expected, Object actual) {
        checks++;
        if (expected == null ? actual != null : !expected.equals(actual)) throw new AssertionError(expected + " != " + actual);
    }

    public static void main(String[] args) throws Exception {
        java.io.File cache = java.io.File.createTempFile("raid-lineup", ".json");
        try {
            RaidLineup.writeCache(cache, new byte[]{1});
            RaidLineup.writeCache(cache, new byte[]{2});
            try {
                RaidLineup.writeCache(cache, new byte[4 * 1024 * 1024 + 1]);
                throw new AssertionError("oversized cache accepted");
            } catch (java.io.IOException expected) {}
            eq((byte) 2, java.nio.file.Files.readAllBytes(cache.toPath())[0]);
        } finally { cache.delete(); }
        TimeZone utc = TimeZone.getTimeZone("UTC");
        long now = 1796263200000L; // 2026-12-03T00:00:00Z
        Map<String, Integer> names = new HashMap<>();
        names.put("skarmory", 227); names.put("mewtwo", 150);
        TimeZone tokyo = TimeZone.getTimeZone("Asia/Tokyo");
        eq(1796364000000L, RaidLineup.eventTime("2026-12-04T06:00:00Z", tokyo));
        eq(1796364000123L, RaidLineup.eventTime("2026-12-04T15:00:00.123+09:00", utc));
        eq(1796364000000L, RaidLineup.eventTime("2026-12-04T15:00:00", tokyo));
        String boss = "{\"name\":\"Mewtwo\"}";
        for (String invalid : new String[]{"2026-12-04T06:00:00junk", "2026-12-04T06:00:00", "2026-12-04T25:00:00"}) {
            String bad = ev("raid-battles", "5-star Raid Battles", invalid, "2026-12-04T05:00:00", boss);
            eq(0, RaidLineup.parse("[]", "[" + bad + "]", now, utc, names::get).size());
        }
        String raids = "[{\"name\":\"Regidrago\",\"tier\":\"5-Star Raids\",\"canBeShiny\":true,"
            + "\"combatPower\":{\"normal\":{\"min\":1614,\"max\":1699},\"boosted\":{\"min\":2017,\"max\":2124}},"
            + "\"image\":\"https://x/pm895.icon.png\"},"
            + "{\"name\":\"Alolan Diglett\",\"tier\":\"1-Star Raids\",\"image\":\"https://x/pm50.fALOLA.icon.png\"},"
            + "{\"name\":\"Mega Slowbro\",\"tier\":\"Mega Raids\",\"image\":\"https://x/pm80.fMEGA.icon.png\"},"
            + "{\"name\":\"Shadow Dialga\",\"tier\":\"5-Star Raids\",\"image\":\"https://x/pm483.icon.png\"},"
            + "{\"name\":\"Mystery\",\"tier\":\"Odd Raids\",\"image\":\"\"}]";
        String events = "["
            + ev("raid-battles", "Latias and Latios in 5-star Raid Battles", "2026-12-04T06:00:00.000", "2026-12-10T22:00:00.000",
                "{\"name\":\"Latias\",\"image\":\"https://x/pokemon_icon_380_00.png\"},{\"name\":\"Latios\",\"image\":\"https://x/pokemon_icon_381_00.png\"}")
            + "," + ev("raid-battles", "Mega Skarmory in Mega Raids", "2026-12-05T06:00:00.000", "2026-12-11T22:00:00.000",
                "{\"name\":\"Mega Skarmory\",\"image\":\"https://x/Mega%20Skarmory.png\"}")
            + "," + ev("raid-battles", "Shadow Mewtwo in Shadow Raids", "2026-12-01T06:00:00.000", "2026-12-20T22:00:00.000",
                "{\"name\":\"Mewtwo\",\"image\":\"https://x/unknown.png\"}")
            + "," + ev("raid-battles", "Ho-Oh in 5-star Raid Battles", "2026-12-16T06:00:00.000", "2026-12-22T22:00:00.000",
                "{\"name\":\"Ho-Oh\",\"image\":\"https://x/pokemon_icon_250_00.png\"}")
            + "," + ev("raid-battles", "Old 5-star", "2026-11-20T06:00:00.000", "2026-12-02T22:00:00.000",
                "{\"name\":\"Lugia\",\"image\":\"https://x/pokemon_icon_249_00.png\"}")
            + "," + ev("raid-hour", "Raid Hour", "2026-12-03T18:00:00.000", "2026-12-03T19:00:00.000", "")
            + "]";
        List<RaidLineup.Boss> all = RaidLineup.parse(raids, events, now, utc, names::get);
        RaidLineup.Result result = new RaidLineup.Result(all, now, true);

        List<RaidLineup.Boss> five = result.forTiers(AutoRaidPreferences.TIER_FIVE_STAR);
        eq(3, five.size());
        eq("shiny, CP 1614–1699 (2017–2124 boosted)", RaidLineup.detail(five.get(0)));
        eq(895, five.get(0).dex); eq(0L, five.get(0).from);                     // now first
        eq(380, five.get(1).dex); eq(381, five.get(2).dex);                     // Dec 4, within 3 days
        eq(1796364000000L, five.get(1).from);                                     // 2026-12-04T06:00Z

        List<RaidLineup.Boss> mega = result.forTiers(AutoRaidPreferences.TIER_MEGA);
        eq(2, mega.size()); eq(80, mega.get(0).dex); eq(227, mega.get(1).dex);   // name fallback for Skarmory

        List<RaidLineup.Boss> shadow = result.forTiers(AutoRaidPreferences.TIER_SHADOW);
        eq(2, shadow.size());
        eq(483, shadow.get(0).dex);                                              // both now: by name
        eq(150, shadow.get(1).dex); eq("Shadow Mewtwo", shadow.get(1).name);   // event already running = now
        eq(0L, shadow.get(1).from);
        eq(50, result.forTiers(AutoRaidPreferences.TIER_ONE_STAR).get(0).dex);
        eq(8, result.forTiers(0).size());                                        // Ho-Oh (too far) and Lugia (over) left out

        eq(AutoRaidPreferences.TIER_PRIMAL, RaidLineup.tier("Primal Raids", "Primal Kyogre"));
        eq(0, RaidLineup.tier("Max Battles", "Gigantamax Pikachu"));
        eq(6, RaidLineup.dex("Mega Charizard X", "", n -> n.equals("charizard") ? 6 : null));
        eq(0, RaidLineup.dex("Nobody", "https://x/none.png", n -> null));

        // A later event for the same species must not lend its shiny/CP metadata to the current boss.
        RaidLineup.Boss current = new RaidLineup.Boss(150, AutoRaidPreferences.TIER_FIVE_STAR, "Mewtwo", 0, false, null, null);
        RaidLineup.Boss later = new RaidLineup.Boss(150, AutoRaidPreferences.TIER_FIVE_STAR, "Mewtwo", 1000, true,
            new int[]{100, 200}, new int[]{300, 400});
        List<RaidLineup.Boss> combined = new RaidLineup.Result(Arrays.asList(later, current), now, true)
            .forTiers(AutoRaidPreferences.TIER_FIVE_STAR);
        eq(1, combined.size());
        eq(false, combined.get(0).shiny);
        eq(null, combined.get(0).cpNormal);
        eq(null, combined.get(0).cpBoosted);
        eq("", RaidLineup.detail(combined.get(0)));

        // Concurrent variants of one species starting together may fill each other's missing fields.
        RaidLineup.Boss normal = new RaidLineup.Boss(6, AutoRaidPreferences.TIER_FIVE_STAR, "Charizard", 0, false,
            new int[]{10, 20}, null);
        RaidLineup.Boss megaBoss = new RaidLineup.Boss(6, AutoRaidPreferences.TIER_MEGA, "Mega Charizard", 0, true,
            null, new int[]{30, 40});
        List<RaidLineup.Boss> variants = new RaidLineup.Result(Arrays.asList(normal, megaBoss), now, true)
            .forTiers(AutoRaidPreferences.TIER_FIVE_STAR | AutoRaidPreferences.TIER_MEGA);
        eq(1, variants.size());
        eq(true, variants.get(0).shiny);
        eq("shiny, CP 10–20 (30–40 boosted)", RaidLineup.detail(variants.get(0)));

        // Conditional request semantics against a local HTTP server (304 must reuse the ETag).
        com.sun.net.httpserver.HttpServer server = com.sun.net.httpserver.HttpServer.create(
            new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        final String[] sawIfNone = new String[1];
        server.createContext("/raids", exchange -> {
            String inm = exchange.getRequestHeaders().getFirst("If-None-Match");
            sawIfNone[0] = inm;
            if ("\"v1\"".equals(inm)) {
                exchange.getResponseHeaders().add("ETag", "\"v1\"");
                exchange.sendResponseHeaders(304, -1);
            } else {
                byte[] body = "[]".getBytes("UTF-8");
                exchange.getResponseHeaders().add("ETag", "\"v1\"");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
            exchange.close();
        });
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/raids";
            RaidLineup.Fetched first = RaidLineup.get(url, "");
            eq("[]", first.body); eq("\"v1\"", first.etag); eq(false, first.notModified);
            eq(null, sawIfNone[0]);
            RaidLineup.Fetched notModified = RaidLineup.get(url, first.etag);
            eq(null, notModified.body); eq("\"v1\"", notModified.etag); eq(true, notModified.notModified);
            eq("\"v1\"", sawIfNone[0]);
        } finally { server.stop(0); }
        System.out.println("RaidLineup: " + checks + " checks passed");
    }

    static String ev(String type, String name, String start, String end, String bosses) {
        return "{\"eventType\":\"" + type + "\",\"name\":\"" + name + "\",\"start\":\"" + start + "\",\"end\":\"" + end
            + "\",\"extraData\":{\"raidbattles\":{\"bosses\":[" + bosses + "]}}}";
    }
}
