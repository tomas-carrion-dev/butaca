package com.butaca.core.invariants;

import java.util.Random;
import java.util.stream.LongStream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Invariants 1, 2, 3, 4, 5 and 8 with many random purchases at once, failures and restarts.
 *
 * <p>By default, one run with a new seed. {@code -Dinvariants.runs=20} asks for more, each one with its own
 * seed. {@code -Dinvariants.seed=...} sets the seed, and then every run uses it.
 */
class RandomPurchasesTest {

    private static final String SEED = "invariants.seed";
    private static final String RUNS = "invariants.runs";

    static LongStream seeds() {
        int runs = Integer.getInteger(RUNS, 1);
        var seed = Long.getLong(SEED);
        return seed == null
                ? new Random().longs(runs)
                : LongStream.generate(() -> seed).limit(runs);
    }

    @ParameterizedTest(name = "seed {0}")
    @MethodSource("seeds")
    void everythingAddsUp(long seed) {
        System.out.println("RandomPurchasesTest seed: " + seed);
        long start = System.nanoTime();
        try (var market = new Market(seed)) {
            String totals = market.run();
            System.out.println("RandomPurchasesTest seed " + seed + " took "
                    + (System.nanoTime() - start) / 1_000_000_000 + " s: " + totals);
        } catch (Exception | AssertionError e) {
            throw new AssertionError(howToRepeat(seed) + "\n" + e.getMessage(), e);
        }
    }

    private static String howToRepeat(long seed) {
        return """
                Failed with seed %1$d. To repeat it, from backend/:
                ./mvnw test -pl core -am -Dtest=RandomPurchasesTest -Dsurefire.failIfNoSpecifiedTests=false \
                -D%2$s=%1$d -D%3$s=5
                The seed repeats what each buyer decides, not the exact order between threads. That is why the \
                command runs it several times.""".formatted(seed, SEED, RUNS);
    }
}
