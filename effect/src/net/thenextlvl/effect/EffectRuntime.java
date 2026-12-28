package net.thenextlvl.effect;

import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * What effects run with: the contexts behind {@link Effect#sync} and {@link Effect#async}, and the {@link Reporter}
 * for failures nobody observed.
 * <p>
 * One runtime can be installed at a time; {@link #current()} is the installed one, or a default runtime whose
 * async context uses virtual threads and that has no sync context. An effect uses the runtime that is current when it
 * is run, for its whole run. {@link #close() Closing} a runtime interrupts every effect still running on it.
 */
public final class EffectRuntime implements AutoCloseable {
    private static final Duration CLOSE_TIMEOUT = Duration.ofSeconds(5);
    private static final Context ASYNC = Context.of("async",
            Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("effect-async-", 0).factory()));
    private static final EffectRuntime DEFAULT = builder().build();
    private static final AtomicReference<@Nullable EffectRuntime> INSTALLED = new AtomicReference<>();

    private final Context sync;
    private final Context async;
    private final Reporter reporter;
    private final Set<Fiber<?>> fibers = ConcurrentHashMap.newKeySet();
    private volatile boolean closed;

    private EffectRuntime(final Builder builder) {
        this.sync = builder.sync;
        this.async = builder.async;
        this.reporter = builder.reporter;
    }

    /**
     * Starts building a runtime.
     *
     * @return a new builder
     */
    @Contract(value = "-> new", pure = true)
    public static Builder builder() {
        return new Builder();
    }

    /**
     * Returns the installed runtime, or the default runtime if none is installed.
     *
     * @return the current runtime
     */
    @Contract(pure = true)
    public static EffectRuntime current() {
        final var installed = INSTALLED.get();
        return installed != null ? installed : DEFAULT;
    }

    /**
     * Makes this runtime the {@link #current()} one until it is closed.
     *
     * @return this runtime
     * @throws IllegalStateException if another runtime is installed or this one is closed
     */
    @Contract("-> this")
    public EffectRuntime install() {
        if (closed) throw new IllegalStateException("The effect runtime is closed");
        if (!INSTALLED.compareAndSet(null, this) && INSTALLED.get() != this) {
            throw new IllegalStateException("Another effect runtime is installed");
        }
        return this;
    }

    /**
     * Uninstalls this runtime if it is installed and interrupts every effect still running on it. Effects that
     * resume afterwards fail with an interruption instead of running further steps; failures nobody observes are
     * reported. Closing twice does nothing.
     * <p>
     * Waits up to five seconds for {@link Effect#uninterruptible() uninterruptible} effects, and runs their steps for
     * the context of the calling thread in the meantime.
     */
    @Override
    public void close() {
        if (closed) return;
        closed = true;
        INSTALLED.compareAndSet(this, null);
        for (final var fiber : fibers) if (!fiber.isShielded()) fiber.interrupt("The effect runtime is closed");
        final var deadline = System.nanoTime() + CLOSE_TIMEOUT.toNanos();
        try {
            for (final var fiber : fibers) if (fiber.isProtected() && !fiber.isShielded()) finish(fiber, deadline);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void finish(final Fiber<?> fiber, final long deadline) throws InterruptedException {
        final var awaiter = new Awaiter();
        fiber.attach(awaiter);
        fiber.onDone(awaiter::wake);
        try {
            awaiter.await(fiber, deadline);
        } finally {
            fiber.detach(awaiter);
        }
    }

    /**
     * Runs async steps of protected fibers after the runtime was closed, when the async context may reject them.
     */
    static void dispatchAfterClose(final Runnable task, final Consumer<? super Throwable> rejected) {
        ASYNC.dispatch(task, rejected);
    }

    /**
     * Returns whether this runtime is closed.
     *
     * @return {@code true} after {@link #close()}
     */
    @Contract(pure = true)
    public boolean isClosed() {
        return closed;
    }

    /**
     * Returns the context of {@link Effect#sync}: the server thread, or the global region on Folia.
     *
     * @return the sync context
     */
    @Contract(pure = true)
    public Context sync() {
        return sync;
    }

    /**
     * Returns the context of {@link Effect#async}: a pool of worker threads.
     *
     * @return the async context
     */
    @Contract(pure = true)
    public Context async() {
        return async;
    }

    /**
     * Returns the reporter of failures nobody observed.
     *
     * @return the reporter
     */
    @Contract(pure = true)
    public Reporter reporter() {
        return reporter;
    }

    /**
     * Returns how many effects are running on this runtime. An {@link Effect#await(java.time.Duration) awaited} effect
     * counts from the moment it has to wait for something.
     *
     * @return the number of running effects, including the parts {@link Effect#all} runs in parallel
     */
    @Contract(pure = true)
    public int running() {
        return fibers.size();
    }

    @Nullable
    Context contextOfCurrentThread() {
        if (sync.isCurrent()) return sync;
        if (async.isCurrent()) return async;
        return null;
    }

    boolean register(final Fiber<?> fiber) {
        fibers.add(fiber);
        if (!closed || fiber.isShielded()) return true;
        fibers.remove(fiber);
        return false;
    }

    void unregister(final Fiber<?> fiber) {
        fibers.remove(fiber);
    }

    void report(final Cause cause) {
        try {
            reporter.report(cause);
        } catch (final Throwable t) {
            final var logger = System.getLogger("net.thenextlvl.effect");
            logger.log(System.Logger.Level.ERROR, Reporter.describe(cause), cause.error());
            logger.log(System.Logger.Level.ERROR, "The effect reporter failed", t);
        }
    }

    /**
     * Builds an {@link EffectRuntime}.
     */
    public static final class Builder {
        private Context sync = new Unavailable("sync");
        private Context async = ASYNC;
        private Reporter reporter = Reporter.system();

        private Builder() {
        }

        /**
         * Sets the context of {@link Effect#sync}. Without one, sync effects fail.
         *
         * @param sync the sync context
         * @return this builder
         */
        @Contract("_ -> this")
        public Builder sync(final Context sync) {
            this.sync = Objects.requireNonNull(sync, "sync");
            return this;
        }

        /**
         * Sets the context of {@link Effect#async}. Defaults to virtual threads.
         *
         * @param async the async context
         * @return this builder
         */
        @Contract("_ -> this")
        public Builder async(final Context async) {
            this.async = Objects.requireNonNull(async, "async");
            return this;
        }

        /**
         * Sets the reporter of failures nobody observed. Defaults to {@link Reporter#system()}.
         *
         * @param reporter the reporter
         * @return this builder
         */
        @Contract("_ -> this")
        public Builder reporter(final Reporter reporter) {
            this.reporter = Objects.requireNonNull(reporter, "reporter");
            return this;
        }

        /**
         * Builds the runtime. It is not installed yet.
         *
         * @return a new runtime
         */
        @Contract(value = "-> new", pure = true)
        public EffectRuntime build() {
            return new EffectRuntime(this);
        }
    }

    /**
     * A context the runtime does not have, which rejects everything.
     */
    private record Unavailable(String name) implements Context {
        @Override
        public boolean isCurrent() {
            return false;
        }

        @Override
        public void dispatch(final Runnable task, final Consumer<? super Throwable> rejected) {
            rejected.accept(new RejectedExecutionException("No effect runtime with a " + name + " context is installed"));
        }
    }
}
