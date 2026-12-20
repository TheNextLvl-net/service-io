# 18. Diagnostics as scenarios with deadlines

## Status

Accepted

## Context

`/service test <service>` runs test suites written against `CommandSourceStack` and `CompletableFuture` (see [ADR 6](0006-economy-diagnostics.md)):

- They are tied to a command sender and cannot run unattended.
- They got a per-step timeout of 30 seconds afterwards.
- Some steps change real data.

ServiceIO reports problems, and in advance wherever it can ([ADR 15](0015-reporting-problems.md)). The owner wants diagnostics that are a module of their own, with scenarios and deadlines a task must meet to pass, and an API that makes adding tests easy. Evaluation should be idempotent, so it can run in the background on every server start and tell the server owner about problems before they happen.

## Decision

A workspace module `diagnostics` (`net.thenextlvl.diagnostics`, plain Java). It depends only on `effect` ([ADR 17](0017-effects.md)) and knows nothing about Paper or the services API. The plugin provides the runtime, the sinks and the requirements that need the server.

- **Scenarios are immutable values built with an immutable builder.** A scenario has a subject, a name, a description and an impact. It also declares requirements, setup, test and cleanup steps, and deadlines. Each step is a function from a `Scope` to an `Effect`. Every builder method returns a new builder and is `@Contract(pure = true)`, so a builder can serve as a template, for example one per provider. A forgotten `build()` is flagged like a dropped effect. `Diagnostics.run` and `schedule` only build effects and are marked `@CheckReturnValue`.
- **State is shared through typed keys.** `step(name, key, action)` stores the step's value in the run's `Scope`, and later steps read it with `scope.get(key)`. A step that produces `null` for a key fails. Each run gets a fresh scope, so nothing leaks between runs. Requirements also put their value in the scope (`scope.get(requirement)`), which is how the plugin will hand an online player to a scenario.
- **Deadlines on three levels.**
  - Each step has a deadline: 30 seconds by default, as before, or `.within(...)`.
  - The setup and test steps together must meet the scenario deadline. It defaults to the sum of their deadlines, so it is always finite.
  - Cleanup has its own deadline, which defaults to the sum of the cleanup step deadlines.

  Each requirement is bounded by `RunOptions.requirementDeadline`. A run has a deadline too: no scenario starts after it, and a running scenario's test phase is cut to the time left. Cleanup always gets its full deadline, because leftover state is worse than a late report. A timeout is reported as `TIMED_OUT` with the limit, for example "timed out after 5s", and the steps after it do not run.

- **Every step starts on a fresh async task.** `Effect.timeout` runs its effect on the calling thread until the first wait. A step that blocked without switching context would therefore delay its own timeout until it returned. So each step and each requirement first hops to the async context and yields once (`Effect.sleep(Duration.ZERO)`), and the timeout can then fire on time.
- **Cleanup always runs and is reported on its own.** The cleanup phase is attached with `ensuring`, so it runs uninterruptibly after success, failure, timeout and cancellation. Every cleanup step runs, even after an earlier one failed. `cleanup(name, key, action)` is skipped when the key was never stored. A failed, timed-out or unfinished cleanup gives the scenario the status `CLEANUP_FAILED`, which outranks every other status. Its message keeps the test failure, if there was one, and adds "state may have been left behind".
- **Impact makes background runs safe.**
  - `READ_ONLY` scenarios only read.
  - `SELF_CLEANING` scenarios create disposable state and must declare a cleanup step; `build()` refuses them otherwise.
  - `MUTATING` scenarios only run when the run's `maxImpact` allows them.

  The impact must be declared; no default could be both safe and unsurprising. `RunOptions.defaults()` allows `SELF_CLEANING`, and `schedule` caps every run at `SELF_CLEANING` whatever its options say. Mutating scenarios that a run selects but does not allow are reported as `SKIPPED` with the reason.

- **Requirements are generic preconditions.** A `Requirement<T>` is a name and an effect that produces `Available(value)` or `Unavailable(reason)`. Unavailable means `SKIPPED`, which is not a problem. An evaluation that fails or times out means `FAILED` or `TIMED_OUT`. Neither runs the setup or the cleanup.
- **Statuses.** Scenarios end as `PASSED`, `FAILED`, `TIMED_OUT`, `SKIPPED` or `CLEANUP_FAILED`, and steps with the first four. `Status.isProblem()` is true for `FAILED`, `TIMED_OUT` and `CLEANUP_FAILED`. A `Report` lists every requirement and every declared step in order; steps that did not run are `SKIPPED` with the reason. `CheckFailure` from `Expect` is unchecked, so checks work inside `map` and `tap`, but it is reported as an expected failure, not as a defect.
- **Runs are isolated, bounded and never fail.**
  - Subjects go to at most `parallelism` workers; a worker runs the scenarios of one subject one after another.
  - A subject that another run is evaluating at the same time, such as the background run and `/service test`, is skipped with a reason instead of being run twice.
  - Each scenario runs in its own root fiber, started on its own async task. The worker waits for the scenario's report as a value. Nothing a scenario does reaches the worker or the other scenarios: not an exception, not a hang, not even an interruption from a cancelled future.
  - A hard limit (the run deadline, plus the longest requirement and cleanup time of a selected scenario, plus 10 seconds) ends the run even if a sink or the framework misbehaves.
  - The run's effect only ends with a `RunReport`, or with an interruption if it is cancelled. Cancelling a run cancels its scenarios, which still clean up and report.
- **Nothing is swallowed.** Every selected scenario reaches every sink exactly once, as does every scenario that never started because the run's deadline passed. A sink that throws is logged and does not affect other sinks or the run; if it threw for a problem, the problem is logged in full. With no sink registered, problems go to `System.Logger` `net.thenextlvl.diagnostics`. Sinks are called on the thread that finished the scenario and must hand slow work to another context.
- **Scheduling uses effects, not a server scheduler.** `schedule(Schedule.after(delay).every(interval))` is an effect that sleeps with `Effect.sleep` and repeats until cancelled. The plugin runs it with `runAsync()` and cancels the handle on disable. Each run takes a snapshot of the registry when it starts, so scenarios registered later are picked up by the next run.
- **Idempotence is made easy and visible.** The framework helps in four ways:
  - every run gets a fresh scope;
  - keyed cleanup runs only for state that was created;
  - self-cleaning scenarios cannot be built without a cleanup step;
  - `Report.normalized()` drops durations and throwables, so tests can assert that two runs give equal reports.

  When a scenario does leave state behind, its cleanup fails and the status is `CLEANUP_FAILED`.

- **Plain-text formatting.** `TextFormat` renders a headline, a full report with one line per step and its notes, and a run summary for logs. `ReportSink.logging(System.Logger)` uses it. The plugin renders its own components for chat.

## Alternatives considered

- **Mutable builders:** rejected so that builders can be shared as templates and the `@Contract(pure = true)` annotations are true.
- **Running cleanup as a separate step after the test phase:** a cancelled run would skip it. `ensuring` keeps it uninterruptible.
- **Waiting for a scenario with `Handle.join()`:** an interruption inside the scenario, such as a provider's cancelled future, would propagate to the worker and, through `Effect.all`, cancel every other subject. The effect module has no public way to turn an interruption into a value or to wait on a callback. The worker therefore completes a private `CompletableFuture` from `Handle.onExit` and waits for it with `Effect.fromFuture`. The future is never exposed.
- **Interrupting running scenarios at the run deadline:** they would lose their cleanup or report it after the run ended. Cutting the test phase to the remaining time and then cleaning up keeps every report inside the run.
- **Defaulting the impact to `READ_ONLY`:** a forgotten declaration would run mutating steps in the background.

## Consequences and known problems

- A step that times out is interrupted, but a step that already started finishes (see ADR 17). Cleanup can therefore run while it is still in flight, and a late step can still create state, for example an account that is created right after cleanup looked for it. Cleanup only knows what was stored in the scope. Services should be bounded themselves.
- A step that blocks a thread forever keeps that thread, although its scenario times out and the run goes on. A sink that blocks forever holds a scenario until the run's hard limit; the run then reports that scenario as unfinished, and its real report follows when it finishes.
- Every step costs a hop to the async context and one timer tick. Steps that need the server thread must switch to it themselves with `Effect.sync`.
- When the effect runtime closes, for example when the plugin is disabled, cleanup steps that switch context fail with an interruption. The scenario is then reported as `CLEANUP_FAILED`, which is correct but may be noisy during shutdown.
- A scenario skipped because another run is evaluating its subject makes the reports of two concurrent runs differ. Idempotence holds for runs one after another.
- Durations, throwables and random values in messages differ between runs; `normalized()` only removes the first two.
- `Expect.present` and `Expect.absent` take `Optional` parameters, which the linter warns about. They are kept because service APIs return optionals.
- The module has no Paper code. The plugin still has to provide the sinks (console, administrators on join, command output), the requirements that need the server (online player), the configuration (on/off switch, delay, interval, run deadline, parallelism), and the port of the existing suites.
- The tests use JUnit 6, fake contexts from `effect` and an in-memory fake bank.
