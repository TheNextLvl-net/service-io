package net.thenextlvl.effect;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepeatUntilTest extends EffectTestBase {
    @Test
    void repeatsUntilTheValueMatches() {
        final var runs = new AtomicInteger();
        final var started = System.nanoTime();
        assertEquals(3, Effect.async(runs::incrementAndGet)
                .repeatUntil(value -> value == 3, Duration.ofMillis(30)).await(WAIT));
        assertEquals(3, runs.get());
        assertTrue(System.nanoTime() - started >= Duration.ofMillis(60).toNanos());
    }

    @Test
    void doesNotWaitForAMatchingValue() {
        assertEquals(1, Effect.succeed(1).repeatUntil(value -> true, Duration.ofHours(1)).await(WAIT));
    }

    @Test
    void aFailureEndsIt() {
        final var runs = new AtomicInteger();
        final var exit = Effect.of(() -> {
            if (runs.incrementAndGet() == 2) throw new IOException("down");
            return 1;
        }).repeatUntil(value -> false, Duration.ofMillis(1)).exit().await(WAIT);
        assertEquals(Cause.Kind.FAILURE, causeOf(exit).kind());
        assertEquals(2, runs.get());
    }

    @Test
    void aTimeoutEndsItAlsoInsideAnUninterruptibleEffect() {
        final var runs = new AtomicInteger();
        final var exit = Effect.of(runs::incrementAndGet).repeatUntil(value -> false, Duration.ofMillis(5))
                .timeout(Duration.ofMillis(60)).uninterruptible().exit().await(WAIT);
        assertEquals(Cause.Kind.TIMEOUT, causeOf(exit).kind());
        final var after = runs.get();
        sleep(40);
        assertEquals(after, runs.get());
    }

    @Test
    void manyRunsDoNotGrowTheStack() {
        final var runs = new AtomicInteger();
        assertEquals(20_000, Effect.of(runs::incrementAndGet)
                .repeatUntil(value -> value == 20_000, Duration.ZERO).await(Duration.ofSeconds(20)));
    }
}
