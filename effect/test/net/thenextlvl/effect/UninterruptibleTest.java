package net.thenextlvl.effect;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UninterruptibleTest extends EffectTestBase {
    @Test
    void finishesEveryStepBeforeTheInterruptionTakesEffect() throws InterruptedException {
        final var started = new CountDownLatch(1);
        final var finished = new CountDownLatch(1);
        final var continued = new AtomicBoolean();
        final var handle = Effect.run(started::countDown)
                .andThen(Effect.sleep(Duration.ofMillis(100)))
                .andThen(Effect.run(finished::countDown))
                .uninterruptible()
                .andThen(Effect.run(() -> continued.set(true)))
                .runAsync();
        assertTrue(started.await(5, TimeUnit.SECONDS));
        handle.cancel();
        assertTrue(finished.await(5, TimeUnit.SECONDS));
        Thread.sleep(50);
        assertFalse(continued.get(), "the effect continued after it was interrupted");
    }

    @Test
    void finishesWhileTheRuntimeCloses() throws InterruptedException {
        final var started = new CountDownLatch(1);
        final var steps = new CopyOnWriteArrayList<String>();
        Effect.run(started::countDown)
                .andThen(Effect.sleep(Duration.ofMillis(100)))
                .andThen(Effect.async(() -> steps.add("async")))
                .andThen(Effect.sync(() -> steps.add("sync")))
                .andThen(Effect.all(Effect.async(() -> steps.add("child"))))
                .andThen(Effect.async(() -> steps.add("timeout")).timeout(WAIT))
                .uninterruptible()
                .andThen(Effect.run(() -> steps.add("continued")))
                .fork();
        assertTrue(started.await(5, TimeUnit.SECONDS));
        runtime.close();
        assertEquals(List.of("async", "sync", "child", "timeout"), steps);
    }

    @Test
    void runsStepsOfTheClosingThread() throws Exception {
        final var started = new CountDownLatch(1);
        final var finished = new AtomicBoolean();
        Effect.run(started::countDown)
                .andThen(Effect.sleep(Duration.ofMillis(100)))
                .andThen(Effect.sync(() -> finished.set(true)))
                .uninterruptible()
                .fork();
        assertTrue(started.await(5, TimeUnit.SECONDS));
        assertTrue(syncExecutor.submit(() -> {
            runtime.close();
            return finished.get();
        }).get(10, TimeUnit.SECONDS));
    }

    @Test
    void timeoutsInsideStillInterrupt() {
        final var exit = awaitExit(Effect.sleep(WAIT).timeout(Duration.ofMillis(50)).uninterruptible().runAsync());
        assertEquals(Cause.Kind.TIMEOUT, causeOf(exit).kind());
    }

    @Test
    void handlesACancelledFuture() {
        final var handled = Effect.<String>fromFuture(() -> {
            final var future = new CompletableFuture<String>();
            future.cancel(false);
            return future;
        }).catchAll(problem -> Effect.succeed("handled")).uninterruptible();
        assertEquals("handled", handled.await(WAIT));
    }

    @Test
    void finalizersRunIfAnInterruptionIsPending() throws InterruptedException {
        final var started = new CountDownLatch(1);
        final var release = new CountDownLatch(1);
        final var finalized = new CountDownLatch(1);
        final var handle = Effect.async(() -> {
            started.countDown();
            while (release.getCount() > 0) Thread.onSpinWait();
            throw new IllegalStateException("failed");
        }).ensuring(finalized::countDown).runAsync();
        assertTrue(started.await(5, TimeUnit.SECONDS));
        handle.cancel();
        release.countDown();
        assertTrue(finalized.await(5, TimeUnit.SECONDS), "the finalizer did not run");
    }
}
