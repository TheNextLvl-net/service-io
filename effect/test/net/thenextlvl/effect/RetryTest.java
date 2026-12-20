package net.thenextlvl.effect;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RetryTest extends EffectTestBase {
    @Test
    void retriesUntilSuccess() {
        final var attempts = new AtomicInteger();
        final var value = Effect.async(() -> {
            if (attempts.incrementAndGet() < 3) throw new IOException("flaky");
            return "done";
        }).retry(5).await(WAIT);
        assertEquals("done", value);
        assertEquals(3, attempts.get());
    }

    @Test
    void givesUpAfterTheLimit() {
        final var attempts = new AtomicInteger();
        final var exit = Effect.of(() -> {
            attempts.incrementAndGet();
            throw new IOException("down");
        }).retry(2).exit().await(WAIT);
        assertEquals(Cause.Kind.FAILURE, causeOf(exit).kind());
        assertEquals(3, attempts.get());
    }

    @Test
    void waitsBetweenAttempts() {
        final var attempts = new AtomicInteger();
        final var started = System.nanoTime();
        Effect.of(() -> {
            if (attempts.incrementAndGet() < 3) throw new IOException("flaky");
            return 1;
        }).retry(3, Duration.ofMillis(50)).await(WAIT);
        assertTrue(System.nanoTime() - started >= Duration.ofMillis(100).toNanos());
    }

    @Test
    void retriesTimeoutsButNotInterruptions() {
        final var attempts = new AtomicInteger();
        final var exit = Effect.defer(() -> {
            attempts.incrementAndGet();
            return Effect.fromFuture(CompletableFuture::new);
        }).timeout(Duration.ofMillis(10)).retry(2).exit().await(WAIT);
        assertEquals(Cause.Kind.TIMEOUT, causeOf(exit).kind());
        assertEquals(3, attempts.get());

        final var interrupted = new AtomicInteger();
        final var handle = Effect.defer(() -> {
            interrupted.incrementAndGet();
            return Effect.fromFuture(CompletableFuture::new);
        }).retry(5).runAsync();
        handle.cancel();
        assertEquals(Cause.Kind.INTERRUPTION, causeOf(awaitExit(handle)).kind());
        assertEquals(1, interrupted.get());
    }

    @Test
    void rejectsNegativeCounts() {
        assertThrows(IllegalArgumentException.class, () -> Effect.succeed(1).retry(-1));
    }
}
