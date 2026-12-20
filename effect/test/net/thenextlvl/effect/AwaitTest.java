package net.thenextlvl.effect;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AwaitTest extends EffectTestBase {
    @Test
    void neverWaitsLongerThanTheTimeout() {
        final var started = System.nanoTime();
        final var thrown = assertThrows(EffectException.class,
                () -> Effect.fromFuture(CompletableFuture::new).await(Duration.ofMillis(50)));
        assertEquals(Cause.Kind.TIMEOUT, thrown.reason().kind());
        final var elapsed = System.nanoTime() - started;
        assertTrue(elapsed >= Duration.ofMillis(50).toNanos());
        assertTrue(elapsed < TimeUnit.SECONDS.toNanos(2));
    }

    @Test
    void timeoutInterruptsTheEffect() {
        final var future = new CompletableFuture<Integer>();
        final var after = new AtomicBoolean();
        assertThrows(EffectException.class, () -> Effect.fromFuture(() -> future).map(value -> {
            after.set(true);
            return value;
        }).await(Duration.ofMillis(20)));
        future.complete(1);
        sleep(50);
        assertFalse(after.get());
        assertTrue(reports.isEmpty());
    }

    @Test
    void restoresTheInterruptFlag() {
        Thread.currentThread().interrupt();
        final var thrown = assertThrows(EffectException.class, () -> Effect.fromFuture(CompletableFuture::new).await(WAIT));
        assertTrue(Thread.interrupted());
        assertEquals(Cause.Kind.INTERRUPTION, thrown.reason().kind());
    }

    @Test
    void awaitingOnTheContextTheEffectNeedsDoesNotDeadlock() throws Exception {
        final var result = syncExecutor.submit(() -> Effect.async(EffectTestBase::thread)
                .thenSync(first -> List.of(first, thread()))
                .flatMap(names -> Effect.sleep(Duration.ofMillis(10)).map(ignored -> names.get(1) + "/" + thread()))
                .await(WAIT)).get(10, TimeUnit.SECONDS);
        assertEquals("fake-sync/fake-sync", result);
    }

    @Test
    void awaitingOnAnAsyncWorkerForAnAsyncStep() throws Exception {
        final var result = asyncExecutor.submit(() -> Effect.sync(() -> 1)
                .thenAsync(value -> thread())
                .await(WAIT)).get(10, TimeUnit.SECONDS);
        assertTrue(result.startsWith("fake-async-"));
    }

    @Test
    void syncEffectsRunInlineWhenAwaitedOnTheServerThread() throws Exception {
        final var result = syncExecutor.submit(() -> Effect.sync(EffectTestBase::thread).await(WAIT)).get(10, TimeUnit.SECONDS);
        assertEquals("fake-sync", result);
    }

    @Test
    void handleAwaitDoesNotCancel() {
        final var future = new CompletableFuture<Integer>();
        final var handle = Effect.fromFuture(() -> future).runAsync();
        final var thrown = assertThrows(EffectException.class, () -> handle.await(Duration.ofMillis(20)));
        assertEquals(Cause.Kind.TIMEOUT, thrown.reason().kind());
        future.complete(7);
        assertEquals(7, handle.await(WAIT));
    }

    @Test
    void zeroTimeoutStillReturnsFinishedWork() {
        assertEquals(1, Effect.succeed(1).await(Duration.ZERO));
    }

    @Test
    void handleAwaitOnTheServerThreadRunsStepsOfChildrenCreatedBeforeTheAwait() throws Exception {
        final var release = new CountDownLatch(1);
        final var handle = Effect.async(() -> {
            release.await();
            return 1;
        }).thenSync(value -> thread()).timeout(WAIT).runAsync();
        final var result = syncExecutor.submit(() -> {
            new Thread(() -> {
                sleep(100);
                release.countDown();
            }, "releaser").start();
            return handle.await(WAIT);
        }).get(10, TimeUnit.SECONDS);
        assertEquals("fake-sync", result);
    }
}
