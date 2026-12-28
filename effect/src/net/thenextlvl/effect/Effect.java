package net.thenextlvl.effect;

import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * A description of work that produces a value of type {@code T} or fails with a {@link Cause}.
 * <p>
 * An effect is lazy: creating or combining effects runs nothing. Work only happens when the effect is run with
 * {@link #runAsync()}, {@link #fork()}, {@link #await(Duration)} or {@link #toFuture()}, and every run does all of it
 * again. An effect that is created and then dropped therefore never runs, which static analysis reports because all
 * methods that only build effects are marked {@code @Contract(pure = true)}.
 * <p>
 * Each step runs in a {@link Context}: {@link #sync} steps on the server thread, {@link #async} steps on a worker,
 * {@link #on} steps wherever the given context runs them. A step without a context of its own runs where the
 * previous step ended, and an effect that has not chosen a context starts on the thread that runs it.
 *
 * @param <T> the type of the value
 */
public abstract class Effect<T extends @Nullable Object> {
    Effect() {
    }

    /**
     * Creates an effect that produces a value.
     *
     * @param value the value
     * @param <T>   the type of the value
     * @return an effect producing {@code value}
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public static <T extends @Nullable Object> Effect<T> succeed(final T value) {
        return new Op.Succeed<>(value);
    }

    /**
     * Creates an effect that fails with an expected problem ({@link Cause.Kind#FAILURE}).
     *
     * @param error the problem
     * @param <T>   the type of the value
     * @return an effect failing with {@code error}
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public static <T extends @Nullable Object> Effect<T> fail(final Throwable error) {
        return new Op.Fail<>(Cause.failure(Objects.requireNonNull(error, "error")));
    }

    /**
     * Creates an effect that calls a function wherever the effect currently runs, without switching context.
     * A checked exception it throws is a failure, an unchecked one a defect (see {@link Cause#of(Throwable)}).
     *
     * @param callable the function
     * @param <T>      the type of the value
     * @return an effect calling {@code callable}
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public static <T extends @Nullable Object> Effect<T> of(final Callable<? extends T> callable) {
        return new Op.Call<>(callable);
    }

    /**
     * Creates an effect that performs an action wherever the effect currently runs, without switching context.
     *
     * @param action the action
     * @return an effect performing {@code action} and producing {@code null}
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public static Effect<@Nullable Void> run(final Action action) {
        Objects.requireNonNull(action, "action");
        return new Op.Call<>(() -> {
            action.run();
            return null;
        });
    }

    /**
     * Creates an effect that calls a function on the server thread (the global region on Folia).
     *
     * @param callable the function
     * @param <T>      the type of the value
     * @return an effect calling {@code callable} in the sync context
     * @see EffectRuntime#sync()
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public static <T extends @Nullable Object> Effect<T> sync(final Callable<? extends T> callable) {
        return Effect.<T>of(callable).on(Op.Shift.SYNC);
    }

    /**
     * Creates an effect that performs an action on the server thread (the global region on Folia).
     *
     * @param action the action
     * @return an effect performing {@code action} in the sync context
     * @see EffectRuntime#sync()
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public static Effect<@Nullable Void> sync(final Action action) {
        return run(action).on(Op.Shift.SYNC);
    }

    /**
     * Creates an effect that calls a function on an async worker thread.
     *
     * @param callable the function
     * @param <T>      the type of the value
     * @return an effect calling {@code callable} in the async context
     * @see EffectRuntime#async()
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public static <T extends @Nullable Object> Effect<T> async(final Callable<? extends T> callable) {
        return Effect.<T>of(callable).on(Op.Shift.ASYNC);
    }

    /**
     * Creates an effect that performs an action on an async worker thread.
     *
     * @param action the action
     * @return an effect performing {@code action} in the async context
     * @see EffectRuntime#async()
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public static Effect<@Nullable Void> async(final Action action) {
        return run(action).on(Op.Shift.ASYNC);
    }

    /**
     * Creates an effect that calls a function in a context.
     *
     * @param context  where to call it
     * @param callable the function
     * @param <T>      the type of the value
     * @return an effect calling {@code callable} in {@code context}
     */
    @CheckReturnValue
    @Contract(value = "_, _ -> new", pure = true)
    public static <T extends @Nullable Object> Effect<T> on(final Context context, final Callable<? extends T> callable) {
        return Effect.<T>of(callable).on(context);
    }

    /**
     * Creates an effect that performs an action in a context.
     *
     * @param context where to perform it
     * @param action  the action
     * @return an effect performing {@code action} in {@code context}
     */
    @CheckReturnValue
    @Contract(value = "_, _ -> new", pure = true)
    public static Effect<@Nullable Void> on(final Context context, final Action action) {
        return run(action).on(context);
    }

    /**
     * Creates an effect from a future-returning call, for APIs that still use futures. The call is made each time the
     * effect runs; a failed future is a failure and a cancelled one an interruption. Interrupting the effect stops
     * waiting for the future but does not cancel it, since it may be shared.
     *
     * @param future makes the future
     * @param <T>    the type of the value
     * @return an effect waiting for the future
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public static <T extends @Nullable Object> Effect<T> fromFuture(final Supplier<? extends CompletionStage<? extends T>> future) {
        Objects.requireNonNull(future, "future");
        return new Op.Async<>((fiber, resume) -> {
            final CompletionStage<? extends T> stage = Objects.requireNonNull(future.get(), "The supplier returned no future");
            stage.whenComplete((value, error) -> resume.accept(error == null
                    ? Exit.success(value)
                    : Exit.failure(Cause.ofFuture(error))));
            return null;
        });
    }

    /**
     * Creates an effect that waits for work reporting its outcome through a callback, for APIs that use callbacks
     * and for waiting on things that are not effects. The work is started each time the effect runs. The effect
     * waits without blocking a thread and continues in the context it was in once the outcome arrives.
     *
     * <pre>{@code
     * Effect.<Report>callback(resume -> {
     *     var task = scanner.start(report -> resume.accept(Exit.success(report)));
     *     return task::cancel;
     * })
     * }</pre>
     * <p>
     * If the effect is interrupted while it waits, the action {@code callback} returned is run and the effect stops
     * waiting; an outcome delivered afterwards is ignored.
     *
     * @param callback starts the work and returns what to do on interruption
     * @param <T>      the type of the value
     * @return an effect waiting for the outcome
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public static <T extends @Nullable Object> Effect<T> callback(final Callback<T> callback) {
        Objects.requireNonNull(callback, "callback");
        return new Op.Async<>((fiber, resume) -> {
            final Action cancel;
            try {
                cancel = callback.register(exit -> resume.accept(Objects.requireNonNull(exit, "exit")));
            } catch (final Throwable t) {
                resume.accept(Exit.failure(Cause.of(t)));
                return null;
            }
            if (cancel == null) return null;
            return () -> {
                try {
                    cancel.run();
                } catch (final RuntimeException | Error e) {
                    throw e;
                } catch (final Exception e) {
                    throw new CompletionException(e);
                }
            };
        });
    }

    /**
     * Creates an effect that builds another effect each time it runs, for example to recurse.
     *
     * @param effect makes the effect to run
     * @param <T>    the type of the value
     * @return an effect running what {@code effect} makes
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public static <T extends @Nullable Object> Effect<T> defer(final Supplier<? extends Effect<? extends T>> effect) {
        Objects.requireNonNull(effect, "effect");
        return new Op.FlatMap<>(succeed(null), ignored -> effect.get());
    }

    /**
     * Creates an effect that waits without blocking a thread. Afterwards the effect continues in the context it was
     * in.
     *
     * @param duration how long to wait
     * @return an effect that waits
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public static Effect<@Nullable Void> sleep(final Duration duration) {
        Objects.requireNonNull(duration, "duration");
        return new Op.Async<>((fiber, resume) -> Timer.schedule(duration, () -> resume.accept(Exit.success(null))));
    }

    /**
     * Creates an effect that runs several effects and collects their values in order. The effects start one after
     * another, so those that switch context run in parallel. The first failure interrupts the others and is the
     * result.
     *
     * @param effects the effects to run
     * @param <T>     the type of the values
     * @return an effect producing all values in the order of {@code effects}
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public static <T extends @Nullable Object> Effect<List<T>> all(final Collection<? extends Effect<? extends T>> effects) {
        final List<Effect<? extends T>> copy = List.copyOf(effects);
        return new Op.Async<>((parent, resume) -> {
            final var size = copy.size();
            if (size == 0) {
                resume.accept(Exit.success(List.of()));
                return null;
            }
            final var values = new Object[size];
            final var remaining = new AtomicInteger(size);
            final var done = new AtomicBoolean();
            final var fibers = new Fiber<?>[size];
            final Runnable interruptAll = () -> {
                for (final var fiber : fibers) if (fiber != null) fiber.interrupt("Another effect of all() failed");
            };
            for (var i = 0; i < size && !done.get(); i++) {
                final var index = i;
                final Fiber<? extends T> fiber = parent.child(copy.get(i));
                synchronized (fibers) {
                    fibers[i] = fiber;
                }
                fiber.observe(exit -> {
                    if (exit instanceof Exit.Success<?>(final var value)) {
                        values[index] = value;
                        if (remaining.decrementAndGet() == 0 && done.compareAndSet(false, true)) {
                            @SuppressWarnings("unchecked") final var list = (List<T>) Collections.unmodifiableList(Arrays.asList(values));
                            resume.accept(Exit.success(list));
                        }
                    } else if (done.compareAndSet(false, true)) {
                        synchronized (fibers) {
                            interruptAll.run();
                        }
                        resume.accept(exit);
                    }
                });
                fiber.start();
            }
            return () -> {
                done.set(true);
                synchronized (fibers) {
                    interruptAll.run();
                }
            };
        });
    }

    /**
     * Creates an effect that runs several effects and collects their values in order, like {@link #all(Collection)}.
     *
     * @param effects the effects to run
     * @param <T>     the type of the values
     * @return an effect producing all values in the order of {@code effects}
     */
    @SafeVarargs
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public static <T extends @Nullable Object> Effect<List<T>> all(final Effect<? extends T>... effects) {
        return all(Arrays.asList(effects));
    }

    /**
     * Transforms the value, where the effect currently runs.
     *
     * @param mapper the transformation
     * @param <R>    the type of the new value
     * @return a new effect
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public final <R extends @Nullable Object> Effect<R> map(final Function<? super T, ? extends R> mapper) {
        Objects.requireNonNull(mapper, "mapper");
        return new Op.FlatMap<>(this, value -> succeed(mapper.apply(value)));
    }

    /**
     * Continues with the effect a function makes from the value.
     *
     * @param mapper makes the next effect
     * @param <R>    the type of the new value
     * @return a new effect
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public final <R extends @Nullable Object> Effect<R> flatMap(final Function<? super T, ? extends Effect<? extends R>> mapper) {
        return new Op.FlatMap<>(this, mapper);
    }

    /**
     * Continues with another effect, discarding the value.
     *
     * @param next the effect to run afterwards
     * @param <R>  the type of the new value
     * @return a new effect
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public final <R extends @Nullable Object> Effect<R> andThen(final Effect<? extends R> next) {
        Objects.requireNonNull(next, "next");
        return new Op.FlatMap<>(this, ignored -> next);
    }

    /**
     * Passes the value to an action and keeps it.
     *
     * @param action the action
     * @return a new effect
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public final Effect<T> tap(final Consumer<? super T> action) {
        Objects.requireNonNull(action, "action");
        return map(value -> {
            action.accept(value);
            return value;
        });
    }

    /**
     * Passes the throwable of a failure to an action, for example to log it, and keeps failing. Interruptions are
     * not passed.
     *
     * @param action the action
     * @return a new effect
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public final Effect<T> tapError(final Consumer<? super Throwable> action) {
        Objects.requireNonNull(action, "action");
        return new Op.Fold<>(this, cause -> {
            action.accept(cause.error());
            return new Op.Fail<>(cause);
        }, Effect::succeed, false);
    }

    /**
     * Runs this effect in a context. Later steps stay there unless they choose another.
     *
     * @param context where to run
     * @return a new effect
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public final Effect<T> on(final Context context) {
        return on(new Op.Shift(Objects.requireNonNull(context, "context"), false));
    }

    private Effect<T> on(final Op.Shift shift) {
        return new Op.FlatMap<>(shift, ignored -> this);
    }

    /**
     * Transforms the value on the server thread (the global region on Folia).
     *
     * @param mapper the transformation
     * @param <R>    the type of the new value
     * @return a new effect
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public final <R extends @Nullable Object> Effect<R> thenSync(final Function<? super T, ? extends R> mapper) {
        return thenOn(Op.Shift.SYNC, mapper);
    }

    /**
     * Transforms the value on an async worker thread.
     *
     * @param mapper the transformation
     * @param <R>    the type of the new value
     * @return a new effect
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public final <R extends @Nullable Object> Effect<R> thenAsync(final Function<? super T, ? extends R> mapper) {
        return thenOn(Op.Shift.ASYNC, mapper);
    }

    /**
     * Transforms the value in a context.
     *
     * @param context where to transform it
     * @param mapper  the transformation
     * @param <R>     the type of the new value
     * @return a new effect
     */
    @CheckReturnValue
    @Contract(value = "_, _ -> new", pure = true)
    public final <R extends @Nullable Object> Effect<R> thenOn(final Context context, final Function<? super T, ? extends R> mapper) {
        return thenOn(new Op.Shift(Objects.requireNonNull(context, "context"), false), mapper);
    }

    private <R extends @Nullable Object> Effect<R> thenOn(final Op.Shift shift, final Function<? super T, ? extends R> mapper) {
        Objects.requireNonNull(mapper, "mapper");
        return new Op.FlatMap<>(this, value -> new Op.FlatMap<>(shift, ignored -> succeed(mapper.apply(value))));
    }

    /**
     * Runs this effect and another, like {@link #all(Collection)}, and combines their values.
     *
     * @param other    the other effect
     * @param combiner combines both values
     * @param <U>      the type of the other value
     * @param <R>      the type of the combined value
     * @return a new effect
     */
    @CheckReturnValue
    @Contract(value = "_, _ -> new", pure = true)
    @SuppressWarnings("unchecked")
    public final <U extends @Nullable Object, R extends @Nullable Object> Effect<R> zip(
            final Effect<? extends U> other, final BiFunction<? super T, ? super U, ? extends R> combiner
    ) {
        Objects.requireNonNull(other, "other");
        Objects.requireNonNull(combiner, "combiner");
        return Effect.<@Nullable Object>all(this, other).map(values -> combiner.apply((T) values.getFirst(), (U) values.get(1)));
    }

    /**
     * Replaces any failure, except an interruption, with a value.
     *
     * @param handler makes the value from the throwable
     * @return a new effect
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public final Effect<T> recover(final Function<? super Throwable, ? extends T> handler) {
        Objects.requireNonNull(handler, "handler");
        return catchAll(error -> succeed(handler.apply(error)));
    }

    /**
     * Replaces failures whose throwable is an instance of a type with a value; other failures stay.
     *
     * @param type    the type of throwable to recover from
     * @param handler makes the value from the throwable
     * @param <E>     the type of throwable
     * @return a new effect
     */
    @CheckReturnValue
    @Contract(value = "_, _ -> new", pure = true)
    public final <E extends Throwable> Effect<T> recover(final Class<E> type, final Function<? super E, ? extends T> handler) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(handler, "handler");
        return new Op.Fold<>(this, cause -> type.isInstance(cause.error())
                ? succeed(handler.apply(type.cast(cause.error())))
                : new Op.Fail<>(cause), Effect::succeed, false);
    }

    /**
     * Continues with another effect after any failure except an interruption.
     *
     * @param handler makes the effect to continue with from the throwable
     * @return a new effect
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public final Effect<T> catchAll(final Function<? super Throwable, ? extends Effect<? extends T>> handler) {
        Objects.requireNonNull(handler, "handler");
        return new Op.Fold<>(this, cause -> handler.apply(cause.error()), Effect::succeed, false);
    }

    /**
     * Runs another effect after any failure except an interruption.
     *
     * @param fallback the effect to run instead
     * @return a new effect
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public final Effect<T> orElse(final Effect<? extends T> fallback) {
        Objects.requireNonNull(fallback, "fallback");
        return catchAll(ignored -> fallback);
    }

    /**
     * Replaces the throwable of a failure, keeping its {@link Cause.Kind kind}. Interruptions stay as they are.
     *
     * @param mapper makes the new throwable
     * @return a new effect
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public final Effect<T> mapError(final Function<? super Throwable, ? extends Throwable> mapper) {
        Objects.requireNonNull(mapper, "mapper");
        return new Op.Fold<>(this, cause -> new Op.Fail<>(cause.withError(
                Objects.requireNonNull(mapper.apply(cause.error()), "The mapper returned null"))), Effect::succeed, false);
    }

    /**
     * Fails with {@link Cause.Kind#TIMEOUT} if this effect does not finish in time. On timeout this effect is
     * interrupted: a step that already started finishes, but none after it runs.
     *
     * @param limit how long the effect may take
     * @return a new effect
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public final Effect<T> timeout(final Duration limit) {
        Objects.requireNonNull(limit, "limit");
        return new Op.Async<>((parent, resume) -> {
            final var child = parent.child(this);
            final var timedOut = new AtomicBoolean();
            final var timer = Timer.schedule(limit, () -> {
                timedOut.set(true);
                child.interrupt("Timed out after " + limit);
                resume.accept(Exit.failure(Cause.timeout(limit)));
            });
            child.observe(exit -> {
                timer.run();
                resume.accept(timedOut.get() && !exit.isSuccess() ? Exit.failure(Cause.timeout(limit)) : exit);
            });
            child.start();
            return () -> {
                timer.run();
                child.interrupt("The effect waiting for it was interrupted");
            };
        });
    }

    /**
     * Runs this effect again after a failure, up to {@code times} more times. Interruptions are not retried.
     *
     * @param times how often to retry at most
     * @return the retrying effect
     */
    @CheckReturnValue
    @Contract(pure = true)
    public final Effect<T> retry(final int times) {
        return retry(times, Duration.ZERO);
    }

    /**
     * Runs this effect again after a failure, up to {@code times} more times, waiting between attempts.
     * Interruptions are not retried.
     *
     * @param times how often to retry at most
     * @param delay how long to wait before each retry
     * @return the retrying effect
     */
    @CheckReturnValue
    @Contract(pure = true)
    public final Effect<T> retry(final int times, final Duration delay) {
        if (times < 0) throw new IllegalArgumentException("times must not be negative: " + times);
        Objects.requireNonNull(delay, "delay");
        if (times == 0) return this;
        return new Op.Fold<>(this, cause -> {
            final var again = retry(times - 1, delay);
            return delay.isZero() || delay.isNegative() ? again : sleep(delay).andThen(again);
        }, Effect::succeed, false);
    }

    /**
     * Runs this effect again until it produces a value that matches, waiting between the runs. A failure ends it.
     * Combine it with {@link #timeout(Duration)}, there is no limit otherwise.
     *
     * @param condition whether the value is the one waited for
     * @param interval  how long to wait before each further run
     * @return a new effect that produces the matching value
     */
    @CheckReturnValue
    @Contract(value = "_, _ -> new", pure = true)
    public final Effect<T> repeatUntil(final Predicate<? super T> condition, final Duration interval) {
        Objects.requireNonNull(condition, "condition");
        Objects.requireNonNull(interval, "interval");
        return flatMap(value -> condition.test(value)
                ? succeed(value)
                : sleep(interval).andThen(repeatUntil(condition, interval)));
    }

    /**
     * Waits before running this effect.
     *
     * @param duration how long to wait
     * @return a new effect
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public final Effect<T> delay(final Duration duration) {
        return sleep(duration).andThen(this);
    }

    /**
     * Performs an action after this effect, whether it succeeds, fails or is interrupted. The action cannot be
     * interrupted. If it fails, a successful effect fails with its problem; a failed effect keeps its own problem
     * and gets the action's as suppressed exception.
     *
     * @param finalizer the action
     * @return a new effect
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public final Effect<T> ensuring(final Action finalizer) {
        return ensuring(run(finalizer));
    }

    /**
     * Runs another effect after this effect, whether it succeeds, fails or is interrupted, like
     * {@link #ensuring(Action)}.
     *
     * @param finalizer the effect to run
     * @return a new effect
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    public final Effect<T> ensuring(final Effect<?> finalizer) {
        Objects.requireNonNull(finalizer, "finalizer");
        final var protectedFinalizer = new Op.Uninterruptible<>(finalizer);
        return new Op.Fold<>(this,
                cause -> new Op.Uninterruptible<>(new Op.Fold<>(protectedFinalizer, problem -> {
                    if (problem.error() != cause.error()) cause.error().addSuppressed(problem.error());
                    return new Op.Fail<>(cause);
                }, ignored -> new Op.Fail<>(cause), true)),
                value -> new Op.Uninterruptible<>(new Op.Fold<>(protectedFinalizer, Op.Fail::new, ignored -> succeed(value), true)),
                true);
    }

    /**
     * Protects this effect from interruption: once it has started, an interruption, for example by a timeout or a
     * closing runtime, takes effect after it has ended. Use it for steps that must not be separated, such as
     * taking money from one account and adding it to another, and keep it short: closing the runtime waits for it, but
     * only for a few seconds.
     * <p>
     * An interruption inside of it can only come from something it waits for, such as a cancelled future, so
     * {@link #catchAll} and {@link #exit} handle it like any other failure.
     *
     * @return a new effect
     */
    @CheckReturnValue
    @Contract(value = "-> new", pure = true)
    public final Effect<T> uninterruptible() {
        return new Op.Uninterruptible<>(this);
    }

    /**
     * Produces how this effect ended as a value, so that failures can be inspected without handling exceptions.
     * Interruptions are not turned into values: an interrupted effect stays interrupted.
     *
     * @return a new effect that only fails when interrupted
     */
    @CheckReturnValue
    @Contract(value = "-> new", pure = true)
    public final Effect<Exit<T>> exit() {
        return new Op.Fold<>(this, cause -> succeed(Exit.failure(cause)), value -> succeed(Exit.success(value)), false);
    }

    /**
     * Starts running this effect on the {@link EffectRuntime#current() current runtime} and returns a handle to it.
     * The effect runs on the calling thread until its first context switch or wait.
     * <p>
     * A failure is reported if the handle becomes unreachable without anyone having observed the outcome.
     *
     * @return a handle to the run
     */
    public final Handle<T> runAsync() {
        final var fiber = Fiber.root(this, EffectRuntime.current(), Fiber.Mode.HANDLE, null);
        final var handle = new FiberHandle<>(fiber);
        fiber.start();
        return handle;
    }

    /**
     * Starts running this effect without keeping track of it. Use this when nobody needs the value: a failure is
     * always reported to the runtime's {@link Reporter}.
     */
    public final void fork() {
        Fiber.root(this, EffectRuntime.current(), Fiber.Mode.FORK, null).start();
    }

    /**
     * Runs this effect and blocks the calling thread until it ends, at most for {@code timeout}. Meant for
     * synchronous legacy APIs that cannot return an effect or a future.
     * <p>
     * If a step needs the context the calling thread is in, the calling thread runs it while it waits, so waiting on
     * the server thread for an effect that comes back to the server thread does not deadlock. On timeout or when the
     * calling thread is interrupted, the effect is interrupted too.
     *
     * @param timeout how long to wait at most
     * @return the value
     * @throws EffectException if the effect failed, timed out ({@link Cause.Kind#TIMEOUT}), or the calling thread was
     *                         interrupted ({@link Cause.Kind#INTERRUPTION}, with the interrupt flag restored)
     */
    public final T await(final Duration timeout) throws EffectException {
        Objects.requireNonNull(timeout, "timeout");
        final var runtime = EffectRuntime.current();
        if (this instanceof final Op.Succeed<T> succeed && !runtime.isClosed()) return succeed.value;
        if (this instanceof final Op.Call<T> call && !runtime.isClosed()) return Effects.call(call.callable);
        final var deadline = System.nanoTime() + Timer.saturatedNanos(timeout);
        final var awaiter = new Awaiter();
        final var fiber = new Fiber<>(this, runtime, Fiber.Mode.CHILD, null, awaiter);
        fiber.startDirectly();
        final var exit = fiber.exitNow();
        if (exit == null) return Effects.await(fiber, awaiter, deadline, timeout, true);
        fiber.detach(awaiter);
        awaiter.close();
        return exit.getOrThrow();
    }

    /**
     * Starts running this effect and returns a future completed with its outcome, for APIs that still use futures.
     * Cancelling the future interrupts the effect.
     *
     * @return a new future
     */
    public final CompletableFuture<T> toFuture() {
        final var fiber = Fiber.root(this, EffectRuntime.current(), Fiber.Mode.CHILD, null);
        final var future = Effects.toFuture(fiber);
        fiber.start();
        return future;
    }
}
