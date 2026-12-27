# 18. Diagnostics as scenarios with deadlines

## Status

Accepted. The scenarios are a plugin of their own and only run on request since [ADR 28](0028-separate-diagnostics.md), which replaces what this decision says about background runs, schedules, settings and the integration into ServiceIO.

## Context

`/service test <service>` ran test suites written against `CommandSourceStack` and `CompletableFuture` (see [ADR 6](0006-economy-diagnostics.md)):

- They were tied to a command sender and could not run unattended.
- They got a per-step timeout of 30 seconds afterwards.
- Some steps changed real data.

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

- **Every step starts on a fresh async task.** `Effect.timeout` runs its effect on the calling thread until the first wait. A step that blocked without switching context would therefore delay its own timeout until it returned. So each step and each requirement first switches to the async context through a context that is never the current one, which always starts a new task, and the timeout can then fire on time. The previous hop, a zero-length sleep, continued on the same thread whenever the timer delivered it before the wait was registered, which a busy single-CPU machine did every time.
- **Cleanup always runs and is reported on its own.** The cleanup phase is attached with `ensuring`, so it runs uninterruptibly after success, failure, timeout and cancellation. Every cleanup step runs, even after an earlier one failed. `cleanup(name, key, action)` is skipped when the key was never stored. A failed, timed-out or unfinished cleanup gives the scenario the status `CLEANUP_FAILED`, which outranks every other status. Its message keeps the test failure, if there was one, and adds "state may have been left behind".
- **Impact makes background runs safe.**
  - `READ_ONLY` scenarios only read.
  - `SELF_CLEANING` scenarios create disposable state and must declare a cleanup step; `build()` refuses them otherwise.
  - `MUTATING` scenarios only run when the run's `maxImpact` allows them.

  The impact must be declared; no default could be both safe and unsurprising. `RunOptions.defaults()` allows `SELF_CLEANING`, and `schedule` caps every run at `SELF_CLEANING` whatever its options say. Mutating scenarios that a run selects but does not allow are reported as `SKIPPED` with the reason.

- **Mutating scenarios run one at a time.** Subjects run in parallel, but different subjects can share real state: LuckPerms and LuckPerms wrapped from Vault change the same player, and so does SuperPerms. Mutating scenarios are therefore taken out of the parallel phase and run afterwards, one after another across all subjects. Read-only and self-cleaning scenarios still run in parallel, so background runs are not slower.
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
- **Optional steps.** `.onlyIf(condition, reason)` applies to the step added last, like `.within(...)`. The condition is evaluated when it is the step's turn, on the step's worker task and within its deadline. If it does not hold, the step is `SKIPPED` with the reason and the scenario goes on; a condition that throws fails the step. The ported suites use it for capabilities and for metadata, which only some providers support, so a scenario reports what it could not check instead of failing or hiding it.
- **The waits are effects.** A worker waits for its scenario with `Effect.callback`, which the scenario's completion resumes, and cancelling the worker cancels the scenario through the returned action (see [ADR 17](0017-effects.md)). `Diagnostics.running()` lists the scenarios that are running, and `awaitIdle(timeout)` blocks until they have finished, running server-thread steps itself when called on the server thread.

### ServiceIO integration

- **Part of the public API.** `api` requires `net.thenextlvl.diagnostics` transitively, and the module is published as `net.thenextlvl.services:diagnostics`. ServiceIO registers its `Diagnostics` instance in Bukkit's services manager; other plugins load it with `getServicesManager().load(Diagnostics.class)` and register scenarios of their own, which then run in the background and with `/service test` like the built-in ones. There is no static accessor: ServiceIO's API has none for its services either, and the services manager already handles load order and disabling.
- **One subject per provider.** Every registered provider of a service with built-in scenarios gets them under the subject `"<service>: <provider name>"`, for example `economy: Vault`. Providers are tracked by identity; a second provider with the same name gets `#2`. The scenarios are registered when the provider is registered, and their subject is unregistered with it. Building a scenario does not call the provider; everything runs in steps.
- **Ported suites.** Economy, bank, permission, character and hologram each have a read-only scenario, a self-cleaning lifecycle on disposable state with random names or UUIDs (accounts, banks, groups, characters and holograms at the bottom of the first world, below its spawn point), and, where the old suites changed real players, a mutating scenario. Mutating are the prefix, metadata and permission changes of an online player, whose prefix is only changed if they have none, the group membership of an online player, a character spawned next to a player, a hologram shown to a player, and the economy lifecycle on Vault economies ([ADR 6](0006-economy-diagnostics.md)). Mutating scenarios check that the test permission or info node is unused before they touch it, and restore what they changed in their cleanup. Player-dependent scenarios require an online player: the player who ran `/service test` while that run lasts, otherwise the first online player by name, otherwise they are skipped.
- **Background runs.** The read-only and self-cleaning scenarios run 30 seconds after ServiceIO is enabled and then 30 minutes after each run ended, at most 4 at once and 5 minutes per run. ServiceIO has no configuration file, so the switch and these values are system properties (`-Dserviceio.diagnostics.enabled`, `.delay`, `.interval`, `.deadline`, `.parallelism`); an invalid value is logged and replaced by the default.
- **Reports.** Problems are logged as warnings with every step and note, other reports at debug level. A run summary is a warning if the run found problems, info for the first healthy run and debug afterwards. Players with `service.diagnostics.notify` (default op) see the latest problem of each still registered scenario when they join, up to five, with a hint to run `/service test`; skipped reports do not replace an earlier problem.
- **`/service test`** (permission `service.test`, default op) runs every scenario, `/service test <service> [provider]` the scenarios of the default or a named provider, and `/service test subject <subject>` those of any subject, including other plugins'. The sender sees one line per scenario, the steps that went wrong, and a summary. Mutating scenarios only run with a trailing `--mutating`, after a warning that says what they change; without it the summary says how many were skipped. Messages are in the English and German bundles; worlds are shown by their key ([ADR 1](0001-legacy-world-identification.md)).
- **Shutdown.** Disabling ServiceIO cancels the background schedule and the runs started with `/service test`, then waits up to 3 seconds with `awaitIdle` on the server thread so that cleanup can finish, and only then uninstalls the effect runtime. A scenario still running after the grace period is logged as a warning naming it, since its cleanup may not have run ([ADR 15](0015-reporting-problems.md)). Paper refuses tasks from a disabled plugin, so during the grace period `PaperEffects` runs async steps on virtual threads, and server-thread steps of an awaited scenario run on the waiting server thread.

## Alternatives considered

- **Mutable builders:** rejected so that builders can be shared as templates and the `@Contract(pure = true)` annotations are true.
- **Running cleanup as a separate step after the test phase:** a cancelled run would skip it. `ensuring` keeps it uninterruptible.
- **Waiting for a scenario with `Handle.join()`:** an interruption inside the scenario, such as a provider's cancelled future, would propagate to the worker and, through `Effect.all`, cancel every other subject. The worker waits with `Effect.callback` on the scenario's completion instead. The first version completed a private `CompletableFuture` by hand, because the effect module had no way to wait on a callback; `Effect.callback` and `Handle.exit()` replaced it.
- **A static `ServiceIO.diagnostics()` accessor:** it would only work while ServiceIO is enabled, would differ from how every other ServiceIO service is found, and would hide the dependency on load order.
- **A configuration file:** ServiceIO has none, and one setting group did not justify introducing it. System properties keep the defaults safe and can be replaced by a file later without changing behaviour.
- **Steps that skip themselves by succeeding early:** the report would say `PASSED` for a check that never ran. `onlyIf` reports it as `SKIPPED` with the reason.
- **Running each player's mutating scenarios in the background against a random online player:** it would change real players' data unasked. They only run on request.
- **Interrupting running scenarios at the run deadline:** they would lose their cleanup or report it after the run ended. Cutting the test phase to the remaining time and then cleaning up keeps every report inside the run.
- **Defaulting the impact to `READ_ONLY`:** a forgotten declaration would run mutating steps in the background.

## Consequences and known problems

- A step that times out is interrupted, but a step that already started finishes (see ADR 17). Cleanup can therefore run while it is still in flight, and a late step can still create state, for example an account that is created right after cleanup looked for it. Cleanup only knows what was stored in the scope. Services should be bounded themselves.
- A step that blocks a thread forever keeps that thread, although its scenario times out and the run goes on. A sink that blocks forever holds a scenario until the run's hard limit; the run then reports that scenario as unfinished, and its real report follows when it finishes.
- Every step costs a hop to the async context and one timer tick. Steps that need the server thread must switch to it themselves with `Effect.sync`.
- Cleanup gets at most 3 seconds when ServiceIO is disabled. A cleanup that needs longer gets the time the runtime waits for finalizers when it closes ([ADR 17](0017-effects.md)). If it does not finish by then, it fails, and the scenario is logged as possibly having left state behind. Region and entity steps cannot run at all during shutdown, because their schedulers refuse a disabled plugin and only the global region is awaited inline.
- A scenario skipped because another run is evaluating its subject makes the reports of two concurrent runs differ. Idempotence holds for runs one after another.
- Durations, throwables and random values in messages differ between runs; `normalized()` only removes the first two.
- `Expect.present` and `Expect.absent` take `Optional` parameters, which the linter warns about. They are kept because service APIs return optionals.
- The module has no Paper code; the plugin provides the sinks, the online-player requirement, the configuration and the ported scenarios.
- Background runs create and delete disposable accounts, banks, groups, characters and holograms every 30 minutes, which shows up in providers' logs and, for providers that keep history, in their data. Characters and holograms are created below the first world's spawn point at minimum height, where they are not expected to be seen but are not guaranteed to be invisible.
- Player-dependent scenarios cannot run on an empty server and are skipped there. A mutating scenario that fails to restore a player's prefix, permission, group or info node reports `CLEANUP_FAILED`, but the change remains until someone fixes it.
- Step messages and notes are English, whatever the sender's locale; only the frame of the command output is translated.
- The tests use JUnit 6, fake contexts from `effect` and an in-memory fake bank.
