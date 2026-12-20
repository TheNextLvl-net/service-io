package net.thenextlvl.effect;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

abstract class EffectTestBase {
    static final Duration WAIT = Duration.ofSeconds(5);

    final List<Cause> reports = new CopyOnWriteArrayList<>();
    ExecutorService syncExecutor;
    ExecutorService asyncExecutor;
    Context sync;
    Context async;
    EffectRuntime runtime;

    @BeforeEach
    void installRuntime() {
        syncExecutor = Executors.newSingleThreadExecutor(runnable -> new Thread(runnable, "fake-sync"));
        final var counter = new AtomicInteger();
        asyncExecutor = Executors.newFixedThreadPool(4, runnable -> new Thread(runnable, "fake-async-" + counter.incrementAndGet()));
        sync = Context.of("sync", syncExecutor, () -> thread().equals("fake-sync"));
        async = Context.of("async", asyncExecutor, () -> thread().startsWith("fake-async-"));
        runtime = EffectRuntime.builder().sync(sync).async(async).reporter(reports::add).build().install();
    }

    @AfterEach
    void closeRuntime() throws InterruptedException {
        runtime.close();
        syncExecutor.shutdownNow();
        asyncExecutor.shutdownNow();
        syncExecutor.awaitTermination(5, TimeUnit.SECONDS);
        asyncExecutor.awaitTermination(5, TimeUnit.SECONDS);
    }

    static String thread() {
        return Thread.currentThread().getName();
    }

    static Context singleThread(final String name) {
        final var executor = Executors.newSingleThreadExecutor(runnable -> {
            final var thread = new Thread(runnable, name);
            thread.setDaemon(true);
            return thread;
        });
        return Context.of(name, executor, () -> thread().equals(name));
    }

    static Cause causeOf(final Exit<?> exit) {
        if (exit instanceof Exit.Failure<?>(final var cause)) return cause;
        throw new AssertionError("Expected a failure but got " + exit);
    }

    static <T> Exit<T> awaitExit(final Handle<T> handle) {
        final var exit = new CompletableFuture<Exit<T>>();
        handle.onExit(exit::complete);
        try {
            return exit.get(5, TimeUnit.SECONDS);
        } catch (final Exception e) {
            throw new AssertionError("The handle did not complete", e);
        }
    }

    static void sleep(final long millis) {
        try {
            Thread.sleep(millis);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
