package net.thenextlvl.effect;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StackSafetyTest extends EffectTestBase {
    private static final int STEPS = 100_000;

    @Test
    void longFlatMapChain() {
        Effect<Integer> effect = Effect.succeed(0);
        for (var i = 0; i < STEPS; i++) effect = effect.flatMap(value -> Effect.succeed(value + 1));
        assertEquals(STEPS, effect.await(WAIT));
    }

    @Test
    void longMapChain() {
        Effect<Integer> effect = Effect.of(() -> 0);
        for (var i = 0; i < STEPS; i++) effect = effect.map(value -> value + 1);
        assertEquals(STEPS, effect.await(WAIT));
    }

    @Test
    void deepRecursion() {
        assertEquals(STEPS, count(0).await(WAIT));
    }

    private Effect<Integer> count(final int value) {
        return value == STEPS ? Effect.succeed(value) : Effect.succeed(value + 1).flatMap(this::count);
    }

    @Test
    void failureThroughALongChain() {
        Effect<Integer> effect = Effect.fail(new IOException());
        for (var i = 0; i < STEPS; i++) effect = effect.map(value -> value + 1);
        assertEquals(-1, effect.recover(e -> -1).await(WAIT));
    }

    @Test
    void longChainOfCompletedFutures() {
        Effect<Integer> effect = Effect.succeed(0);
        for (var i = 0; i < STEPS; i++) {
            effect = effect.flatMap(value -> Effect.fromFuture(() -> CompletableFuture.completedFuture(value + 1)));
        }
        assertEquals(STEPS, effect.await(WAIT));
    }

    @Test
    void longChainThroughAnInlineContext() {
        final Context inline = Context.of("inline", Runnable::run);
        Effect<Integer> effect = Effect.succeed(0);
        for (var i = 0; i < STEPS; i++) effect = effect.thenOn(inline, value -> value + 1);
        assertEquals(STEPS, effect.await(WAIT));
    }

    @Test
    void manyHops() {
        Effect<Integer> effect = Effect.succeed(0);
        for (var i = 0; i < 2_000; i++) {
            effect = i % 2 == 0 ? effect.thenSync(value -> value + 1) : effect.thenAsync(value -> value + 1);
        }
        assertEquals(2_000, effect.await(WAIT));
    }
}
