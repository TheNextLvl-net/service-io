package net.thenextlvl.effect;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CallbackTest extends EffectTestBase {
    @Test
    void registersOnlyWhenRunAndAgainOnEveryRun() {
        final var registrations = new AtomicInteger();
        final var effect = Effect.<Integer>callback(resume -> {
            resume.accept(Exit.success(registrations.incrementAndGet()));
            return null;
        });
        assertEquals(0, registrations.get());
        assertEquals(1, effect.await(WAIT));
        assertEquals(2, effect.await(WAIT));
    }

    @Test
    void producesAValueDeliveredFromAnotherThread() {
        final var effect = Effect.<String>callback(resume -> {
            new Thread(() -> resume.accept(Exit.success("done")), "foreign").start();
            return null;
        });
        assertEquals("done", effect.await(WAIT));
    }

    @Test
    void continuesInItsContextAfterAForeignCallback() {
        final var thread = Effect.sync(() -> null)
                .andThen(Effect.<String>callback(resume -> {
                    new Thread(() -> resume.accept(Exit.success("value")), "foreign").start();
                    return null;
                }))
                .map(ignored -> thread())
                .await(WAIT);
        assertEquals("fake-sync", thread);
    }

    @Test
    void failsWithTheDeliveredCause() {
        final var error = new IOException("broken");
        final var exit = Effect.<Integer>callback(resume -> {
            resume.accept(Exit.failure(Cause.failure(error)));
            return null;
        }).exit().await(WAIT);
        assertSame(error, causeOf(exit).error());
        assertEquals(Cause.Kind.FAILURE, causeOf(exit).kind());
    }

    @Test
    void classifiesExceptionsThrownWhileRegistering() {
        final var checked = Effect.<Integer>callback(resume -> {
            throw new IOException("could not start");
        }).exit().await(WAIT);
        assertEquals(Cause.Kind.FAILURE, causeOf(checked).kind());
        final var unchecked = Effect.<Integer>callback(resume -> {
            throw new IllegalStateException("bug");
        }).exit().await(WAIT);
        assertEquals(Cause.Kind.DEFECT, causeOf(unchecked).kind());
    }

    @Test
    void ignoresEveryOutcomeAfterTheFirst() {
        final var effect = Effect.<Integer>callback(resume -> {
            resume.accept(Exit.success(1));
            resume.accept(Exit.success(2));
            resume.accept(Exit.failure(Cause.failure(new IOException())));
            return null;
        });
        assertEquals(1, effect.await(WAIT));
    }

    @Test
    void runsTheCancelActionWhenInterruptedWhileWaiting() throws InterruptedException {
        final var cancelled = new CountDownLatch(1);
        final var resumer = new AtomicReference<Consumer<Exit<Integer>>>();
        final var exit = Effect.<Integer>callback(resume -> {
            resumer.set(resume);
            return cancelled::countDown;
        }).timeout(Duration.ofMillis(50)).exit().await(WAIT);
        assertEquals(Cause.Kind.TIMEOUT, causeOf(exit).kind());
        assertTrue(cancelled.await(5, TimeUnit.SECONDS));
        resumer.get().accept(Exit.success(1));
        assertTrue(reports.isEmpty());
    }

    @Test
    void doesNotRunTheCancelActionAfterTheOutcomeArrived() {
        final var cancelled = new AtomicInteger();
        final var handle = Effect.<Integer>callback(resume -> {
            resume.accept(Exit.success(1));
            return cancelled::incrementAndGet;
        }).runAsync();
        assertEquals(1, handle.await(WAIT));
        handle.cancel();
        assertEquals(0, cancelled.get());
    }

    @Test
    void reportsAFailingCancelAction() {
        final var handle = Effect.<Integer>callback(resume -> () -> {
            throw new IOException("cannot cancel");
        }).runAsync();
        handle.cancel();
        final var exit = awaitExit(handle);
        assertEquals(Cause.Kind.INTERRUPTION, causeOf(exit).kind());
        assertFalse(reports.isEmpty());
    }

    @Test
    void anInterruptionCannotBeRecovered() {
        final var exit = Effect.<Integer>callback(resume -> {
            resume.accept(Exit.failure(Cause.interruption("gone")));
            return null;
        }).recover(error -> 0).exit().runAsync();
        assertTrue(causeOf(awaitExit(exit)).error() instanceof CancellationException);
    }
}
