package net.thenextlvl.effect;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AllTest extends EffectTestBase {
    @Test
    void collectsInOrder() {
        final var values = Effect.all(
                Effect.async(() -> {
                    Thread.sleep(30);
                    return 1;
                }),
                Effect.sync(() -> 2),
                Effect.succeed(3)
        ).await(WAIT);
        assertEquals(List.of(1, 2, 3), values);
    }

    @Test
    void emptyIsEmpty() {
        assertEquals(List.of(), Effect.all(List.<Effect<Integer>>of()).await(WAIT));
    }

    @Test
    void asyncEffectsRunInParallel() {
        final var bothRunning = new CountDownLatch(2);
        final Effect<Boolean> waitForOther = Effect.async(() -> {
            bothRunning.countDown();
            return bothRunning.await(5, TimeUnit.SECONDS);
        });
        assertEquals(List.of(true, true), Effect.all(waitForOther, waitForOther).await(WAIT));
    }

    @Test
    void firstFailureInterruptsTheOthers() {
        final var future = new CompletableFuture<Integer>();
        final var after = new AtomicBoolean();
        final var started = System.nanoTime();
        final var exit = Effect.all(
                Effect.fromFuture(() -> future).map(value -> {
                    after.set(true);
                    return value;
                }),
                Effect.<Integer>fail(new IOException("down")).delay(Duration.ofMillis(10))
        ).exit().await(WAIT);
        assertEquals(Cause.Kind.FAILURE, causeOf(exit).kind());
        assertTrue(System.nanoTime() - started < TimeUnit.SECONDS.toNanos(2));
        future.complete(1);
        sleep(50);
        assertFalse(after.get());
    }

    @Test
    void zipCombines() {
        assertEquals("a1", Effect.async(() -> "a").zip(Effect.sync(() -> 1), (a, b) -> a + b).await(WAIT));
    }

    @Test
    void cancellingInterruptsChildren() {
        final var after = new AtomicBoolean();
        final var handle = Effect.all(
                Effect.fromFuture(CompletableFuture<Integer>::new).map(value -> {
                    after.set(true);
                    return value;
                }),
                Effect.fromFuture(CompletableFuture<Integer>::new)
        ).runAsync();
        handle.cancel();
        assertEquals(Cause.Kind.INTERRUPTION, causeOf(awaitExit(handle)).kind());
        sleep(50);
        assertEquals(0, runtime.running());
        assertFalse(after.get());
    }
}
