package dev.pgrazor;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Set;

/**
 * Offline checks for the PoGoAPI nesting pool: disk-cache TTL, ETag storage, parsing bounds and
 * eligibility. Uses a fixture file and an injected clock; no network is contacted.
 */
public final class PogoApiNestingTest {
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        check(args.length == 1, "Pass the nesting fixture path.");
        String fixture = new String(Files.readAllBytes(Paths.get(args[0])), StandardCharsets.UTF_8);
        File directory = Files.createTempDirectory("pgrazor-nesting-test").toFile();
        final long[] clock = {1_700_000_000_000L};
        try {
            PogoApiNesting.install(directory, PogoApiNesting.TTL_MS, () -> clock[0]);
            check(PogoApiNesting.writeCache(directory, clock[0], "\"etag-1\"", fixture), "cache write succeeds");

            // A fresh disk entry is used without a request; install() cleared the memory copy first.
            PogoApiNesting.install(directory, PogoApiNesting.TTL_MS, () -> clock[0]);
            Set<Integer> dex = PogoApiNesting.nestingDex();
            check(dex.size() == 3, "fixture yields three valid dex numbers");
            check(dex.contains(16) && dex.contains(19) && dex.contains(133), "fixture ids are read");
            check(PogoApiNesting.isEligible(19), "eligible species is recognised");
            check(!PogoApiNesting.isEligible(25), "species outside the pool is not eligible");
            check(!PogoApiNesting.isEligible(0) && !PogoApiNesting.isEligible(-1), "non-positive dex is never eligible");

            // The 24-hour window is measured from the stored fetch time, not the file mtime.
            clock[0] += 23L * 60 * 60 * 1000;
            check(PogoApiNesting.nestingDex().equals(dex), "memory entry stays valid for 23 hours");
            check(PogoApiNesting.fresh(clock[0] - PogoApiNesting.TTL_MS + 1, clock[0], PogoApiNesting.TTL_MS),
                "an entry one millisecond younger than 24 hours is fresh");
            check(!PogoApiNesting.fresh(clock[0] - PogoApiNesting.TTL_MS, clock[0], PogoApiNesting.TTL_MS),
                "an entry exactly 24 hours old is stale");

            // Malformed and oversized bodies are rejected without an exception.
            check(PogoApiNesting.parse("not json").isEmpty(), "garbage yields an empty pool");
            check(PogoApiNesting.parse("[{\"pokemon_id\":2001},{\"pokemon_id\":0},{\"pokemon_id\":-4}]").isEmpty(),
                "out-of-range ids are ignored");
            check(PogoApiNesting.parse("{\"16\":\"Pidgey\",\"25\":\"Pikachu\"}").size() == 2,
                "a dex-keyed object is accepted");
            char[] padding = new char[PogoApiNesting.MAX_BYTES + 1];
            java.util.Arrays.fill(padding, ' ');
            String tooLarge = fixture + new String(padding);
            check(!PogoApiNesting.writeCache(directory, clock[0], "", tooLarge), "oversized bodies are refused");

            // No cache directory: an empty pool, never a crash.
            PogoApiNesting.install(null);
            check(PogoApiNesting.nestingDex().isEmpty(), "a missing cache directory yields an empty pool");
        } finally {
            File[] files = directory.listFiles();
            if (files != null) for (File file : files) file.delete();
            directory.delete();
        }
        System.out.println("PASS: PoGoAPI nesting disk cache, 24-hour TTL, parsing bounds and eligibility");
    }
}
