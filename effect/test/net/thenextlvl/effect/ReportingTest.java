package net.thenextlvl.effect;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReportingTest extends EffectTestBase {
    private void awaitReports(final int count) {
        final var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (reports.size() < count && System.nanoTime() < deadline) sleep(10);
    }

    @Test
    void forkedFailuresAreReported() {
        Effect.async(() -> {
            throw new IOException("lost");
        }).fork();
        awaitReports(1);
        assertEquals(1, reports.size());
        assertEquals(Cause.Kind.FAILURE, reports.getFirst().kind());
        assertInstanceOf(IOException.class, reports.getFirst().error());
    }

    @Test
    void forkedSuccessIsNotReported() {
        Effect.async(() -> 1).fork();
        sleep(50);
        assertTrue(reports.isEmpty());
    }

    @Test
    void observedFailuresAreNotReported() {
        final var handle = Effect.async(() -> {
            throw new IOException("seen");
        }).runAsync();
        awaitExit(handle);
        Effect.fail(new IOException()).exit().await(WAIT);
        Effect.fail(new IOException()).toFuture().exceptionally(e -> null).join();
        sleep(50);
        assertTrue(reports.isEmpty());
    }

    @Test
    void droppedHandlesAreReported() {
        dropFailingHandle();
        final var deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (reports.isEmpty() && System.nanoTime() < deadline) {
            System.gc();
            sleep(20);
        }
        assertEquals(1, reports.size());
        assertInstanceOf(IOException.class, reports.getFirst().error());
    }

    private void dropFailingHandle() {
        Effect.fail(new IOException("dropped")).runAsync();
    }

    @Test
    void cancelledEffectsAreNotReported() {
        final var handle = Effect.fromFuture(CompletableFuture::new).runAsync();
        handle.cancel();
        awaitExit(handle);
        sleep(50);
        assertTrue(reports.isEmpty());
    }

    @Test
    void closingTheRuntimeInterruptsPendingEffects() {
        final var handle = Effect.fromFuture(CompletableFuture::new).runAsync();
        Effect.fromFuture(CompletableFuture::new).fork();
        assertEquals(2, runtime.running());
        runtime.close();
        assertEquals(Cause.Kind.INTERRUPTION, causeOf(awaitExit(handle)).kind());
        awaitReports(1);
        assertEquals(1, reports.size());
        assertEquals(Cause.Kind.INTERRUPTION, reports.getFirst().kind());
        assertEquals(0, runtime.running());
    }

    @Test
    void closedRuntimesStopEffectsAtTheirNextHop() {
        final var future = new CompletableFuture<Integer>();
        final var handle = Effect.fromFuture(() -> future).thenSync(value -> value).runAsync();
        final var closed = EffectRuntime.builder().build();
        closed.close();
        runtime.close();
        future.complete(1);
        assertEquals(Cause.Kind.INTERRUPTION, causeOf(awaitExit(handle)).kind());
    }

    @Test
    void failingObserversAndReportersDoNotBreakAnything() {
        runtime.close();
        final var broken = EffectRuntime.builder().reporter(cause -> {
            throw new IllegalStateException("broken reporter");
        }).build().install();
        try {
            Effect.fail(new IOException()).fork();
            final var handle = Effect.succeed(1).runAsync().onExit(exit -> {
                throw new IllegalStateException("broken observer");
            });
            assertEquals(1, handle.await(WAIT));
        } finally {
            broken.close();
        }
    }
}
