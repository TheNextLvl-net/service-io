package net.thenextlvl.effect;

import org.jetbrains.annotations.Contract;

import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Where the steps of an effect run: the server thread, a region, an entity's scheduler, an async worker pool, and so on.
 * <p>
 * When an effect switches to a context it is already in, it continues without a hop.
 */
public interface Context {
    /**
     * Returns a name for messages and debugging, such as {@code "sync"}.
     *
     * @return the name
     */
    @Contract(pure = true)
    String name();

    /**
     * Returns whether the calling thread is currently running in this context.
     *
     * @return {@code true} if a task for this context could run on the calling thread right now
     */
    boolean isCurrent();

    /**
     * Schedules a task in this context. An implementation must eventually call exactly one of
     * {@code task.run()} or {@code rejected.accept(reason)}, once, and never both; for example an entity scheduler
     * rejects the task when the entity is removed.
     *
     * @param task     the task to run in this context
     * @param rejected called instead of the task when it cannot run
     */
    void dispatch(Runnable task, Consumer<? super Throwable> rejected);

    /**
     * Creates a context backed by an executor. {@link #isCurrent()} is true inside the tasks this context runs.
     *
     * @param name     the name of the context
     * @param executor the executor running its tasks
     * @return a new context
     */
    @Contract(value = "_, _ -> new", pure = true)
    static Context of(final String name, final Executor executor) {
        return new ExecutorContext(name, executor, null);
    }

    /**
     * Creates a context backed by an executor, with its own check for whether a thread is in it, such as
     * {@code Bukkit::isPrimaryThread}.
     *
     * @param name      the name of the context
     * @param executor  the executor running its tasks
     * @param isCurrent whether the calling thread is in the context
     * @return a new context
     */
    @Contract(value = "_, _, _ -> new", pure = true)
    static Context of(final String name, final Executor executor, final BooleanSupplier isCurrent) {
        return new ExecutorContext(name, executor, Objects.requireNonNull(isCurrent, "isCurrent"));
    }
}
