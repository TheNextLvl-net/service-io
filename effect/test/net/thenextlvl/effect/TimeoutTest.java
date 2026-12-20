package net.thenextlvl.effect;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TimeoutTest extends EffectTestBase {
    @Test
    void finishesInTime() {
        assertEquals(1, Effect.async(() -> 1).timeout(WAIT).await(WAIT));
    }

    @Test
    void failsWithTimeout() {
        final var started = System.nanoTime();
        final var exit = Effect.fromFuture(CompletableFuture::new).timeout(Duration.ofMillis(50)).exit().await(WAIT);
        final var cause = causeOf(exit);
        assertEquals(Cause.Kind.TIMEOUT, cause.kind());
        assertInstanceOf(TimeoutException.class, cause.error());
        assertTrue(System.nanoTime() - started < TimeUnit.SECONDS.toNanos(2));
    }

    @Test
    void stepsAfterTheTimeoutDoNotRun() throws InterruptedException {
        final var release = new CountDownLatch(1);
        final var slowFinished = new CountDownLatch(1);
        final var inside = new AtomicBoolean();
        final var outside = new AtomicBoolean();
        final var exit = Effect.async(() -> {
                    release.await();
                    slowFinished.countDown();
                    return 1;
                })
                .map(value -> {
                    inside.set(true);
                    return value;
                })
                .thenSync(value -> {
                    inside.set(true);
                    return value;
                })
                .timeout(Duration.ofMillis(50))
                .map(value -> {
                    outside.set(true);
                    return value;
                })
                .exit()
                .await(WAIT);
        assertEquals(Cause.Kind.TIMEOUT, causeOf(exit).kind());
        release.countDown();
        assertTrue(slowFinished.await(5, TimeUnit.SECONDS));
        sleep(100);
        assertFalse(inside.get());
        assertFalse(outside.get());
    }

    @Test
    void timeoutInterruptsWaitingWork() {
        final var future = new CompletableFuture<Integer>();
        final var after = new AtomicBoolean();
        final var exit = Effect.fromFuture(() -> future)
                .map(value -> {
                    after.set(true);
                    return value;
                })
                .timeout(Duration.ofMillis(30))
                .exit()
                .await(WAIT);
        assertEquals(Cause.Kind.TIMEOUT, causeOf(exit).kind());
        future.complete(1);
        sleep(50);
        assertFalse(after.get());
        assertEquals(0, runtime.running());
    }

    @Test
    void finalizersRunOnTimeout() throws InterruptedException {
        final var finalized = new CountDownLatch(1);
        final var exit = Effect.fromFuture(CompletableFuture::new)
                .ensuring(finalized::countDown)
                .timeout(Duration.ofMillis(20))
                .exit()
                .await(WAIT);
        assertEquals(Cause.Kind.TIMEOUT, causeOf(exit).kind());
        assertTrue(finalized.await(5, TimeUnit.SECONDS));
    }
}
