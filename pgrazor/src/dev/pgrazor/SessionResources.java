package dev.pgrazor;

import java.util.Locale;

/** Refresh only while the session page is visible. A running export owns the storage reader. */
final class SessionResources {
    static final long FRESH_MS = 2 * 60_000L;
    private String profile;
    private long requested = -1;

    static boolean fresh(long now, long at) {
        return at >= 0 && at <= now && now - at < FRESH_MS;
    }

    boolean request(String owner, long elapsed, boolean visible, boolean ready, boolean current) {
        if (owner == null || owner.isEmpty()) return false;
        if (!owner.equals(profile)) {
            profile = owner;
            requested = -1;
        }
        if (!visible || !ready || current || fresh(elapsed, requested)) return false;
        requested = elapsed;
        return true;
    }

    static String balance(double balance, SessionStatsHistory.Change session) {
        if (session == null || !Double.isFinite(balance) || balance < 0) return "Waiting for Stardust balance";
        long spent = (long) session.get(SessionStatsHistory.DUST_SPENT);
        long gained = (long) session.get(SessionStatsHistory.DUST);
        String line = String.format(Locale.US, "%,d Stardust", (long) balance);
        if (session.coveredMs > 0)
            line += String.format(Locale.US, " · %,d spent · %+,d net", spent, gained - spent);
        return line;
    }

    static String pace(SessionStatsHistory.Change session) {
        if (session == null || session.coveredMs < SessionStatsHistory.SLOT_MS) return "";
        double hours = (double) session.coveredMs / SessionStatsHistory.HOUR_MS;
        return String.format(Locale.US, "%,d catches/h · %,d XP/h", Math.round(session.get(SessionStatsHistory.CAUGHT) / hours),
            Math.round(session.get(SessionStatsHistory.XP) / hours));
    }
}
