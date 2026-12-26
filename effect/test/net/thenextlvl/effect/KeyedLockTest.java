package net.thenextlvl.effect;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeyedLockTest extends EffectTestBase {
    private final KeyedLock<String> locks = new KeyedLock<>();

    @Test
    void losesNoUpdateAcrossSteps() {
        final var value = new AtomicInteger();
        final var effects = new ArrayList<Effect<Integer>>();
        for (var i = 0; i < 500; i++)
            effects.add(locks.run("a", Effect.async(value::get)
                    .flatMap(before -> Effect.sync(() -> before))
                    .thenAsync(before -> {
                        value.set(before + 1);
                        return before;
                    })));
        final var results = Effect.all(effects).await(Duration.ofSeconds(20));
        assertEquals(500, value.get());
        assertEquals(500, results.stream().distinct().count());
    }

    @Test
    void runsInTheOrderOfArrival() {
        final var gate = new CompletableFuture<String>();
        final var order = new ArrayList<Integer>();
        final var first = locks.run("a", Effect.fromFuture(() -> gate)).runAsync();
        final var handles = new ArrayList<Handle<?>>();
        for (var i = 0; i < 5; i++) {
            final var index = i;
            handles.add(locks.run("a", Effect.run(() -> order.add(index))).runAsync());
        }
        gate.complete("go");
        awaitExit(first);
        handles.forEach(EffectTestBase::awaitExit);
        assertEquals(List.of(0, 1, 2, 3, 4), order);
    }

    @Test
    void differentKeysDoNotWait() {
        final var blocked = locks.run("a", Effect.fromFuture(CompletableFuture::new)).runAsync();
        assertEquals("b", locks.run("b", Effect.succeed("b")).await(WAIT));
        blocked.cancel();
    }

    @Test
    void releasesAfterFailure() {
        assertFalse(locks.run("a", Effect.fail(new IllegalStateException("broken"))).exit().await(WAIT).isSuccess());
        assertEquals(1, locks.run("a", Effect.succeed(1)).await(WAIT));
    }

    @Test
    void anInterruptedWaiterLeavesTheQueue() {
        final var gate = new CompletableFuture<String>();
        final var ran = new AtomicBoolean();
        final var holder = locks.run("a", Effect.fromFuture(() -> gate)).runAsync();
        final var waiting = locks.run("a", Effect.run(() -> ran.set(true))).runAsync();
        final var last = locks.run("a", Effect.succeed("last")).runAsync();
        waiting.cancel();
        assertEquals(Cause.Kind.INTERRUPTION, causeOf(awaitExit(waiting)).kind());
        gate.complete("go");
        awaitExit(holder);
        assertEquals("last", awaitExit(last).getOrThrow());
        assertFalse(ran.get());
    }

    @Test
    void interruptingTheHolderLetsTheNextOneIn() {
        final var holder = locks.run("a", Effect.fromFuture(CompletableFuture::new)).runAsync();
        final var next = locks.run("a", Effect.succeed("next")).runAsync();
        holder.cancel();
        assertEquals("next", awaitExit(next).getOrThrow());
    }

    @Test
    void interruptionsNeverLeakTheLock() {
        for (var i = 0; i < 300; i++) {
            final var first = locks.run("a", Effect.async(() -> 1)).runAsync();
            final var second = locks.run("a", Effect.async(() -> 2)).runAsync();
            first.cancel();
            if (i % 2 == 0) second.cancel();
            assertEquals(3, locks.run("a", Effect.async(() -> 3)).await(WAIT));
        }
    }

    @Test
    void theAwaitingSyncThreadContinuesOnItself() throws InterruptedException {
        final var gate = new CompletableFuture<String>();
        final var holder = locks.run("a", Effect.fromFuture(() -> gate)).runAsync();
        final var result = new CompletableFuture<String>();
        final var started = new CountDownLatch(1);
        syncExecutor.execute(() -> {
            started.countDown();
            result.complete(locks.run("a", Effect.of(EffectTestBase::thread)).await(WAIT));
        });
        assertTrue(started.await(5, TimeUnit.SECONDS));
        sleep(50);
        gate.complete("go");
        awaitExit(holder);
        assertEquals("fake-sync", result.orTimeout(5, TimeUnit.SECONDS).join());
    }
}
