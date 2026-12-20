package net.thenextlvl.effect;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ErrorHandlingTest extends EffectTestBase {
    @Test
    void checkedExceptionsAreFailures() {
        final var error = new IOException("disk");
        final var cause = causeOf(Effect.of(() -> {
            throw error;
        }).exit().await(WAIT));
        assertEquals(Cause.Kind.FAILURE, cause.kind());
        assertSame(error, cause.error());
    }

    @Test
    void uncheckedExceptionsAreDefects() {
        final var cause = causeOf(Effect.async(() -> {
            throw new IllegalStateException("bug");
        }).exit().await(WAIT));
        assertEquals(Cause.Kind.DEFECT, cause.kind());
        assertInstanceOf(IllegalStateException.class, cause.error());
    }

    @Test
    void failIsAFailure() {
        final var error = new IllegalArgumentException("expected");
        final var cause = causeOf(Effect.fail(error).exit().await(WAIT));
        assertEquals(Cause.Kind.FAILURE, cause.kind());
        assertSame(error, cause.error());
    }

    @Test
    void awaitThrowsEffectExceptionWithTheOriginal() {
        final var error = new IOException("disk");
        final var thrown = assertThrows(EffectException.class, () -> Effect.fail(error).await(WAIT));
        assertSame(error, thrown.getCause());
        assertEquals(Cause.Kind.FAILURE, thrown.reason().kind());
    }

    @Test
    void recoverByType() {
        final Effect<String> failing = Effect.fail(new IOException("disk"));
        assertEquals("io", failing.recover(IOException.class, e -> "io").await(WAIT));
        final var exit = failing.recover(UncheckedIOException.class, e -> "unchecked").exit().await(WAIT);
        assertInstanceOf(IOException.class, causeOf(exit).error());
    }

    @Test
    void recoverAndCatchAllHandleDefects() {
        final Effect<String> defect = Effect.of(() -> {
            throw new IllegalStateException("bug");
        });
        assertEquals("bug", defect.recover(Throwable::getMessage).await(WAIT));
        assertEquals("fallback", defect.catchAll(e -> Effect.sync(() -> "fallback")).await(WAIT));
        assertEquals("other", defect.orElse(Effect.succeed("other")).await(WAIT));
    }

    @Test
    void recoveryIsSkippedOnSuccess() {
        assertEquals("ok", Effect.succeed("ok").recover(e -> "recovered").orElse(Effect.succeed("other")).await(WAIT));
    }

    @Test
    void mapErrorKeepsTheKind() {
        final var cause = causeOf(Effect.of(() -> {
            throw new IllegalStateException("bug");
        }).mapError(e -> new IOException("wrapped", e)).exit().await(WAIT));
        assertEquals(Cause.Kind.DEFECT, cause.kind());
        assertInstanceOf(IOException.class, cause.error());
    }

    @Test
    void tapErrorSeesTheFailureAndKeepsIt() {
        final var seen = new AtomicReference<Throwable>();
        final var error = new IOException("disk");
        final var exit = Effect.fail(error).tapError(seen::set).exit().await(WAIT);
        assertSame(error, seen.get());
        assertSame(error, causeOf(exit).error());
    }

    @Test
    void failuresSkipLaterSteps() {
        final var reached = new AtomicBoolean();
        final var exit = Effect.fail(new IOException()).map(value -> {
            reached.set(true);
            return value;
        }).thenSync(value -> {
            reached.set(true);
            return value;
        }).exit().await(WAIT);
        assertFalse(exit.isSuccess());
        assertFalse(reached.get());
    }

    @Test
    void stepReturningNullIsADefect() {
        final var exit = Effect.succeed(1).<Integer>flatMap(value -> null).exit().await(WAIT);
        assertEquals(Cause.Kind.DEFECT, causeOf(exit).kind());
    }

    @Test
    void timeoutsAreRecoverable() {
        final var value = Effect.fromFuture(CompletableFuture::new)
                .timeout(Duration.ofMillis(20))
                .recover(TimeoutException.class, e -> "late")
                .await(WAIT);
        assertEquals("late", value);
    }

    @Test
    void interruptionsAreNotRecoverable() {
        final var recovered = new AtomicBoolean();
        final var handle = Effect.fromFuture(CompletableFuture::new).recover(e -> {
            recovered.set(true);
            return "recovered";
        }).runAsync();
        handle.cancel();
        final var exit = awaitExit(handle);
        assertEquals(Cause.Kind.INTERRUPTION, causeOf(exit).kind());
        assertInstanceOf(CancellationException.class, causeOf(exit).error());
        assertFalse(recovered.get());
    }

    @Test
    void exitTurnsOutcomesIntoValues() {
        assertEquals(Exit.success(5), Effect.succeed(5).exit().await(WAIT));
        final var error = new IOException();
        assertEquals(Exit.failure(Cause.failure(error)), Effect.fail(error).exit().await(WAIT));
    }

    @Test
    void getOrThrow() {
        assertEquals(1, Exit.success(1).getOrThrow());
        assertThrows(EffectException.class, () -> Exit.failure(Cause.defect(new RuntimeException())).getOrThrow());
    }
}
