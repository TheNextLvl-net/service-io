package net.thenextlvl.effect;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HandleExitTest extends EffectTestBase {
    @Test
    void producesTheValueOfTheRun() {
        final var handle = Effect.async(() -> 7).runAsync();
        assertEquals(Exit.success(7), handle.exit().await(WAIT));
    }

    @Test
    void producesAFailureAsValue() {
        final var error = new IOException("broken");
        final var handle = Effect.<Integer>fail(error).runAsync();
        final var exit = handle.exit().await(WAIT);
        assertEquals(Cause.Kind.FAILURE, causeOf(exit).kind());
    }

    @Test
    void producesAnInterruptionOfTheRunAsValue() {
        final var handle = Effect.fromFuture(CompletableFuture<Integer>::new).runAsync();
        handle.cancel();
        final var exit = handle.exit().map(outcome -> outcome).await(WAIT);
        assertEquals(Cause.Kind.INTERRUPTION, causeOf(exit).kind());
        assertInstanceOf(CancellationException.class, causeOf(exit).error());
    }

    @Test
    void keepsAnInterruptionInsideTheRunFromTheWaitingEffect() {
        final var handle = Effect.fromFuture(() -> CompletableFuture.<Integer>failedFuture(new CancellationException("gone")))
                .runAsync();
        final var after = handle.exit()
                .map(exit -> exit.isSuccess() ? "value" : "interrupted: " + causeOf(exit).kind())
                .await(WAIT);
        assertEquals("interrupted: INTERRUPTION", after);
    }

    @Test
    void interruptingTheWaitingEffectDoesNotCancelTheRun() throws InterruptedException {
        final var release = new CountDownLatch(1);
        final var handle = Effect.async(() -> {
            release.await();
            return 1;
        }).runAsync();
        final var waited = handle.exit().timeout(Duration.ofMillis(50)).exit().await(WAIT);
        assertEquals(Cause.Kind.TIMEOUT, causeOf(waited).kind());
        assertFalse(handle.isDone());
        release.countDown();
        assertEquals(1, handle.await(WAIT));
    }

    @Test
    void waitsWithoutBlockingAThread() throws InterruptedException {
        final var release = new CountDownLatch(1);
        final var handle = Effect.async(() -> {
            release.await();
            return 2;
        }).runAsync();
        final var waiting = handle.exit().runAsync();
        assertFalse(waiting.isDone());
        release.countDown();
        assertTrue(release.await(1, TimeUnit.SECONDS));
        assertEquals(Exit.success(2), waiting.await(WAIT));
    }
}
