package dev.pgrazor;

import java.io.IOException;

/** Offline checks of the KML/GeoJSON event-map importer. Run with: java -cp <classes> dev.pgrazor.StampRallyImportTest */
public final class StampRallyImportTest {
    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
    private static boolean near(double a, double b) { return Math.abs(a - b) < 1e-9; }
    private static void rejected(String text, String what) {
        try { StampRallyImport.parse(text, "Event"); throw new AssertionError(what + " was accepted"); }
        catch (IOException expected) { }
    }

    public static void main(String[] args) throws Exception {
        // KML: a single Point and a MultiGeometry of two Points; a LineString is not a stop.
        String kml = "<?xml version=\"1.0\"?><kml xmlns=\"http://www.opengis.net/kml/2.2\"><Document><name>Festival</name>"
            + "<Folder><name>Center</name>"
            + "<Placemark><name>Stop A</name><Point><coordinates>141.61009,42.635755,0</coordinates></Point></Placemark>"
            + "<Placemark><name>Pair</name><MultiGeometry><Point><coordinates>141.611,42.636,0</coordinates></Point>"
            + "<Point><coordinates>141.612,42.637,0</coordinates></Point></MultiGeometry></Placemark>"
            + "</Folder><Placemark><name><![CDATA[Line]]></name><LineString><coordinates>1,1 2,2</coordinates></LineString></Placemark>"
            + "</Document></kml>";
        StampRallyImport.Result r = StampRallyImport.parse(kml, "Event");
        check(r.size() == 3 && r.skipped == 1, "kml stops " + r.size() + "/" + r.skipped);
        check(r.stops.get(0).name.equals("Stop A") && near(r.stops.get(0).latitude, 42.635755)
            && near(r.stops.get(0).longitude, 141.61009), "kml point");
        check(r.stops.get(1).name.equals("Pair") && near(r.stops.get(1).latitude, 42.636)
            && r.stops.get(2).name.equals("Pair") && near(r.stops.get(2).longitude, 141.612), "kml multi point");
        check(r.name.equals("Event"), "kml fallback name");

        // GeoJSON: Point and MultiPoint Features, a skipped LineString, invalid and missing geometry.
        String geojson = "{\"type\":\"FeatureCollection\",\"name\":\"Safari Zone\",\"features\":["
            + "{\"type\":\"Feature\",\"properties\":{\"name\":\"Gate\"},\"geometry\":{\"type\":\"Point\",\"coordinates\":[-117.92,34.04]}},"
            + "{\"type\":\"Feature\",\"properties\":{\"title\":\"Lakes\"},\"geometry\":{\"type\":\"MultiPoint\",\"coordinates\":[[-117.93,34.05],[-117.94,34.06]]}},"
            + "{\"type\":\"Feature\",\"properties\":{\"name\":\"Path\"},\"geometry\":{\"type\":\"LineString\",\"coordinates\":[[1,1],[2,2]]}},"
            + "{\"type\":\"Feature\",\"properties\":{},\"geometry\":{\"type\":\"Point\",\"coordinates\":[200,10]}},"
            + "{\"type\":\"Feature\",\"properties\":{},\"geometry\":null}"
            + "]}";
        r = StampRallyImport.parse(geojson, "Event");
        check(r.size() == 3 && r.skipped == 3, "geojson stops " + r.size() + "/" + r.skipped);
        check(r.name.equals("Safari Zone"), "geojson name");
        check(r.stops.get(0).name.equals("Gate") && near(r.stops.get(0).latitude, 34.04) && near(r.stops.get(0).longitude, -117.92), "geojson point");
        check(r.stops.get(1).name.equals("Lakes") && near(r.stops.get(1).longitude, -117.93)
            && r.stops.get(2).name.equals("Lakes") && near(r.stops.get(2).latitude, 34.06), "geojson multipoint");

        // A root Feature works on its own; a GeometryCollection keeps Points and skips other geometry.
        r = StampRallyImport.parse("{\"type\":\"Feature\",\"properties\":{\"name\":\"Solo\"},"
            + "\"geometry\":{\"type\":\"Point\",\"coordinates\":[10,20]}}", "Event");
        check(r.size() == 1 && r.stops.get(0).name.equals("Solo") && near(r.stops.get(0).latitude, 20), "root feature");
        r = StampRallyImport.parse("{\"type\":\"GeometryCollection\",\"geometries\":["
            + "{\"type\":\"Point\",\"coordinates\":[-0.12,51.5]},{\"type\":\"Polygon\",\"coordinates\":[[[0,0],[1,0],[1,1],[0,0]]]}]}", "Event");
        check(r.size() == 1 && r.skipped == 1 && near(r.stops.get(0).latitude, 51.5), "geometry collection");

        // Exact duplicate coordinates are imported once.
        r = StampRallyImport.parse("{\"type\":\"FeatureCollection\",\"features\":["
            + "{\"type\":\"Feature\",\"properties\":{\"name\":\"A\"},\"geometry\":{\"type\":\"Point\",\"coordinates\":[1.5,2.5]}},"
            + "{\"type\":\"Feature\",\"properties\":{\"name\":\"B\"},\"geometry\":{\"type\":\"Point\",\"coordinates\":[1.5,2.5]}}]}", "Event");
        check(r.size() == 1 && r.stops.get(0).name.equals("A"), "deduplicate points");

        // Long names are cut to the store's limit.
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i < 100; i++) longName.append('x');
        r = StampRallyImport.parse("{\"type\":\"Feature\",\"properties\":{\"name\":\"" + longName + "\"},"
            + "\"geometry\":{\"type\":\"Point\",\"coordinates\":[1,2]}}", "Event");
        check(r.stops.get(0).name.length() == StampRallyData.NAME_LIMIT, "name cut");

        // Empty, malformed and unsupported inputs are refused with a message instead of an empty tour.
        String[] bad = {"", "   ", "not a map", "{\"type\":\"FeatureCollection\",\"features\":[",
            "{\"type\":\"FeatureCollection\",\"features\":[{\"type\":\"Feature\",\"geometry\":{\"type\":\"LineString\",\"coordinates\":[[1,1]]}}]}",
            "{\"type\":\"FeatureCollection\",\"features\":[]}"};
        for (String text : bad) rejected(text, "invalid input");

        // The store refuses a repeated tour by comparing the stop sets in any order.
        check(StampRallyImport.samePoints(new double[][]{{1, 2}, {3, 4}}, new double[][]{{3, 4}, {1, 2}}), "same points any order");
        check(!StampRallyImport.samePoints(new double[][]{{1, 2}}, new double[][]{{1, 2}, {3, 4}}), "different sizes");
        check(!StampRallyImport.samePoints(new double[][]{{1, 2}}, new double[][]{{1, 2.000001}}), "different points");

        System.out.println("PASS: StampRallyImport formats");
    }
}
