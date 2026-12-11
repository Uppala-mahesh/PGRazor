package dev.pgrazor;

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
        TimeZone utc = TimeZone.getTimeZone("UTC");
        long now = 1796263200000L; // 2026-12-03T00:00:00Z
        Map<String, Integer> names = new HashMap<>();
        names.put("skarmory", 227); names.put("mewtwo", 150);
        String raids = "[{\"name\":\"Regidrago\",\"tier\":\"5-Star Raids\",\"image\":\"https://x/pm895.icon.png\"},"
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
        localMergeTest(now, utc);
        System.out.println("RaidLineup: " + checks + " checks passed");
    }

    /** Offline check: a local Golbat-shaped feed is merged with the ScrapedDuck global bosses. */
    static void localMergeTest(long now, TimeZone utc) throws Exception {
        Map<String, Integer> names = new HashMap<>();
        names.put("regidrago", 895); names.put("lugia", 249); names.put("larvitar", 246);
        String raids = "[{\"name\":\"Regidrago\",\"tier\":\"5-Star Raids\",\"canBeShiny\":true,"
            + "\"combatPower\":{\"normal\":{\"min\":1614,\"max\":1699},\"boosted\":{\"min\":2017,\"max\":2124}},"
            + "\"image\":\"https://x/pm895.icon.png\"}]";
        String local = "{\"v\":1,\"fetched_ms\":" + now + ",\"interval_s\":60,\"source\":\"golbat-raid\",\"raids\":["
            + localRaid("local-regidrago", 895, "Regidrago", 5, now - 60_000, now + 3_600_000) + ","
            + localRaid("local-lugia", 249, "Lugia", 5, now - 60_000, now + 3_600_000) + ","
            + localRaid("local-egg", 0, "", 5, now + 600_000, now + 3_600_000) + ","
            + localRaid("local-ended", 249, "Lugia", 5, now - 3_600_000, now - 1_000) + ","
            + localRaid("local-shadow", 246, "Shadow Larvitar", 12, now - 60_000, now + 3_600_000)
            + "]}";
        eq(3, RaidLineup.parseLocal(local, now).size());   // egg, ended and unknown rows are left out
        RaidLineup.Result result = new RaidLineup.Result(
            RaidLineup.parse(raids, "[]", local, now, utc, names::get), now, true, 3, null);
        List<RaidLineup.Boss> five = result.forTiers(AutoRaidPreferences.TIER_FIVE_STAR);
        eq(2, five.size());
        eq(249, five.get(0).dex); eq("Lugia", five.get(0).name);                       // now, alphabetical
        eq(true, five.get(0).shiny); eq(true, five.get(0).local);
        eq(1749, five.get(0).cpNormal[0]); eq(2279, five.get(0).cpBoosted[1]);
        eq(895, five.get(1).dex);                                                      // local start + global metadata
        eq(true, five.get(1).shiny); eq(true, five.get(1).local);
        eq(2017, five.get(1).cpBoosted[0]);
        eq(AutoRaidPreferences.TIER_SHADOW, result.forTiers(AutoRaidPreferences.TIER_SHADOW).get(0).tierMask);
        eq(246, result.forTiers(AutoRaidPreferences.TIER_SHADOW).get(0).dex);           // egg and ended row left out
        eq(3, result.localCount);
        eq("https://example.com/raids.json", LocalRaidFeedData.normalizeUrl(" https://example.com/raids.json "));
        for (String bad : new String[] {"ftp://example.com/r.json", "https:///r.json", "https://x/y z"}) {
            boolean rejected = false;
            try { LocalRaidFeedData.normalizeUrl(bad); } catch (IllegalArgumentException expected) { rejected = true; }
            eq(true, rejected);
        }
    }

    static String localRaid(String id, int dex, String name, int level, long battleAt, long endsAt) {
        return "{\"id\":\"" + id + "\",\"lat\":40.0,\"lon\":-70.0,\"level\":" + level + ",\"dex\":" + dex
            + ",\"name\":\"" + name + "\",\"hatch_at\":" + (battleAt - 300_000) + ",\"battle_at\":" + battleAt
            + ",\"ends_at\":" + endsAt + ",\"shiny\":true,\"cp_normal\":[1749,1823],\"cp_boosted\":[2186,2279],"
            + "\"moveset\":{\"fast\":1,\"charged\":2}}";
    }

    static String ev(String type, String name, String start, String end, String bosses) {
        return "{\"eventType\":\"" + type + "\",\"name\":\"" + name + "\",\"start\":\"" + start + "\",\"end\":\"" + end
            + "\",\"extraData\":{\"raidbattles\":{\"bosses\":[" + bosses + "]}}}";
    }
}
