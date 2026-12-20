package net.thenextlvl.effect;

import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * A context backed by an {@link Executor}.
 */
final class ExecutorContext implements Context {
    private static final ThreadLocal<ExecutorContext> CURRENT = new ThreadLocal<>();

    private final String name;
    private final Executor executor;
    private final BooleanSupplier isCurrent;

    ExecutorContext(final String name, final Executor executor, @Nullable final BooleanSupplier isCurrent) {
        this.name = Objects.requireNonNull(name, "name");
        this.executor = Objects.requireNonNull(executor, "executor");
        this.isCurrent = isCurrent != null ? isCurrent : () -> CURRENT.get() == this;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public boolean isCurrent() {
        return isCurrent.getAsBoolean();
    }

    @Override
    public void dispatch(final Runnable task, final Consumer<? super Throwable> rejected) {
        try {
            executor.execute(() -> {
                final var previous = CURRENT.get();
                CURRENT.set(this);
                try {
                    task.run();
                } finally {
                    if (previous == null) CURRENT.remove();
                    else CURRENT.set(previous);
                }
            });
        } catch (final RuntimeException e) {
            rejected.accept(e);
        }
    }

    @Override
    public String toString() {
        return "Context[" + name + "]";
    }
}
