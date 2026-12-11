package dev.pgrazor;

import java.util.List;

/** Offline checks for ReactMap URL/token validation and GraphQL POI parsing. */
public final class ReactMapClientTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        check("https://map.example.com".equals(ReactMapClient.normalizeUrl("https://map.example.com/")),
            "https url normalised");
        check("http://127.0.0.1:8080".equals(ReactMapClient.normalizeUrl("http://127.0.0.1:8080/")),
            "loopback http allowed");
        check(ReactMapClient.normalizeUrl("http://map.example.com") == null, "remote http rejected");
        check(ReactMapClient.normalizeUrl("https://user:pass@map.example.com") == null, "userinfo rejected");
        check(ReactMapClient.normalizeUrl("not a url") == null, "garbage rejected");
        check(ReactMapClient.normalizeUrl(null) == null, "null rejected");
        check("https://map.example.com/graphql".equals(ReactMapClient.endpoint("https://map.example.com")),
            "endpoint appends /graphql");
        check("https://map.example.com/graphql".equals(ReactMapClient.endpoint("https://map.example.com/graphql")),
            "endpoint keeps /graphql");
        check("".equals(ReactMapClient.normalizeToken(null)), "null token empty");
        check("secret".equals(ReactMapClient.normalizeToken(" secret ")), "token trimmed");
        check(ReactMapClient.normalizeToken("bad\ntoken") == null, "control token rejected");
        check(ReactMapClient.validBounds(40, -74, 41, -73), "bounds ok");
        check(!ReactMapClient.validBounds(40, -74, 45, -73), "overspan rejected");
        check(!ReactMapClient.validBounds(41, -74, 40, -73), "inverted rejected");

        String json = "{\"data\":{\"pokestops\":[{\"id\":\"s1\",\"name\":\"Stop One\",\"lat\":40.1,\"lon\":-74.1},"
            + "{\"id\":\"s2\",\"name\":\"Bad\",\"lat\":999,\"lon\":0}],"
            + "\"gyms\":[{\"id\":\"g1\",\"name\":\"Gym One\",\"latitude\":40.2,\"longitude\":-74.2}],"
            + "\"routes\":[{\"id\":\"r1\",\"name\":\"Route One\",\"waypoints\":[{\"lat\":40.0,\"lon\":-74.0},{\"lat\":40.3,\"lon\":-74.3}]}],"
            + "\"stations\":[{\"id\":\"p1\",\"name\":\"Power Spot\",\"lat\":40.4,\"lng\":-74.4}]}}";
        List<ReactMapClient.Poi> pois = ReactMapClient.parse(json);
        check(pois.size() == 4, "parsed 4 valid pois, got " + pois.size());
        check("pokestop".equals(pois.get(0).kind) && "Stop One".equals(pois.get(0).label), "pokestop");
        check("gym".equals(pois.get(1).kind), "gym");
        check("route".equals(pois.get(2).kind) && pois.get(2).path != null && pois.get(2).path.length == 2,
            "route path");
        check("station".equals(pois.get(3).kind), "power spot station");

        boolean thrown = false;
        try { ReactMapClient.parse("not json"); } catch (java.io.IOException expected) { thrown = true; }
        check(thrown, "invalid json throws IOException");

        System.out.println("PASS: ReactMap url/token validation, bounds and POI parsing");
    }
}
