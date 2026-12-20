package net.thenextlvl.effect;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

class EnsuringTest extends EffectTestBase {
    @Test
    void runsAfterSuccess() {
        final var calls = new AtomicInteger();
        assertEquals(1, Effect.succeed(1).ensuring(calls::incrementAndGet).await(WAIT));
        assertEquals(1, calls.get());
    }

    @Test
    void runsAfterFailure() {
        final var calls = new AtomicInteger();
        final var exit = Effect.fail(new IOException()).ensuring(calls::incrementAndGet).exit().await(WAIT);
        assertEquals(Cause.Kind.FAILURE, causeOf(exit).kind());
        assertEquals(1, calls.get());
    }

    @Test
    void runsAfterInterruptionInItsOwnContext() {
        final var threads = new CopyOnWriteArrayList<String>();
        final var handle = Effect.sync(() -> 1)
                .flatMap(value -> Effect.fromFuture(CompletableFuture<Integer>::new))
                .ensuring(Effect.sync(() -> threads.add(thread())))
                .runAsync();
        sleep(50);
        handle.cancel();
        assertEquals(Cause.Kind.INTERRUPTION, causeOf(awaitExit(handle)).kind());
        assertEquals(List.of("fake-sync"), threads);
    }

    @Test
    void finalizerFailureFailsASuccess() {
        final var exit = Effect.succeed(1).ensuring(() -> {
            throw new IOException("cleanup");
        }).exit().await(WAIT);
        assertInstanceOf(IOException.class, causeOf(exit).error());
    }

    @Test
    void finalizerFailureIsSuppressedIntoTheOriginal() {
        final var original = new IOException("original");
        final var exit = Effect.fail(original).ensuring(() -> {
            throw new IllegalStateException("cleanup");
        }).exit().await(WAIT);
        assertSame(original, causeOf(exit).error());
        assertInstanceOf(IllegalStateException.class, original.getSuppressed()[0]);
    }

    @Test
    void nestedFinalizersRunInnerFirst() {
        final var order = new CopyOnWriteArrayList<String>();
        Effect.succeed(1).ensuring(() -> order.add("inner")).ensuring(() -> order.add("outer")).await(WAIT);
        assertEquals(List.of("inner", "outer"), order);
    }
}
