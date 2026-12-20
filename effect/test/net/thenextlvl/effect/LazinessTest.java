package net.thenextlvl.effect;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class LazinessTest extends EffectTestBase {
    @Test
    void buildingRunsNothing() {
        final var calls = new AtomicInteger();
        final var effect = Effect.of(calls::incrementAndGet)
                .map(value -> calls.incrementAndGet())
                .thenSync(value -> calls.incrementAndGet())
                .thenAsync(value -> calls.incrementAndGet())
                .timeout(WAIT)
                .retry(3)
                .ensuring(calls::incrementAndGet);
        sleep(50);
        assertEquals(0, calls.get());
        assertEquals(4, effect.await(WAIT));
        assertEquals(5, calls.get());
    }

    @Test
    void everyRunRunsEverythingAgain() {
        final var calls = new AtomicInteger();
        final var effect = Effect.async(calls::incrementAndGet).map(value -> value * 10);
        assertEquals(10, effect.await(WAIT));
        assertEquals(20, effect.await(WAIT));
        assertEquals(30, effect.toFuture().join());
        assertEquals(40, effect.runAsync().await(WAIT));
        assertEquals(4, calls.get());
    }

    @Test
    void deferBuildsOnEachRun() {
        final var built = new AtomicInteger();
        final var effect = Effect.defer(() -> Effect.succeed(built.incrementAndGet()));
        assertEquals(0, built.get());
        assertEquals(1, effect.await(WAIT));
        assertEquals(2, effect.await(WAIT));
    }

    @Test
    void actionsProduceNull() {
        final var calls = new AtomicInteger();
        assertNull(Effect.run(calls::incrementAndGet).await(WAIT));
        assertNull(Effect.sync(() -> {
            calls.incrementAndGet();
        }).await(WAIT));
        assertEquals(2, calls.get());
    }
}
