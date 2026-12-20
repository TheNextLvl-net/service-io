# 17. Effects instead of futures

## Status

Accepted

## Context

ServiceIO passes asynchronous results around as `CompletableFuture`. Futures start running as soon as they are created, cannot be run again, swallow exceptions nobody joins, and leave the thread a callback runs on to chance. On Paper and Folia that last point matters most: entity, region and world access must happen on the thread that owns them, and every call site does its own scheduling. Blocking legacy bridges (see [ADR 7](0007-synchronous-bridge-resolution.md)) can deadlock when they wait on the server thread for work that needs the server thread.

The goal is one async API, inspired by [Effect](https://effect.website/), that replaces futures everywhere, makes thread switches explicit and cheap to write, and is easy to learn for Java developers who know `CompletableFuture`, `Optional` and `Stream`.

## Decision

Two workspace modules: `effect` (`net.thenextlvl.effect`, plain Java, no Paper dependency, fully unit tested) and `effect-paper` (`net.thenextlvl.effect.paper`, the Paper and Folia contexts and the plugin installation).

- **Effects are lazy descriptions.** `Effect<T>` is an immutable tree of a few primitive operations (succeed, fail, call, flat-map, fold, shift context, async callback, uninterruptible region). Nothing runs until `runAsync()`, `fork()`, `await(Duration)` or `toFuture()`, and every run runs everything again. Retries and repeatable diagnostics rely on this.
- **One type parameter.** There is no typed error or requirements channel; Java has no union types, so a typed error channel would either collapse to `Throwable` or make every signature longer. Problems are throwables classified by `Cause.Kind`:
  - `FAILURE`: expected; `Effect.fail`, checked exceptions, failed futures, and work a context refused (for example a removed entity).
  - `DEFECT`: unexpected; unchecked exceptions and errors thrown by a step.
  - `INTERRUPTION`: cancelled, timed out from the outside, or the runtime was closed.
  - `TIMEOUT`: `timeout(Duration)` or an await ran out of time.

  Recovery operators (`recover`, `catchAll`, `orElse`, `mapError`, `retry`) handle every kind except interruption, so an interrupted effect always stops. `Exit<T>` (`Success` or `Failure` with a `Cause`) is the inspectable outcome of a run.

- **Contexts are first-class.** A `Context` is a name, an `isCurrent()` check and a `dispatch(task, rejected)` method that must eventually run the task or reject it. `Effect.sync` means the server thread (the global region on Folia), `Effect.async` an async worker, `Effect.on(context, …)` and `thenOn(context, …)` any context. A step without a context of its own runs where the previous step ended. Switching to the context the fiber is already in does not hop. This is different from Effect, where `sync` means "synchronous side effect"; here it follows the Bukkit meaning the owner asked for.
- **The runtime is installed, not hard-wired.** `EffectRuntime` holds the sync and async contexts and the `Reporter`. One runtime can be installed at a time; without one a default runtime with virtual threads and no sync context is used, so `Effect.sync` fails clearly instead of running on the wrong thread. Tests install a runtime with fake single-thread contexts. `PaperEffects.install(plugin)` installs the global region scheduler, the async scheduler and the plugin's `ComponentLogger`; `PaperEffects.uninstall()` closes it. Closing a runtime interrupts every effect still running on it; an effect resuming after that fails with an interruption at its next context switch instead of hanging on a scheduler that no longer runs tasks.
- **Fibers interpret effects with an explicit stack.** A run is a fiber that loops over the operations with its own continuation stack, so chains of any length (tested with 100 000 steps) do not grow the thread's stack. Ownership of a fiber moves between threads only by compare-and-set on its state; a waiting fiber is parked in a suspension object, the first resumer wins, later ones are ignored, so there are no double completions. An outcome delivered while the fiber is still registering its wait is handed back to the registering thread instead of being run recursively, which keeps synchronous callbacks (completed futures, inline executors) stack-safe. After a callback from a foreign thread (a future, the timer) the fiber hops back to its context, so user code never runs on the timer thread or on a third-party plugin's thread.
- **Interruption is cooperative.** A step that already started finishes; the fiber stops before the next step and runs `ensuring` finalizers in an uninterruptible region. `timeout(Duration)` runs the effect as a child fiber and interrupts it on timeout, so nothing after the timeout runs, inside or outside the timed-out effect. `all` interrupts the remaining effects after the first failure; cancelling a handle, or a future from `toFuture()`, interrupts the run.
- **Blocking is bounded and does not self-deadlock.** `await(Duration)` always has a limit, restores the interrupt flag and interrupts the effect when it gives up. While a thread waits, every context switch of the awaited fiber is first offered to it: if the waiting thread is in the target context, it runs the step itself. So a Vault bridge on the server thread can await an effect that loads asynchronously and comes back to the server thread.
- **Nothing fails silently** (see [ADR 15](0015-reporting-problems.md)). A failure nobody observes goes to the runtime's `Reporter`: for `fork()` when the run ends, for `runAsync()` when its `Handle` becomes unreachable without anyone having awaited, polled, converted or cancelled it (tracked with a `Cleaner`). Awaits, `toFuture()`, `exit()` and the parent of `all`, `zip` and `timeout` count as observers. The default reporter logs through `System.Logger`; on Paper it logs to the plugin's `ComponentLogger`. A failing reporter or observer is logged, never propagated.
- **Static analysis catches forgotten effects.** Every method that only builds an effect is annotated `@Contract(pure = true)` and `@CheckReturnValue` (JetBrains annotations), so IntelliJ and other tools warn when an effect is created and dropped, the most likely mistake with lazy effects. Methods that run something (`runAsync`, `fork`, `await`, `toFuture`, `cancel`) carry no purity claim.
- **ServiceIO uses effects everywhere.** Every API method that used to return a `CompletableFuture` returns an `Effect` and is annotated `@Contract(pure = true)` and `@CheckReturnValue`. The controller interfaces require implementations to do no work until the effect is run, which makes the purity claim true; argument and capability checks may still throw when the method is called. Default methods compose effects and wrap their cache lookups in `Effect.defer`. Providers wrap third-party futures with `Effect.fromFuture(() -> …)` so they stay lazy, wrap synchronous provider calls in `Effect.of` (they run wherever the effect runs, as before on the caller's thread), and use `Effect.sync` or `PaperEffects.entity` where an entity or Bukkit call needs a specific thread. `ServicePlugin` installs the Paper runtime first thing in `onEnable` and uninstalls it last in `onDisable`. Futures remain only at interop boundaries: Brigadier suggestions and the diagnostics test suites, which call `toFuture()` until they are replaced.
- **Small surface.** Constructors `succeed`, `fail`, `of`, `run`, `sync`, `async`, `on`, `fromFuture`, `defer`, `sleep`, `all`; operators `map`, `flatMap`, `andThen`, `tap`, `tapError`, `on`, `thenSync`, `thenAsync`, `thenOn`, `zip`, `recover`, `catchAll`, `orElse`, `mapError`, `timeout`, `retry`, `delay`, `ensuring`, `exit`. Steps that start an effect take a `Callable` or an `Action` so they may throw checked exceptions; transformations take the `java.util.function` types.

## Alternatives considered

- **Failing fast when awaiting on the context the effect needs** (the first plan): a context cannot tell whether it is single-threaded, so an await on an async pool worker for an effect with an async step would have been rejected although another worker could run it. Letting the waiting thread run the step is correct for both cases and returns the result instead of an error.
- **Typed error channel (`Effect<T, E>`):** rejected for the learning curve and for the noise in every signature (see above).
- **Reporting unobserved `runAsync()` failures as soon as they happen:** an effect often completes inside `runAsync()` before the caller could register a callback, which would report failures that are handled a moment later.
- **A full `Schedule` type for retries:** `retry(times)` and `retry(times, delay)` cover the current needs; a schedule can be added without breaking them.

## Consequences and known problems

- Interruption cannot stop a step that is running; a step blocked forever keeps its thread. Steps that call blocking APIs should be bounded themselves.
- A dropped `runAsync()` handle is reported only after garbage collection, which may be much later than the failure. Use `fork()` for fire-and-forget work.
- `Handle.await` only runs steps on the waiting thread if it is the first thread waiting; a step that was already queued for the blocked context before the await started still waits for that context, bounded by the timeout.
- An await cannot detect waits on work outside the effect (for example a future that a sync task completes); the timeout is the only protection.
- `fromFuture` stops waiting when interrupted but does not cancel the future, because it may be shared.
- `all` reports the first failure without waiting for the interrupted siblings to finish their finalizers.
- On Paper, entity and region contexts count as current on the server thread, so a step for a removed entity that needs no hop runs without the removal check; the entity scheduler's retirement only applies when the step is dispatched.
- Closing a runtime does not wait for steps that are running; they finish, and the fiber stops at its next step.
- A fiber does not yield on its own; a long synchronous loop of steps keeps its thread until it switches context or waits.
- An API caller that drops an effect does nothing; only static analysis warns about it. Callers migrating from futures must run every effect they used to fire and forget, for example with `fork()`.
- Effects run before `ServicePlugin` is enabled, for example by plugins that call ServiceIO in `onLoad`, use the default runtime: `Effect.sync` steps fail there.
- The effect tests use JUnit 6 (`org.junit.jupiter:junit-jupiter` `^6.0.0`), declared in `effect/project.jsonc`.
