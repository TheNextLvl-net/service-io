package net.thenextlvl.effect;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContextTest extends EffectTestBase {
    @Test
    void stepsRunInTheirContexts() {
        final var threads = new CopyOnWriteArrayList<String>();
        final var region = singleThread("fake-region");
        Effect.async(() -> threads.add(thread()))
                .thenSync(ignored -> threads.add(thread()))
                .map(ignored -> threads.add(thread()))
                .thenOn(region, ignored -> threads.add(thread()))
                .thenAsync(ignored -> threads.add(thread()))
                .await(WAIT);
        assertTrue(threads.getFirst().startsWith("fake-async-"), threads.toString());
        assertEquals("fake-sync", threads.get(1));
        assertEquals("fake-sync", threads.get(2));
        assertEquals("fake-region", threads.get(3));
        assertTrue(threads.get(4).startsWith("fake-async-"), threads.toString());
    }

    @Test
    void hopContinuesInTheTargetContextWhenItArrivesWhileRegistering() {
        final var executor = Executors.newSingleThreadExecutor(runnable -> new Thread(runnable, "eager"));
        final var eager = new Context() {
            @Override
            public String name() {
                return "eager";
            }

            @Override
            public boolean isCurrent() {
                return thread().equals("eager");
            }

            @Override
            public void dispatch(final Runnable task, final Consumer<? super Throwable> rejected) {
                try {
                    executor.submit(task).get(1, TimeUnit.SECONDS);
                } catch (final TimeoutException e) {
                    return;
                } catch (final Exception e) {
                    rejected.accept(e);
                }
            }
        };
        try {
            assertEquals("eager", Effect.of(EffectTestBase::thread).on(eager).runAsync().await(WAIT));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void ofRunsOnTheCallingThread() {
        final var caller = thread();
        assertEquals(caller, Effect.of(EffectTestBase::thread).await(WAIT));
        assertEquals(caller, Effect.of(EffectTestBase::thread).runAsync().await(WAIT));
    }

    @Test
    void onMovesAWholeEffect() {
        final var region = singleThread("fake-region-2");
        final var threads = Effect.of(EffectTestBase::thread)
                .map(first -> List.of(first, thread()))
                .on(region)
                .await(WAIT);
        assertEquals(List.of("fake-region-2", "fake-region-2"), threads);
    }

    @Test
    void noHopWhenAlreadyInContext() {
        final var dispatches = new AtomicInteger();
        final var executor = Executors.newSingleThreadExecutor(runnable -> new Thread(runnable, "counted"));
        final var inner = Context.of("counted", executor, () -> thread().equals("counted"));
        final var counted = new Context() {
            @Override
            public String name() {
                return "counted";
            }

            @Override
            public boolean isCurrent() {
                return inner.isCurrent();
            }

            @Override
            public void dispatch(final Runnable task, final Consumer<? super Throwable> rejected) {
                dispatches.incrementAndGet();
                inner.dispatch(task, rejected);
            }
        };
        final var result = Effect.on(counted, EffectTestBase::thread)
                .thenOn(counted, name -> name + thread())
                .flatMap(name -> Effect.on(counted, () -> name + thread()))
                .await(WAIT);
        assertEquals("countedcountedcounted", result);
        assertEquals(1, dispatches.get());
        executor.shutdownNow();
    }

    @Test
    void waitingReturnsToTheSameContext() {
        final var threads = Effect.sync(EffectTestBase::thread)
                .flatMap(first -> Effect.sleep(Duration.ofMillis(20)).map(ignored -> List.of(first, thread())))
                .flatMap(names -> Effect.fromFuture(() -> CompletableFuture.supplyAsync(() -> 1))
                        .map(ignored -> List.of(names.getFirst(), names.get(1), thread())))
                .await(WAIT);
        assertEquals(List.of("fake-sync", "fake-sync", "fake-sync"), threads);
    }

    @Test
    void waitingReturnsToAContextTheCallerWasAlreadyIn() throws Exception {
        final var executor = Executors.newSingleThreadExecutor(runnable -> new Thread(runnable, "owner"));
        final var owner = Context.of("owner", executor, () -> thread().equals("owner"));
        try {
            assertEquals("owner", executor.submit(() -> Effect.on(owner, EffectTestBase::thread)
                    .flatMap(ignored -> Effect.sleep(Duration.ofMillis(10)).map(done -> thread()))
                    .await(WAIT)).get(10, TimeUnit.SECONDS));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void sleepWithoutContextContinuesOnAsync() {
        final var name = Effect.sleep(Duration.ofMillis(10)).map(ignored -> thread()).await(WAIT);
        assertTrue(name.startsWith("fake-async-"), name);
    }

    @Test
    void rejectedDispatchIsAFailure() {
        final var closed = Executors.newSingleThreadExecutor();
        closed.shutdown();
        final var context = Context.of("closed", closed);
        final var exit = Effect.on(context, () -> 1).exit().await(WAIT);
        final var cause = causeOf(exit);
        assertEquals(Cause.Kind.FAILURE, cause.kind());
        assertInstanceOf(RejectedExecutionException.class, cause.error());
    }

    @Test
    void defaultRuntimeHasNoSyncContext() {
        runtime.close();
        assertTrue(EffectRuntime.current() != runtime);
        final var exit = Effect.sync(() -> 1).exit().await(WAIT);
        assertEquals(Cause.Kind.FAILURE, causeOf(exit).kind());
        assertTrue(Effect.async(EffectTestBase::thread).await(WAIT).startsWith("effect-async-"));
    }

    @Test
    void onlyOneRuntimeCanBeInstalled() {
        final var other = EffectRuntime.builder().build();
        assertThrows(IllegalStateException.class, other::install);
        runtime.close();
        other.install();
        assertEquals(other, EffectRuntime.current());
        other.close();
    }
}
