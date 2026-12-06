package dev.pgrazor;

/** Fixed examples: no event input, private values, network calls or notification delivery. */
final class LocalNotificationPreview {
    private LocalNotificationPreview() {}

    static String message() {
        return "Sample only. Nothing is sent.\n\n"
            + "Feed hint · Unverified\nA feed report isn’t confirmation.\n\n"
            + "Recorded result · Example\nThis illustrates a result already recorded elsewhere.\n\n"
            + "Account and location details are not included.";
    }
}
