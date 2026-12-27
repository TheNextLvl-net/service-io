package net.thenextlvl.effect;

import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * One run of an effect: interprets the operations of {@link Op} with an explicit stack, so chains of any length run
 * without growing the thread's stack, and hops between {@link Context contexts}.
 * <p>
 * Exactly one thread owns a running fiber. Ownership moves between threads only through compare-and-set on
 * {@link #state}: a fiber that waits is parked in a {@link Suspension}, and whoever resumes it first (the callback,
 * the context's task, or an interruption) takes it over; everyone later is ignored.
 *
 * @param <T> the type of the value
 */
final class Fiber<T extends @Nullable Object> {
    private static final Object CREATED = new Object();
    private static final Object RUNNING = new Object();
    private static final Object DONE = new Object();
    private static final Object RESTORE = new Object();
    private static final String CLOSED = "The effect runtime is closed";
    private static final Exit<@Nullable Void> ARRIVED = Exit.success(null);

    /**
     * Who looks at the outcome of a fiber, which decides whether an unobserved failure is reported.
     */
    enum Mode {
        /**
         * Fire and forget: a failure is reported unless an observer is registered by then.
         */
        FORK,
        /**
         * Started for a {@link Handle}: a failure is reported once the handle is unreachable without being observed.
         */
        HANDLE,
        /**
         * Started by another fiber or an await, which always observes it.
         */
        CHILD
    }

    final EffectRuntime runtime;
    private final Mode mode;
    private final AtomicReference<Object> state = new AtomicReference<>(CREATED);
    private final ArrayDeque<Object> stack = new ArrayDeque<>(6);
    private final Object lock = new Object();

    private @Nullable Effect<T> start;
    private @Nullable Context context;
    private int uninterruptibleDepth;
    private volatile boolean uninterruptible;
    private final boolean shielded;
    private boolean interruptDelivered;
    private volatile boolean interruptRequested;
    private volatile String interruptReason = "interrupted";
    volatile @Nullable Awaiter awaiter;
    private final @Nullable Fiber<?> parent;

    private @Nullable Exit<T> exit;
    private @Nullable List<Consumer<? super Exit<T>>> observers;
    private boolean registered;
    private boolean direct;
    private boolean observed;
    private boolean abandoned;
    private boolean reported;

    Fiber(final Effect<T> start, final EffectRuntime runtime, final Mode mode, @Nullable final Context context, @Nullable final Awaiter awaiter) {
        this(start, runtime, mode, context, awaiter, null);
    }

    private Fiber(
            final Effect<T> start, final EffectRuntime runtime, final Mode mode, @Nullable final Context context,
            @Nullable final Awaiter awaiter, @Nullable final Fiber<?> parent
    ) {
        this.parent = parent;
        this.shielded = parent != null && parent.isProtected();
        this.start = Objects.requireNonNull(start, "start");
        this.runtime = runtime;
        this.mode = mode;
        this.context = context;
        this.awaiter = awaiter;
    }

    /**
     * Creates a fiber that starts in the context the calling thread is in, if the runtime knows it.
     */
    static <T extends @Nullable Object> Fiber<T> root(final Effect<T> effect, final EffectRuntime runtime, final Mode mode, @Nullable final Awaiter awaiter) {
        return new Fiber<>(effect, runtime, mode, runtime.contextOfCurrentThread(), awaiter);
    }

    /**
     * Creates a fiber that runs part of this fiber's work and continues where this fiber currently is.
     */
    <S extends @Nullable Object> Fiber<S> child(final Effect<S> effect) {
        return new Fiber<>(effect, runtime, Mode.CHILD, context, awaiter, this);
    }

    /**
     * Returns whether the fiber belongs to an uninterruptible region of a parent. Closing the runtime does not
     * interrupt it, but the parent still can, for example when a timeout inside the region ends.
     */
    boolean isShielded() {
        return shielded;
    }

    /**
     * Returns whether the fiber has to continue although the runtime is closed.
     */
    boolean isProtected() {
        return shielded || uninterruptible;
    }

    /**
     * Runs the fiber on the calling thread until it completes or first waits.
     */
    void start() {
        if (!state.compareAndSet(CREATED, RUNNING)) throw new IllegalStateException("Fiber already started");
        registered = runtime.register(this);
        if (registered) run(null);
        else reject();
    }

    /**
     * Runs the fiber like {@link #start()} for a caller that waits for it. The runtime only gets to know the fiber once
     * it waits for something or must not be interrupted, and only then looks up the current context, because most awaited effects do neither and end right here.
     */
    void startDirectly() {
        if (!state.compareAndSet(CREATED, RUNNING)) throw new IllegalStateException("Fiber already started");
        direct = !runtime.isClosed();
        if (direct) run(null);
        else reject();
    }

    private void reject() {
        interruptDelivered = true;
        complete(Exit.failure(Cause.interruption(CLOSED)));
    }

    /**
     * Makes a fiber that was {@link #startDirectly() started directly} known to the runtime.
     */
    private void register() {
        direct = false;
        if (context == null) context = runtime.contextOfCurrentThread();
        registered = runtime.register(this);
        if (!registered) interruptByClosing();
    }

    private void interruptByClosing() {
        direct = false;
        interruptReason = CLOSED;
        interruptRequested = true;
    }

    /**
     * Returns whether the fiber has to stop before its next step.
     */
    private boolean isInterrupted() {
        if (direct && runtime.isClosed()) interruptByClosing();
        return interruptRequested && !interruptDelivered && !uninterruptible;
    }

    /**
     * Returns the outcome if the fiber is done, without observing it.
     */
    @Nullable
    Exit<T> exitNow() {
        synchronized (lock) {
            return exit;
        }
    }

    /**
     * Registers a callback for the outcome, which counts as observing it. Runs the callback at once if the fiber
     * is already done.
     */
    void observe(final Consumer<? super Exit<T>> observer) {
        final Exit<T> done;
        synchronized (lock) {
            observed = true;
            if (exit == null) {
                addObserver(observer);
                return;
            }
            done = exit;
        }
        notify(observer, done);
    }

    /**
     * Registers a callback for the end of the fiber, which does not count as observing the outcome.
     */
    void onDone(final Runnable callback) {
        synchronized (lock) {
            if (exit == null) {
                addObserver(ignored -> callback.run());
                return;
            }
        }
        callback.run();
    }

    private void addObserver(final Consumer<? super Exit<T>> observer) {
        if (observers == null) observers = new ArrayList<>(2);
        observers.add(observer);
    }

    /**
     * Marks the outcome as observed without registering a callback, for example by cancelling.
     */
    void markObserved() {
        synchronized (lock) {
            observed = true;
        }
    }

    /**
     * Lets an awaiting thread receive this fiber's continuations, unless another thread already does.
     */
    void attach(final Awaiter waiting) {
        synchronized (lock) {
            if (awaiter == null) awaiter = waiting;
        }
    }

    /**
     * Hands a continuation to the thread waiting for this fiber, or else for the closest parent that is awaited, so
     * that an await that started after a child was created still receives the child's continuations.
     *
     * @return {@code false} if no thread takes it, in which case the caller dispatches it normally
     */
    private boolean offer(final Context target, final Runnable task, final Consumer<Throwable> rejected) {
        for (Fiber<?> fiber = this; fiber != null; fiber = fiber.parent) {
            final var waiting = fiber.awaiter;
            if (waiting != null && waiting.offer(target, task, rejected)) return true;
        }
        return false;
    }

    /**
     * Stops handing continuations to an awaiting thread that stopped waiting.
     */
    void detach(final Awaiter waiting) {
        synchronized (lock) {
            if (awaiter == waiting) awaiter = null;
        }
    }

    /**
     * Called when the {@link Handle} of this fiber became unreachable.
     */
    void abandon() {
        final Exit<T> done;
        synchronized (lock) {
            abandoned = true;
            if (exit == null || observed || reported || exit.isSuccess()) return;
            reported = true;
            done = exit;
        }
        report(done);
    }

    /**
     * Asks the fiber to stop. It stops before its next step, or at once if it is waiting; finalizers still run.
     */
    void interrupt(final String reason) {
        if (interruptRequested) return;
        interruptReason = reason;
        interruptRequested = true;
        while (true) {
            final var current = state.get();
            if (current instanceof Suspension.Registering registering) {
                if (registering.suspension().uninterruptible) return;
                if (state.compareAndSet(current, new Ready(interruption(), true))) return;
            } else if (current instanceof Suspension suspension) {
                if (suspension.uninterruptible) return;
                if (state.compareAndSet(current, RUNNING)) {
                    cancel(suspension);
                    interruptDelivered = true;
                    proceed(suspension, interruption(), true);
                    return;
                }
            } else {
                return;
            }
        }
    }

    private Exit<?> interruption() {
        return Exit.failure(Cause.interruption(interruptReason));
    }

    private void cancel(final Suspension suspension) {
        final var canceler = suspension.canceler;
        if (canceler == null) return;
        try {
            canceler.run();
        } catch (final Throwable t) {
            runtime.report(Cause.defect(t));
        }
    }

    /**
     * Delivers the outcome a suspension waited for. Only the first delivery for a suspension counts.
     */
    void resume(final Suspension suspension, final Exit<?> outcome) {
        if (suspension.arrive != null && outcome.isSuccess() && suspension.registrant != Thread.currentThread()) {
            while (state.get() == suspension.registering) Thread.onSpinWait();
        } else if (state.compareAndSet(suspension.registering, new Ready(outcome, false))) return;
        if (state.compareAndSet(suspension, RUNNING)) proceed(suspension, outcome, suspension.hop);
    }

    /**
     * Continues a fiber this thread has just taken over, first hopping back to the fiber's context if needed.
     */
    private void proceed(final Suspension suspension, final Exit<?> outcome, final boolean hop) {
        final var arrived = outcome.isSuccess() && suspension.arrive != null;
        final var input = accept(suspension, outcome);
        if (hop && !arrived) {
            final var target = context != null ? context : runtime.async();
            if (!runtime.isClosed() && !target.isCurrent()) {
                final var next = new Suspension(target, false, input, uninterruptible);
                final var ready = suspend(next, dispatch(target));
                if (ready == null) return;
                run(ready);
                return;
            }
        }
        run(input);
    }

    /**
     * Turns what a suspension received into the input of the run loop, and moves the fiber into the context it
     * arrived in.
     */
    private Exit<?> accept(final Suspension suspension, final Exit<?> outcome) {
        if (outcome.isSuccess()) {
            if (suspension.arrive != null) context = suspension.arrive;
            return suspension.carry != null ? suspension.carry : outcome;
        }
        if (suspension.carry != null && !suspension.carry.isSuccess()) return suspension.carry;
        return outcome;
    }

    /**
     * Parks the fiber while a registrar starts the work it waits for.
     *
     * @return the outcome if it was delivered while registering, so the caller continues on this thread;
     * {@code null} if the fiber is parked and this thread must let go of it
     */
    private @Nullable Exit<?> suspend(final Suspension suspension, final Op.Registrar registrar) {
        if (direct) register();
        suspension.registrant = Thread.currentThread();
        state.set(suspension.registering);
        try {
            suspension.canceler = registrar.register(this, outcome -> resume(suspension, outcome));
        } catch (final Throwable t) {
            resume(suspension, Exit.failure(Cause.defect(t)));
        }
        if (state.compareAndSet(suspension.registering, suspension)) {
            if (interruptRequested && !interruptDelivered && !suspension.uninterruptible) interrupt0(suspension);
            return null;
        }
        final var ready = (Ready) state.get();
        state.set(RUNNING);
        if (ready.interrupted) {
            cancel(suspension);
            interruptDelivered = true;
        }
        return accept(suspension, ready.outcome);
    }

    private void interrupt0(final Suspension suspension) {
        if (state.compareAndSet(suspension, RUNNING)) {
            cancel(suspension);
            interruptDelivered = true;
            proceed(suspension, interruption(), true);
        }
    }

    /**
     * A registrar that schedules the fiber's continuation in a context, letting a thread awaiting this fiber run it
     * when that thread is in the context itself.
     */
    private Op.Registrar dispatch(final Context target) {
        return (fiber, resume) -> {
            final Runnable task = () -> resume.accept(ARRIVED);
            final Consumer<Throwable> rejected = error -> resume.accept(Exit.failure(Cause.failure(error)));
            if (runtime.isClosed() && target == runtime.async()) EffectRuntime.dispatchAfterClose(task, rejected);
            else if (!offer(target, task, rejected)) target.dispatch(task, rejected);
            return null;
        };
    }

    @SuppressWarnings("unchecked")
    private void run(@Nullable final Exit<?> resumed) {
        Effect<?> current = null;
        @Nullable Object value = null;
        Cause failure = null;
        if (resumed == null) {
            current = start;
            start = null;
        } else if (resumed instanceof Exit.Success<?> success) {
            value = success.value();
        } else {
            failure = ((Exit.Failure<?>) resumed).cause();
        }
        while (true) {
            if (current != null) {
                if (!(current instanceof Op.Uninterruptible<?>) && isInterrupted()) {
                    interruptDelivered = true;
                    current = null;
                    value = null;
                    failure = Cause.interruption(interruptReason);
                    continue;
                }
                if (current instanceof Op.Succeed<?> succeed) {
                    value = succeed.value;
                    failure = null;
                    current = null;
                } else if (current instanceof Op.FlatMap<?> flatMap) {
                    stack.push(flatMap);
                    current = flatMap.source;
                } else if (current instanceof Op.Call<?> call) {
                    current = null;
                    try {
                        value = call.callable.call();
                        failure = null;
                    } catch (final Throwable t) {
                        value = null;
                        failure = Cause.of(t);
                    }
                } else if (current instanceof Op.Fold<?> fold) {
                    stack.push(fold);
                    current = fold.source;
                } else if (current instanceof Op.Fail<?> fail) {
                    value = null;
                    failure = fail.cause;
                    current = null;
                } else if (current instanceof Op.Shift shift) {
                    current = null;
                    value = null;
                    failure = null;
                    final Context target;
                    try {
                        target = shift.resolve(runtime);
                    } catch (final Throwable t) {
                        failure = Cause.defect(t);
                        continue;
                    }
                    if (runtime.isClosed() && !isProtected()) {
                        interruptRequested = true;
                        interruptDelivered = true;
                        failure = Cause.interruption(CLOSED);
                    } else if (!target.isCurrent()) {
                        final var suspension = new Suspension(target, true, null, uninterruptible);
                        final var ready = suspend(suspension, dispatch(target));
                        if (ready == null) return;
                        if (!ready.isSuccess()) failure = ((Exit.Failure<?>) ready).cause();
                    } else {
                        context = target;
                    }
                } else if (current instanceof Op.Async<?> async) {
                    current = null;
                    final var suspension = new Suspension(null, true, null, uninterruptible);
                    final var ready = suspend(suspension, async.registrar);
                    if (ready == null) return;
                    if (ready instanceof Exit.Success<?> success) {
                        value = success.value();
                        failure = null;
                    } else {
                        value = null;
                        failure = ((Exit.Failure<?>) ready).cause();
                    }
                } else if (current instanceof Op.Uninterruptible<?> region) {
                    if (direct) register();
                    uninterruptibleDepth++;
                    uninterruptible = true;
                    stack.push(RESTORE);
                    current = region.source;
                } else {
                    failure = Cause.defect(new IllegalStateException("Unknown effect " + current.getClass().getName()));
                    current = null;
                }
            } else {
                final var frame = stack.poll();
                if (frame == null) {
                    complete(failure == null ? Exit.success((T) value) : Exit.failure(failure));
                    return;
                }
                if (frame == RESTORE) {
                    uninterruptible = --uninterruptibleDepth > 0;
                    continue;
                }
                if (failure == null && isInterrupted()) {
                    interruptDelivered = true;
                    value = null;
                    failure = Cause.interruption(interruptReason);
                }
                if (failure == null) {
                    try {
                        current = Objects.requireNonNull(frame instanceof Op.FlatMap<?> flatMap
                                ? flatMap.next.apply(value)
                                : ((Op.Fold<?>) frame).success.apply(value), "A step returned null instead of an effect");
                    } catch (final Throwable t) {
                        value = null;
                        failure = Cause.of(t);
                    }
                } else if (frame instanceof Op.Fold<?> fold && (fold.catchesInterruption || failure.isRecoverable() || uninterruptible)) {
                    final var cause = failure;
                    failure = null;
                    try {
                        current = Objects.requireNonNull(fold.failure.apply(cause), "A handler returned null instead of an effect");
                    } catch (final Throwable t) {
                        failure = Cause.of(t);
                    }
                }
            }
        }
    }

    private void complete(final Exit<T> outcome) {
        state.set(DONE);
        if (registered) runtime.unregister(this);
        final List<Consumer<? super Exit<T>>> toNotify;
        final boolean report;
        synchronized (lock) {
            exit = outcome;
            toNotify = observers != null ? observers : List.of();
            observers = null;
            report = !outcome.isSuccess() && !observed && (mode == Mode.FORK || (mode == Mode.HANDLE && abandoned));
            if (report) reported = true;
        }
        for (final var observer : toNotify) notify(observer, outcome);
        if (report) report(outcome);
    }

    private void notify(final Consumer<? super Exit<T>> observer, final Exit<T> outcome) {
        try {
            observer.accept(outcome);
        } catch (final Throwable t) {
            runtime.report(Cause.defect(t));
        }
    }

    private void report(final Exit<T> outcome) {
        if (outcome instanceof Exit.Failure<T>(final var cause)) runtime.report(cause);
    }

    /**
     * A place where a fiber waits: for a context to run its continuation, or for an asynchronous callback.
     */
    static final class Suspension {
        final Registering registering = new Registering(this);
        final @Nullable Context arrive;
        final boolean hop;
        final @Nullable Exit<?> carry;
        final boolean uninterruptible;
        volatile @Nullable Runnable canceler;
        volatile @Nullable Thread registrant;

        /**
         * @param arrive          the context the fiber is in once a successful outcome arrives, or {@code null}
         * @param hop             whether to hop back to the fiber's context when resumed from another thread
         * @param carry           the input to continue with on arrival, replacing the outcome, or {@code null}
         * @param uninterruptible whether an interruption must not resume this suspension
         */
        Suspension(@Nullable final Context arrive, final boolean hop, @Nullable final Exit<?> carry, final boolean uninterruptible) {
            this.arrive = arrive;
            this.hop = hop;
            this.carry = carry;
            this.uninterruptible = uninterruptible;
        }

        /**
         * The state of a fiber while its suspension is being registered; an outcome delivered now is handed to the
         * registering thread instead of being run by the deliverer. Arriving in another context is the exception: the
         * thread that arrived waits for the registration to end and continues the fiber itself, because the
         * registering thread is not in that context.
         */
        record Registering(Suspension suspension) {
        }
    }

    /**
     * An outcome delivered while its suspension was being registered.
     */
    private record Ready(Exit<?> outcome, boolean interrupted) {
    }
}
