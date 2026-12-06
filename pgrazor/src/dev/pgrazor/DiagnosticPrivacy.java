package dev.pgrazor;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** INFO emits only fixed categories. Opt-in DEBUG adds bounded, per-category fields. */
final class DiagnosticPrivacy {
    static final String HEADER = "# diagnostics-v2: categories only";
    private static final Pattern SIZE = Pattern.compile("\\AverifiedBytes=([0-9]{1,18})(?: |\\z)");

    private DiagnosticPrivacy() {}

    static String info(String category, String detail, boolean approvedCategory) {
        if (category == null) return "[unknown-category]";
        if (!(approvedCategory || known(category)))
            return markerOnly(category) ? "[redacted-category]" : "[unknown-category]";
        return "[" + category + "]" + (detail == null || detail.isEmpty() ? "" : " [details omitted]");
    }

    static String debug(String category, String detail, boolean enabled) {
        if (!enabled || category == null) return null;
        // Each supported projection outputs only code-owned category names and enum-like fields.
        switch (category) {
            case "export-start": return "[export-start] stage=started";
            case "export-error": return "[export-error] stage=failed";
            case "export-complete": return "[export-complete] size=" + exportSize(detail);
            case "quick-ball-toast": return "[quick-ball-toast] stage=" + outcomeStage(detail);
            case "settings-save-error": return "[settings-save-error] stage=write-failed";
            case "settings-durability-unconfirmed": return "[settings-durability-unconfirmed] stage=directory-sync";
            default: return null;
        }
    }

    private static String exportSize(String detail) {
        if (detail == null) return "unknown";
        Matcher match = SIZE.matcher(detail);
        if (!match.find()) return "unknown";
        long bytes = Long.parseLong(match.group(1)); // at most 18 ASCII digits
        if (bytes < 1024) return "under-1KiB";
        if (bytes < 1024 * 1024) return "1KiB-to-1MiB";
        return "at-least-1MiB";
    }

    private static String outcomeStage(String detail) {
        if (detail == null) return "unknown";
        if (detail.startsWith("received ")) return "received";
        if (detail.startsWith("displayed ")) return "display-requested";
        if (detail.startsWith("suppressed ") || detail.startsWith("suppressed;")) return "suppressed";
        return "unknown";
    }

    // Reviewed literal emitters that may log an occurrence, but not the category or payload.
    private static boolean markerOnly(String category) {
        switch (category) {
            case "account-session-recovery": case "adventure-sync-dismiss-error": case "adventure-sync-dismissed":
            case "auto-ball": case "auto-lucky-egg": case "auto-max-diagnostic":
            case "auto-max-session": case "auto-raid-diagnostic": case "auto-raid-session":
            case "auto-rocket-diagnostic": case "auto-rocket-session": case "auto-star-piece":
            case "auto-throw": case "auto-throw-map": case "auto-transfer-keep-iv":
            case "auto-transfer-protection": case "auto-transfer-setting": case "autowalk-gpx-started":
            case "autowalk-gpx-teleport": case "autowalk-started": case "autowalk-stopped":
            case "battery": case "battle-options": case "bootstrap-error":
            case "bootstrap-ready": case "camera-probe-enabled": case "camera-sample-requested":
            case "catch-chance-overlay": case "catch-preview": case "compiled-host-ready":
            case "compiled-java-bridges-ready": case "compiled-java-bridges-unavailable": case "compiled-location-ready":
            case "conceal-username": case "conceal-username-text": case "cooldown-save-error":
            case "coordinates-set": case "disconnected": case "egg-preview-setting":
            case "encounter-berry-overlay": case "event-wild-safari": case "evolve-transfer":
            case "evolve-transfer-mode": case "evolve-transfer-species": case "evolve-transfer-stages":
            case "ez-dailies-diagnostic": case "ez-dailies-session": case "ez-dailies-step":
            case "feed-global": case "feed-login": case "feed-login-error":
            case "feed-login-nav": case "friend-level-up-lucky-egg": case "gadget-detail":
            case "gadget-detail-error": case "gadget-loaded": case "gadget-loading":
            case "gadget-not-ready": case "game-bridge": case "game-gadget-error":
            case "game-gadget-loaded": case "game-routes": case "gameplay-readiness":
            case "google-auth": case "gym-repeat": case "heartbeat-expired":
            case "heartbeat-restored": case "il2cpp-survey-enabled": case "interaction-probe-enabled":
            case "interaction-trace-requested": case "item-rules": case "iv-catch-overlay":
            case "iv-owned-overlay": case "joystick": case "joystick-locked":
            case "joystick-released": case "joystick-unlocked": case "live-map":
            case "location-delivery": case "location-delivery-error": case "location-delivery-state":
            case "location-spoofing": case "map-open": case "map-tap-applied":
            case "map-tap-mode": case "map-teleport": case "map-throw-toast":
            case "native-core-ready": case "native-core-unavailable": case "native-features-unavailable":
            case "native-transport-ready": case "overlay-layout": case "overlay-touch":
            case "overlays": case "panel-closed": case "panel-error":
            case "panel-ready": case "position": case "probe-consumer":
            case "pvp-keep": case "quick-spin-setting": case "quick-teleport":
            case "quick-walk": case "rocket-options": case "rooted-native-deferred":
            case "rooted-restart": case "rooted-restart-unavailable": case "route-gift-setting":
            case "route-progress": case "route-started": case "route-stopped":
            case "scene-probe-enabled": case "settings-defaults": case "settings-load-error":
            case "settings-open": case "settings-restored": case "shiny-scan-diagnostic":
            case "shiny-scan-found": case "shiny-scan-notification-error": case "shundo-sniper":
            case "skip-cutscenes": case "skip-teleport-confirm": case "smart-battle":
            case "smart-heal": case "stamp-rally": case "stamp-rally-diagnostic":
            case "stamp-rally-session": case "state-activation": case "state-load-error":
            case "state-restored": case "state-save-error": case "state-save-restored":
            case "storage-iv-mode": case "throw-always-hit": case "throw-curve":
            case "throw-grade": case "throw-variety": case "transfer-keep-all":
            case "transfer-keep-list": case "transfer-keep-species": case "transfer-overlay":
            case "update": case "vgp-trigger": case "walk-arrived":
            case "walk-cancelled": case "walk-started":
                return true;
            default:
                return false;
        }
    }

    private static boolean known(String category) {
        switch (category) {
            case "settings-save-error":
            case "settings-durability-unconfirmed":
            case "log-recovery":
            case "log-recovery-error":
            case "export-start":
            case "export-complete":
            case "export-error":
            case "cutscene-skip":
            case "quick-summary-setting":
            case "quick-ball-setting":
            case "quick-ball-toast":
            case "vgp-enabled":
            case "vgp-cooldown-guard":
                return true;
            default:
                return false;
        }
    }
}
