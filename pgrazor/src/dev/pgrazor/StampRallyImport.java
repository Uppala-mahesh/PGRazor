package dev.pgrazor;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Reads rally stops from an event map: KML placemarks (a placemark may hold several points) or
 * GeoJSON {@code FeatureCollection} / {@code Feature} / {@code Point} / {@code MultiPoint} (a
 * {@code GeometryCollection} of those is accepted too). Pure Java, no Android types.
 *
 * <p>KML is read through {@link FavoritesImport} so both importers understand the same placemarks.
 * Names are trimmed and bounded to {@link StampRallyData#NAME_LIMIT} characters. Stops with invalid
 * coordinates are counted in {@link Result#skipped}; unsupported GeoJSON geometry is skipped the
 * same way. Exact duplicate coordinates are imported once.</p>
 */
final class StampRallyImport {
    /** Largest accepted event map, in bytes; larger files are refused before parsing. */
    static final int MAX_BYTES = 8 * 1024 * 1024;
    /** A tour can hold no more stops than the store and GPX codec accept. */
    static final int MAX_STOPS = GpxCodec.MAX_POINTS;

    private StampRallyImport() {}

    static final class Stop {
        final String name;
        final double latitude, longitude;
        Stop(String name, double latitude, double longitude) {
            this.name = name;
            this.latitude = latitude;
            this.longitude = longitude;
        }
    }

    static final class Result {
        /** Suggested tour name (the event map's own name, else the file name). */
        final String name;
        final List<Stop> stops;
        final int skipped;
        Result(String name, List<Stop> stops, int skipped) {
            this.name = name;
            this.stops = Collections.unmodifiableList(stops);
            this.skipped = skipped;
        }
        public int size() { return stops.size(); }
        double[][] points() {
            double[][] points = new double[stops.size()][];
            for (int i = 0; i < points.length; i++) points[i] = new double[]{stops.get(i).latitude, stops.get(i).longitude};
            return points;
        }
    }

    /** Reads at most {@link #MAX_BYTES} from the stream as UTF-8. */
    static String read(InputStream in) throws IOException {
        if (in == null) throw new IOException("Could not open the selected file.");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        long total = 0;
        for (int n; (n = in.read(chunk)) != -1; ) {
            total += n;
            if (total > MAX_BYTES) throw new IOException("Event maps larger than " + (MAX_BYTES / (1024 * 1024)) + " MB are not supported.");
            out.write(chunk, 0, n);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    static Result parse(String text, String fallbackName) throws IOException {
        if (text == null) throw new IOException("The selected file is empty.");
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        String trimmed = text.trim();
        if (trimmed.isEmpty()) throw new IOException("The selected file is empty.");
        String head = (trimmed.length() > 4096 ? trimmed.substring(0, 4096) : trimmed).toLowerCase(Locale.ROOT);
        String fallback = tourName(null, fallbackName);
        if (head.startsWith("{") || head.startsWith("[")) return geojson(trimmed, fallback);
        if (head.contains("<kml") || head.contains("<placemark")) return kml(trimmed, fallback);
        throw new IOException("That file is not a KML or GeoJSON event map.");
    }

    // ---------------------------------------------------------------- KML

    private static Result kml(String text, String fallbackName) throws IOException {
        FavoritesImport.Result parsed = FavoritesImport.parse(text);
        List<Stop> stops = new ArrayList<>();
        for (FavoritesImport.Row row : parsed.rows) stops.add(new Stop(row.name, row.latitude, row.longitude));
        return finish(fallbackName, stops, parsed.skipped);
    }

    // ---------------------------------------------------------------- GeoJSON

    private static Result geojson(String text, String fallbackName) throws IOException {
        Object root;
        try { root = Json.parse(text); } catch (IOException invalid) { throw new IOException("This GeoJSON file is not valid JSON."); }
        if (!(root instanceof Map)) throw new IOException("This GeoJSON file has no features.");
        Map<?, ?> object = (Map<?, ?>) root;
        String type = string(object.get("type"));
        String name = tourName(string(object.get("name")), fallbackName);
        List<Stop> stops = new ArrayList<>();
        int[] skipped = {0};
        if ("FeatureCollection".equalsIgnoreCase(type)) {
            Object features = object.get("features");
            if (!(features instanceof List)) throw new IOException("This GeoJSON FeatureCollection has no features.");
            for (Object feature : (List<?>) features) addFeature(feature, name, stops, skipped);
        } else if ("Feature".equalsIgnoreCase(type)) {
            addFeature(object, name, stops, skipped);
        } else if (isGeometry(type)) {
            addGeometry(object, null, name, stops, skipped, 0);
        } else {
            throw new IOException("This GeoJSON file has no features.");
        }
        return finish(name, stops, skipped[0]);
    }

    private static void addFeature(Object value, String baseName, List<Stop> stops, int[] skipped) {
        if (!(value instanceof Map)) { skipped[0]++; return; }
        Map<?, ?> feature = (Map<?, ?>) value;
        Object geometry = feature.get("geometry");
        if (!(geometry instanceof Map)) { skipped[0]++; return; }
        addGeometry((Map<?, ?>) geometry, propertyName(feature.get("properties")), baseName, stops, skipped, 0);
    }

    private static void addGeometry(Map<?, ?> geometry, String featureName, String baseName,
                                    List<Stop> stops, int[] skipped, int depth) {
        if (depth > 8) { skipped[0]++; return; }
        String type = string(geometry.get("type"));
        if ("Point".equalsIgnoreCase(type)) {
            double[] point = coordinate(geometry.get("coordinates"));
            if (point == null) { skipped[0]++; return; }
            stops.add(new Stop(stopName(featureName, baseName, stops.size() + 1), point[0], point[1]));
            return;
        }
        if ("MultiPoint".equalsIgnoreCase(type)) {
            Object coordinates = geometry.get("coordinates");
            if (!(coordinates instanceof List)) { skipped[0]++; return; }
            for (Object item : (List<?>) coordinates) {
                double[] point = coordinate(item);
                if (point == null) { skipped[0]++; continue; }
                stops.add(new Stop(stopName(featureName, baseName, stops.size() + 1), point[0], point[1]));
            }
            return;
        }
        if ("GeometryCollection".equalsIgnoreCase(type)) {
            Object geometries = geometry.get("geometries");
            if (!(geometries instanceof List)) { skipped[0]++; return; }
            for (Object item : (List<?>) geometries) {
                if (item instanceof Map) addGeometry((Map<?, ?>) item, featureName, baseName, stops, skipped, depth + 1);
                else skipped[0]++;
            }
            return;
        }
        skipped[0]++;  // LineString, Polygon, ... are not rally stops.
    }

    private static boolean isGeometry(String type) {
        return "Point".equalsIgnoreCase(type) || "MultiPoint".equalsIgnoreCase(type) || "GeometryCollection".equalsIgnoreCase(type);
    }

    /** A GeoJSON position is [longitude, latitude]; null when it is not a valid in-range point. */
    private static double[] coordinate(Object value) {
        if (!(value instanceof List)) return null;
        List<?> position = (List<?>) value;
        if (position.size() < 2 || !(position.get(0) instanceof Double) || !(position.get(1) instanceof Double)) return null;
        double longitude = (Double) position.get(0), latitude = (Double) position.get(1);
        if (!valid(latitude, longitude)) return null;
        return new double[]{latitude, longitude};
    }

    private static String propertyName(Object value) {
        if (!(value instanceof Map)) return null;
        Map<?, ?> properties = (Map<?, ?>) value;
        for (String key : new String[]{"name", "title", "label"}) {
            Object candidate = properties.get(key);
            if (candidate instanceof String && !((String) candidate).trim().isEmpty()) return clean((String) candidate);
        }
        for (Map.Entry<?, ?> entry : properties.entrySet()) {
            if (!(entry.getKey() instanceof String) || !(entry.getValue() instanceof String)) continue;
            String key = ((String) entry.getKey()).toLowerCase(Locale.ROOT);
            if (!key.equals("name") && !key.equals("title") && !key.equals("label")) continue;
            String candidate = clean((String) entry.getValue());
            if (!candidate.isEmpty()) return candidate;
        }
        return null;
    }

    private static String stopName(String featureName, String baseName, int number) {
        if (featureName != null && !featureName.isEmpty()) return featureName;
        String name = baseName + " " + number;
        return name.length() > StampRallyData.NAME_LIMIT ? name.substring(0, StampRallyData.NAME_LIMIT).trim() : name;
    }

    // ---------------------------------------------------------------- shared

    private static Result finish(String fallbackName, List<Stop> stops, int skipped) throws IOException {
        List<Stop> unique = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Stop stop : stops) {
            if (!seen.add(pointKey(stop.latitude, stop.longitude))) continue;
            unique.add(stop);
            if (unique.size() > MAX_STOPS) throw new IOException("This event map has more than " + MAX_STOPS + " rally stops.");
        }
        if (unique.isEmpty()) throw new IOException("No rally stops were found in that file.");
        return new Result(tourName(null, fallbackName), unique, skipped);
    }

    /** The same points in any order (exact coordinates), for refusing a repeated import. */
    static boolean samePoints(double[][] first, double[][] second) {
        if (first == null || second == null || first.length != second.length) return false;
        Map<String, Integer> counts = new HashMap<>();
        for (double[] point : first) {
            String key = pointKey(point[0], point[1]);
            Integer count = counts.get(key);
            counts.put(key, count == null ? 1 : count + 1);
        }
        for (double[] point : second) {
            String key = pointKey(point[0], point[1]);
            Integer count = counts.get(key);
            if (count == null) return false;
            if (count == 1) counts.remove(key); else counts.put(key, count - 1);
        }
        return counts.isEmpty();
    }

    static String pointKey(double latitude, double longitude) {
        return Long.toHexString(Double.doubleToLongBits(latitude)) + ":" + Long.toHexString(Double.doubleToLongBits(longitude));
    }

    private static boolean valid(double latitude, double longitude) {
        return Double.isFinite(latitude) && Double.isFinite(longitude) && Math.abs(latitude) <= 90 && Math.abs(longitude) <= 180
            && !(latitude == 0 && longitude == 0);
    }

    private static String string(Object value) { return value instanceof String ? (String) value : null; }

    private static String tourName(String candidate, String fallback) {
        String name = clean(candidate);
        if (name.isEmpty()) name = clean(fallback);
        if (name.isEmpty()) name = "Event map";
        return name;
    }

    /** Trimmed, control characters turned into spaces, at most {@link StampRallyData#NAME_LIMIT} characters. */
    private static String clean(String value) {
        if (value == null) return "";
        StringBuilder text = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            text.append(Character.isISOControl(c) ? ' ' : c);
        }
        String out = text.toString().replaceAll("\\s+", " ").trim();
        if (out.length() > StampRallyData.NAME_LIMIT) out = out.substring(0, StampRallyData.NAME_LIMIT).trim();
        return out;
    }

    /**
     * A small strict JSON reader (objects, arrays, strings, numbers, booleans, null). GeoJSON needs no
     * more, and this keeps the importer pure Java on both Android and a plain JVM. Depth and node
     * counts are bounded so a malformed file cannot exhaust memory.
     */
    private static final class Json {
        private static final int MAX_DEPTH = 64, MAX_NODES = 200000;
        private final String text;
        private int at, depth, nodes;

        private Json(String text) { this.text = text; }

        static Object parse(String text) throws IOException {
            Json reader = new Json(text);
            Object value = reader.value();
            reader.space();
            if (reader.at != text.length()) throw reader.error("Unexpected text after the JSON value");
            return value;
        }

        private Object value() throws IOException {
            space();
            if (at >= text.length()) throw error("Unexpected end of JSON");
            if (++nodes > MAX_NODES) throw error("Too many JSON values");
            char c = text.charAt(at);
            switch (c) {
                case '{': return object();
                case '[': return array();
                case '"': return string();
                case 't': literal("true"); return Boolean.TRUE;
                case 'f': literal("false"); return Boolean.FALSE;
                case 'n': literal("null"); return null;
                default:
                    if (c == '-' || (c >= '0' && c <= '9')) return number();
                    throw error("Unexpected character '" + c + "'");
            }
        }

        private Map<String, Object> object() throws IOException {
            if (++depth > MAX_DEPTH) throw error("JSON nesting is too deep");
            Map<String, Object> object = new java.util.LinkedHashMap<>();
            at++;
            space();
            if (peek() == '}') { at++; depth--; return object; }
            for (;;) {
                space();
                if (peek() != '"') throw error("Expected an object key");
                String key = string();
                space();
                if (peek() != ':') throw error("Expected ':'");
                at++;
                object.put(key, value());
                space();
                char c = peek();
                if (c == ',') { at++; continue; }
                if (c == '}') { at++; depth--; return object; }
                throw error("Expected ',' or '}'");
            }
        }

        private List<Object> array() throws IOException {
            if (++depth > MAX_DEPTH) throw error("JSON nesting is too deep");
            List<Object> array = new ArrayList<>();
            at++;
            space();
            if (peek() == ']') { at++; depth--; return array; }
            for (;;) {
                array.add(value());
                space();
                char c = peek();
                if (c == ',') { at++; continue; }
                if (c == ']') { at++; depth--; return array; }
                throw error("Expected ',' or ']'");
            }
        }

        private String string() throws IOException {
            at++;
            StringBuilder out = new StringBuilder();
            for (;;) {
                if (at >= text.length()) throw error("Unterminated string");
                char c = text.charAt(at++);
                if (c == '"') return out.toString();
                if (c < 0x20) throw error("Control character in string");
                if (c != '\\') { out.append(c); continue; }
                if (at >= text.length()) throw error("Unterminated escape");
                char escape = text.charAt(at++);
                switch (escape) {
                    case '"': case '\\': case '/': out.append(escape); break;
                    case 'b': out.append('\b'); break;
                    case 'f': out.append('\f'); break;
                    case 'n': out.append('\n'); break;
                    case 'r': out.append('\r'); break;
                    case 't': out.append('\t'); break;
                    case 'u':
                        if (at + 4 > text.length()) throw error("Short unicode escape");
                        int code = 0;
                        for (int i = 0; i < 4; i++) {
                            int digit = Character.digit(text.charAt(at++), 16);
                            if (digit < 0) throw error("Invalid unicode escape");
                            code = code * 16 + digit;
                        }
                        out.append((char) code);
                        break;
                    default: throw error("Invalid escape");
                }
            }
        }

        private Double number() throws IOException {
            int start = at;
            if (peek() == '-') at++;
            if (peek() == '0') at++;
            else {
                if (!digit(peek())) throw error("Invalid number");
                while (digit(peek())) at++;
            }
            if (peek() == '.') {
                at++;
                if (!digit(peek())) throw error("Invalid number");
                while (digit(peek())) at++;
            }
            if (peek() == 'e' || peek() == 'E') {
                at++;
                if (peek() == '+' || peek() == '-') at++;
                if (!digit(peek())) throw error("Invalid number");
                while (digit(peek())) at++;
            }
            try {
                double value = Double.parseDouble(text.substring(start, at));
                if (!Double.isFinite(value)) throw error("Number is not finite");
                return value;
            } catch (NumberFormatException invalid) {
                throw error("Invalid number");
            }
        }

        private void literal(String literal) throws IOException {
            if (!text.startsWith(literal, at)) throw error("Invalid literal");
            at += literal.length();
        }

        private void space() {
            while (at < text.length()) {
                char c = text.charAt(at);
                if (c != ' ' && c != '\t' && c != '\n' && c != '\r') return;
                at++;
            }
        }

        private char peek() { return at < text.length() ? text.charAt(at) : '\0'; }
        private static boolean digit(char c) { return c >= '0' && c <= '9'; }
        private IOException error(String message) { return new IOException("Invalid JSON: " + message); }
    }
}
