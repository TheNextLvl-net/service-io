package net.thenextlvl.effect;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConcurrencyTest extends EffectTestBase {
    @Test
    void racingCompletionAndCancellationCompleteOnce() {
        final var completions = new AtomicInteger();
        final var handles = new ArrayList<Handle<Integer>>();
        for (var i = 0; i < 2_000; i++) {
            final var future = new CompletableFuture<Integer>();
            final var handle = Effect.fromFuture(() -> future).thenAsync(value -> value).runAsync();
            handle.onExit(exit -> completions.incrementAndGet());
            handles.add(handle);
            asyncExecutor.execute(() -> future.complete(1));
            asyncExecutor.execute(handle::cancel);
        }
        for (final var handle : handles) awaitExit(handle);
        sleep(50);
        assertEquals(handles.size(), completions.get());
        assertEquals(0, runtime.running());
    }

    @Test
    void racingTimeoutsCompleteOnce() {
        final var completions = new AtomicInteger();
        final var handles = new ArrayList<Handle<Integer>>();
        for (var i = 0; i < 500; i++) {
            final var future = new CompletableFuture<Integer>();
            final var handle = Effect.fromFuture(() -> future).timeout(Duration.ofMillis(1)).runAsync();
            handle.onExit(exit -> completions.incrementAndGet());
            handles.add(handle);
            asyncExecutor.execute(() -> future.complete(1));
        }
        for (final var handle : handles) awaitExit(handle);
        sleep(50);
        assertEquals(handles.size(), completions.get());
    }

    @Test
    void manyParallelEffects() {
        final var effects = new ArrayList<Effect<Integer>>();
        for (var i = 0; i < 1_000; i++) {
            final var value = i;
            effects.add(Effect.async(() -> value).thenSync(v -> v).delay(Duration.ofMillis(value % 5)));
        }
        final var values = Effect.all(effects).await(Duration.ofSeconds(20));
        for (var i = 0; i < values.size(); i++) assertEquals(i, values.get(i));
        assertTrue(reports.isEmpty());
    }
}
