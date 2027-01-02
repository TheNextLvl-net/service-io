package net.thenextlvl.service.plugin.wrapper;

import dev.nonswag.effect.Context;
import dev.nonswag.effect.Effect;
import dev.nonswag.effect.EffectRuntime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlockingTest {
    private final List<Entry> logged = new CopyOnWriteArrayList<>();
    private ExecutorService syncExecutor;
    private ExecutorService asyncExecutor;
    private Context sync;
    private EffectRuntime runtime;

    @BeforeEach
    void installRuntime() {
        syncExecutor = Executors.newSingleThreadExecutor(runnable -> new Thread(runnable, "fake-sync"));
        asyncExecutor = Executors.newFixedThreadPool(2, runnable -> new Thread(runnable, "fake-async"));
        sync = Context.of("sync", syncExecutor, () -> Thread.currentThread().getName().equals("fake-sync"));
        final var async = Context.of(
                "async", asyncExecutor, () -> Thread.currentThread().getName().equals("fake-async")
        );
        runtime = EffectRuntime.builder().sync(sync).async(async).reporter(cause -> {
        }).build().install();
    }

    @AfterEach
    void closeRuntime() throws InterruptedException {
        runtime.close();
        syncExecutor.shutdownNow();
        asyncExecutor.shutdownNow();
        syncExecutor.awaitTermination(5, TimeUnit.SECONDS);
        asyncExecutor.awaitTermination(5, TimeUnit.SECONDS);
    }

    private <T> T await(final Effect<T> effect, final T fallback, final Duration timeout) {
        return Blocking.await(
                effect, fallback, "Test Economy", timeout, (message, error) -> logged.add(new Entry(message, error))
        );
    }

    @Test
    void returnsTheValueWithoutLogging() {
        assertEquals("value", await(Effect.async(() -> "value"), "fallback", Blocking.TIMEOUT));
        assertTrue(logged.isEmpty());
    }

    @Test
    void logsFailuresWithTheServiceAndReturnsTheFallback() {
        final var problem = new IOException("database down");
        assertEquals("fallback", await(Effect.fail(problem), "fallback", Blocking.TIMEOUT));
        assertEquals(1, logged.size());
        assertTrue(logged.getFirst().message().startsWith("Test Economy failed to answer a Vault request"));
        assertEquals(problem, logged.getFirst().error());
    }

    @Test
    void logsDefectsWithTheServiceAndReturnsTheFallback() {
        final var problem = new IllegalStateException("bug");
        assertEquals("fallback", await(Effect.async(() -> {
            throw problem;
        }), "fallback", Blocking.TIMEOUT));
        assertEquals(1, logged.size());
        assertTrue(logged.getFirst().message().startsWith("Test Economy failed to answer a Vault request"));
        assertEquals(problem, logged.getFirst().error());
    }

    @Test
    void logsTimeoutsWithTheServiceAndReturnsTheFallback() {
        final var started = System.nanoTime();
        assertEquals("fallback",
                await(Effect.sleep(Duration.ofSeconds(10)).map(ignored -> "late"), "fallback", Duration.ofMillis(100)));
        assertTrue(System.nanoTime() - started < TimeUnit.SECONDS.toNanos(5));
        assertEquals(1, logged.size());
        assertTrue(logged.getFirst().message().startsWith("Timed out after"));
        assertTrue(logged.getFirst().message().contains("Test Economy"));
    }

    @Test
    void logsInterruptionsAndRestoresTheInterruptFlag() {
        Thread.currentThread().interrupt();
        try {
            assertEquals("fallback",
                    await(Effect.sleep(Duration.ofSeconds(10)).map(ignored -> "late"), "fallback", Blocking.TIMEOUT));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
        assertEquals(1, logged.size());
        assertTrue(logged.getFirst().message().startsWith("Interrupted while waiting for Test Economy"));
    }

    @Test
    void awaitingOnTheServerThreadRunsServerThreadStepsInsteadOfDeadlocking() throws Exception {
        final var effect = Effect.async(() -> 20).thenSync(value -> value + 22);
        final var result = CompletableFuture.supplyAsync(() -> await(effect, -1, Blocking.TIMEOUT), syncExecutor)
                .get(10, TimeUnit.SECONDS);
        assertEquals(42, result);
        assertTrue(logged.isEmpty());
    }

    @Test
    void runsTheEffectAgainOnEveryCall() {
        final var runs = new AtomicInteger();
        final var effect = Effect.of(runs::incrementAndGet);
        await(effect, -1, Blocking.TIMEOUT);
        await(effect, -1, Blocking.TIMEOUT);
        assertEquals(2, runs.get());
        assertInstanceOf(Integer.class, await(effect, -1, Blocking.TIMEOUT));
    }

    private record Entry(String message, Throwable error) {
    }
}
