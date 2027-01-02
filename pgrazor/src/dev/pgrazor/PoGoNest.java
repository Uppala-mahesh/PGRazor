package dev.pgrazor;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Read only the public first page. No accounts, location query or trainer identities. */
final class PoGoNest {
    private static final String PAGE = "https://pogonest.com/nests/";
    private static final Pattern IMAGE = Pattern.compile("/api/pokemon/scaled/128/([0-9]{1,4})[.]webp");
    private static final Pattern MAP = Pattern.compile("https://pogonest[.]com/map/[?]park=([A-Za-z0-9_-]+)&ll=(-?[0-9.]+),(-?[0-9.]+)");
    private static final long MAX_CYCLE_SECONDS = 14L*24*60*60;

    static byte[] download() throws IOException {
        HttpURLConnection c = (HttpURLConnection)new URL(PAGE).openConnection();
        try {
            c.setConnectTimeout(6000); c.setReadTimeout(6000);
            c.setInstanceFollowRedirects(false); c.setUseCaches(false);
            if (c.getResponseCode() != HttpURLConnection.HTTP_OK || c.getContentLength() > GpxCodec.MAX_BYTES)
                throw new IOException("PoGO Nest unavailable.");
            try (InputStream in = c.getInputStream()) {
                return convert(new String(GpxCodec.readBounded(in),StandardCharsets.UTF_8),System.currentTimeMillis()/1000);
            }
        } finally { c.disconnect(); }
    }

    static byte[] convert(String page,long now) throws IOException {
        String marker = "var FIRST = ";
        int start = page.indexOf(marker), end = page.indexOf('\n',start);
        if (start < 0 || end < 0) throw new IOException("Missing nest directory.");
        String data = page.substring(start+marker.length(),end).trim();
        if (!data.startsWith("{") || !data.endsWith("};")) throw new IOException("Incomplete nest directory.");
        try {
            JSONObject board = new JSONObject(data.substring(0,data.length()-1));
            long migration = board.getLong("mig"), next = board.getLong("next");
            if (migration <= 0 || now < migration || now >= next || next-migration > MAX_CYCLE_SECONDS
                    || board.getInt("page") != 1 || !"new".equals(board.getString("sort")))
                throw new IOException("Invalid migration.");
            JSONArray items = board.getJSONArray("items");
            if (items.length() > NestCatalog.MAX_ROWS) throw new IOException("Too many reports.");
            int count = 0;
            long latest = migration;
            StringBuilder points = new StringBuilder();
            for (int i=0; i<items.length(); i++) {
                JSONObject row = items.getJSONObject(i);
                if (row.getInt("old") != 0) continue;
                long at = row.getLong("t");
                Matcher image = IMAGE.matcher(row.getString("img"));
                Matcher map = MAP.matcher(row.getString("map"));
                if (at < migration || at > now || !image.matches() || !map.matches()
                        || !map.group(1).equals(row.getString("park"))) continue;
                int dex = Integer.parseInt(image.group(1));
                if (dex < 1 || dex > 1025) continue;
                String name = row.getString("name").trim();
                if (name.isEmpty() || name.length()>120) continue;
                points.append("<wpt lat=\"").append(map.group(2)).append("\" lon=\"").append(map.group(3))
                    .append("\"><time>").append(Instant.ofEpochSecond(at)).append("</time><name>")
                    .append(GpxCodec.escape(name)).append("</name><src>PoGO Nest · community report</src>")
                    .append("<extensions><pg:nest dex=\"").append(dex).append("\" expires=\"")
                    .append(Instant.ofEpochSecond(next)).append("\"/></extensions></wpt>\n");
                count++;
                latest = Math.max(latest,at);
            }
            if (count == 0 && board.getInt("live") != 0) throw new IOException("Missing active reports.");
            String xml = "<gpx version=\"1.1\" creator=\"PGRazor\" xmlns=\"http://www.topografix.com/GPX/1/1\" xmlns:pg=\""
                + NestCatalog.NS + "\">\n<metadata><time>" + Instant.ofEpochSecond(latest)
                + "</time><extensions><pg:catalog count=\"" + count + "\"/></extensions></metadata>\n" + points + "</gpx>\n";
            return xml.getBytes(StandardCharsets.UTF_8);
        } catch (JSONException | RuntimeException bad) { throw new IOException("Unreadable PoGO Nest page.",bad); }
    }
}
