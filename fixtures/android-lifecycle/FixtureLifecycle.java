/** Test-only lifecycle for owned resources; no process injection or hooks. */
final class FixtureLifecycle {
    record Build(long versionCode, String elfBuildId) {
        Build {
            if (versionCode <= 0 || elfBuildId == null ||
                    !elfBuildId.matches("(?:[0-9a-f]{2})+")) {
                throw new IllegalArgumentException("Invalid fixture build identity");
            }
        }
    }

    interface Resource {
        void start();
        void stop();
    }

    private final Build expected;
    private final Resource resource;
    private boolean cleanupPending;
    private boolean ready;

    FixtureLifecycle(Build expected, Resource resource) {
        this.expected = expected;
        this.resource = resource;
    }

    synchronized void load(Build seen) {
        if (!expected.equals(seen)) {
            throw new IllegalArgumentException(
                "Unsupported fixture build: expected " + expected + ", seen " + seen);
        }
        if (ready) return;
        if (cleanupPending) throw new IllegalStateException("Fixture cleanup pending");
        cleanupPending = true;
        try {
            resource.start();
            ready = true;
        } catch (RuntimeException | Error failure) {
            try {
                teardown();
            } catch (RuntimeException | Error cleanupFailure) {
                if (cleanupFailure != failure) failure.addSuppressed(cleanupFailure);
            }
            throw failure;
        }
    }

    synchronized boolean ready() { return ready; }

    synchronized void teardown() {
        ready = false;
        if (!cleanupPending) return;
        resource.stop();
        cleanupPending = false;
    }
}
