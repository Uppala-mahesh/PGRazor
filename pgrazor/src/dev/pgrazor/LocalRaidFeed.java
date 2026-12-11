package dev.pgrazor;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Dedicated preferences for the optional self-hosted local raid feed. The URL and token live in their
 * own file and never in settings backups; the token is only sent as a Bearer header to that URL.
 */
final class LocalRaidFeed {
    private LocalRaidFeed() {}

    private static final String PREFS = "pgrazor-local-raids-v1";
    private static final String KEY_ENABLED = "enabled", KEY_URL = "url", KEY_TOKEN = "token";

    static final class Config {
        boolean enabled;
        String url = "", token = "";

        Config copy() {
            Config c = new Config();
            c.enabled = enabled;
            c.url = url;
            c.token = token;
            return c;
        }

        boolean hasUrl() { return url != null && !url.isEmpty(); }
        boolean configured() { return enabled && hasUrl(); }
    }

    private static SharedPreferences prefs(Context context) {
        Context app = context == null ? null : context.getApplicationContext();
        return app == null ? null : app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Reads the stored values; a malformed URL is treated as not set instead of failing the dialog. */
    static Config read(Context context) {
        Config c = new Config();
        SharedPreferences p = prefs(context);
        if (p == null) return c;
        c.enabled = p.getBoolean(KEY_ENABLED, false);
        try { c.url = LocalRaidFeedData.normalizeUrl(p.getString(KEY_URL, "")); }
        catch (IllegalArgumentException bad) { c.url = ""; }
        try { c.token = LocalRaidFeedData.normalizeToken(p.getString(KEY_TOKEN, "")); }
        catch (IllegalArgumentException bad) { c.token = ""; }
        if (!c.hasUrl()) c.enabled = false;
        return c;
    }

    /** Validates and stores the values. Throws IllegalArgumentException with a user-facing message. */
    static void save(Context context, Config config) {
        if (config == null) throw new IllegalArgumentException("Invalid local raid feed settings.");
        String url = LocalRaidFeedData.normalizeUrl(config.url);
        String token = LocalRaidFeedData.normalizeToken(config.token);
        if (config.enabled && url.isEmpty()) throw new IllegalArgumentException("Set a local raid feed URL first.");
        SharedPreferences p = prefs(context);
        if (p == null) throw new IllegalArgumentException("Settings are not available.");
        p.edit().putBoolean(KEY_ENABLED, config.enabled && !url.isEmpty())
            .putString(KEY_URL, url).putString(KEY_TOKEN, token).apply();
        config.url = url;
        config.token = token;
        config.enabled = config.enabled && !url.isEmpty();
    }
}
