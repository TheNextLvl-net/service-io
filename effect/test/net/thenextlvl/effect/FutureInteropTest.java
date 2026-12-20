package net.thenextlvl.effect;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FutureInteropTest extends EffectTestBase {
    @Test
    void fromFutureCallsTheSupplierOnEachRun() {
        final var calls = new AtomicInteger();
        final var effect = Effect.fromFuture(() -> CompletableFuture.completedFuture(calls.incrementAndGet()));
        assertEquals(0, calls.get());
        assertEquals(1, effect.await(WAIT));
        assertEquals(2, effect.await(WAIT));
    }

    @Test
    void failedFuturesAreFailures() {
        final var exit = Effect.fromFuture(() -> CompletableFuture.supplyAsync(() -> {
            throw new IllegalStateException("remote");
        })).exit().await(WAIT);
        final var cause = causeOf(exit);
        assertEquals(Cause.Kind.FAILURE, cause.kind());
        assertInstanceOf(IllegalStateException.class, cause.error());
    }

    @Test
    void cancelledFuturesAreInterruptions() {
        final var future = new CompletableFuture<Integer>();
        future.cancel(false);
        final var handle = Effect.fromFuture(() -> future).runAsync();
        assertEquals(Cause.Kind.INTERRUPTION, causeOf(awaitExit(handle)).kind());
    }

    @Test
    void toFutureCompletes() throws Exception {
        assertEquals(3, Effect.async(() -> 3).toFuture().get(5, TimeUnit.SECONDS));
        final var error = new IOException("disk");
        final var thrown = assertThrows(CompletionException.class, () -> Effect.fail(error).toFuture().join());
        assertEquals(error, thrown.getCause());
    }

    @Test
    void cancellingTheFutureInterruptsTheEffect() {
        final var source = new CompletableFuture<Integer>();
        final var after = new AtomicBoolean();
        final var future = Effect.fromFuture(() -> source).map(value -> {
            after.set(true);
            return value;
        }).toFuture();
        future.cancel(false);
        source.complete(1);
        sleep(50);
        assertFalse(after.get());
        assertEquals(0, runtime.running());
        assertThrows(CancellationException.class, future::join);
    }

    @Test
    void handleToFutureAndJoin() {
        final var handle = Effect.async(() -> 4).runAsync();
        assertEquals(4, handle.toFuture().join());
        assertEquals(5, handle.join().map(value -> value + 1).await(WAIT));
    }
}
