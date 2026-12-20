package net.thenextlvl.effect;

import org.jspecify.annotations.Nullable;

import java.lang.ref.Cleaner;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * The {@link Handle} of a fiber started by {@link Effect#runAsync()}. It is separate from the fiber so that it can
 * become unreachable while the fiber still runs, which is how unobserved failures are noticed.
 */
final class FiberHandle<T extends @Nullable Object> implements Handle<T> {
    private static final Cleaner CLEANER = Cleaner.create();

    private final Fiber<T> fiber;

    FiberHandle(final Fiber<T> fiber) {
        this.fiber = fiber;
        CLEANER.register(this, fiber::abandon);
    }

    @Override
    public boolean isDone() {
        return fiber.exitNow() != null;
    }

    @Override
    public Optional<Exit<T>> poll() {
        final var exit = fiber.exitNow();
        if (exit != null) fiber.markObserved();
        return Optional.ofNullable(exit);
    }

    @Override
    public T await(final Duration timeout) {
        return Effects.await(fiber, new Awaiter(), System.nanoTime() + Timer.saturatedNanos(timeout), timeout, false);
    }

    @Override
    public void cancel() {
        fiber.markObserved();
        fiber.interrupt("Cancelled");
    }

    @Override
    public Handle<T> onExit(final Consumer<? super Exit<T>> callback) {
        fiber.observe(callback);
        return this;
    }

    @Override
    public CompletableFuture<T> toFuture() {
        return Effects.toFuture(fiber);
    }

    @Override
    public Effect<T> join() {
        return Effects.join(fiber);
    }
}
