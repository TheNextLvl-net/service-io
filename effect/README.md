# Effects

`Effect<T>` describes work that produces a `T` or fails. It replaces `CompletableFuture` in ServiceIO: it handles errors in one place, says on which thread each step runs, and never loses a failure silently. The design and its trade-offs are in [ADR 11](../docs/adr/0011-effects.md).

## Three things to know

1. **An effect is a recipe, not a running task.** Building one runs nothing; run it with `runAsync()`, `fork()`, `await(timeout)` or `toFuture()`. Every run runs it again. An effect you build and drop never runs; IntelliJ warns about this ("result of method call ignored"), because every builder method is marked `@Contract(pure = true)`.
2. **Every step runs in a context.** `Effect.sync` runs on the server thread (the global region on Folia), `Effect.async` on a worker, `Effect.on(context, …)` anywhere else, such as `PaperEffects.entity(player)`. A step without a context runs where the previous step ended. Switching to the context you are already in costs nothing.
3. **Failures flow down the chain** until something handles them. Unhandled failures of effects nobody looks at are logged.

## Cheat sheet

| `CompletableFuture`                           | `Effect`                                        |
| --------------------------------------------- | ----------------------------------------------- |
| `completedFuture(v)`                          | `Effect.succeed(v)`                             |
| `failedFuture(e)`                             | `Effect.fail(e)`                                |
| `supplyAsync(supplier)`                       | `Effect.async(callable)`                        |
| `Bukkit.getScheduler().runTask(plugin, r)`    | `Effect.sync(action)`                           |
| `thenApply(f)`                                | `map(f)`                                        |
| `thenApplyAsync(f)` / back to the main thread | `thenAsync(f)` / `thenSync(f)`                  |
| `thenCompose(f)`                              | `flatMap(f)`                                    |
| `thenAccept(c)` (keeping the value)           | `tap(c)`                                        |
| `exceptionally(f)`                            | `recover(f)` or `recover(IOException.class, f)` |
| `exceptionallyCompose(f)`                     | `catchAll(f)` or `orElse(other)`                |
| `orTimeout(…)`                                | `timeout(Duration)`                             |
| `whenComplete(…)` for cleanup                 | `ensuring(action)`                              |
| `allOf(…)` + `join()` each                    | `Effect.all(…)`, `zip(other, f)`                |
| `thenCombine(other, f)`                       | `zip(other, f)`                                 |
| `join()` / `get(timeout)`                     | `await(Duration)`                               |
| `cancel(…)`                                   | `runAsync().cancel()`                           |
| a future from another plugin                  | `Effect.fromFuture(() -> api.load(id))`         |
| `new CompletableFuture<>()` completed later   | `Effect.callback(resume -> …)`                  |
| an API that wants a future                    | `effect.toFuture()`                             |

## Common patterns

**Load something asynchronously, then touch an entity on its own thread.**

```java
Effect.async(() -> database.loadProfile(player.getUniqueId()))
        .thenOn(PaperEffects.entity(player), profile -> {
            player.displayName(profile.name());
            return profile;
        })
        .fork();
```

If the player leaves before the second step runs, the effect fails with `EntityRemovedException` instead of silently dropping the step, and `fork()` logs it.

**Bound the time something may take.**

```java
Effect.fromFuture(() -> economy.loadAccount(uuid))
        .timeout(Duration.ofSeconds(5))
        .recover(TimeoutException.class, e -> Optional.empty())
```

Once the timeout fires, nothing after it runs, not even the rest of the timed-out effect.

**Recover from expected problems, retry flaky ones.**

```java
Effect.async(() -> http.fetch(url))
        .retry(3, Duration.ofSeconds(1))
        .recover(IOException.class, e -> cachedValue)
        .tapError(e -> logger.warn("Could not refresh", e))
```

Checked exceptions thrown inside `Effect.of`, `sync` and `async` are failures; unchecked ones are defects (bugs). Both can be recovered; interruptions cannot.

**Clean up no matter what.**

```java
Effect.async(() -> openConnection())
        .flatMap(connection -> Effect.async(() -> connection.query(sql))
                .ensuring(connection::close))
```

**Block at a legacy boundary.** Synchronous APIs such as Vault cannot return an effect:

```java
public double getBalance(OfflinePlayer player) {
    try {
        return loadBalance(player).await(Duration.ofSeconds(5));
    } catch (EffectException e) {
        logger.warn("Could not load the balance of {}", player.getName(), e);
        return 0;
    }
}
```

`await` never waits longer than its limit, restores the interrupt flag and cancels the effect when it gives up. Called on the server thread for an effect that needs the server thread, it runs those steps itself instead of deadlocking.

**Wait for a callback.** APIs that report through a callback, or anything else that is not an effect:

```java
Effect.<Path>callback(resume -> {
    var task = exporter.start(path -> resume.accept(Exit.success(path)),
            error -> resume.accept(Exit.failure(Cause.failure(error))));
    return task::cancel; // runs if the effect is interrupted while it waits
})
```

**Keep a separate run from interrupting you.** `exit()` turns failures into values, but an interruption stays an interruption. To wait for a run you started yourself and get every outcome, including its interruption, as a value, use its handle:

```java
Handle<Report> handle = scan.runAsync();
handle.exit().map(exit -> exit.isSuccess() ? exit.getOrThrow() : Report.unfinished())
```

**Wait for something that does not call back.**

```java
Effect.async(() -> api.isSaved(id))
        .repeatUntil(saved -> saved, Duration.ofMillis(50))
        .timeout(Duration.ofSeconds(10))
```

**Run changes of the same thing one after another.** `KeyedLock` replaces locks around code that reads, changes and writes back. It does not block a thread and may be held across steps:

```java
locks.run(uuid, Effect.async(() -> load(uuid)).thenAsync(points -> save(uuid, points + 1)))
```

**Run things in parallel.**

```java
Effect.all(Effect.async(() -> loadA()), Effect.async(() -> loadB()))
        .thenSync(results -> apply(results.get(0), results.get(1)))
```

## Running

| Method            | Use it when                                                                                           |
| ----------------- | ----------------------------------------------------------------------------------------------------- |
| `fork()`          | nobody needs the result; failures are always logged                                                   |
| `runAsync()`      | you keep the `Handle` to await, cancel, convert or `onExit` it; dropping it unobserved logs a failure |
| `await(Duration)` | a synchronous caller needs the value now                                                              |
| `toFuture()`      | another API expects a `CompletableFuture`                                                             |
| `exit()`          | you want the outcome as an `Exit` value instead of an exception                                       |

## Setup

Install the Paper runtime when the plugin is enabled and uninstall it when it is disabled, as `ServicePlugin` does:

```java
PaperEffects.install(this);   // onEnable
PaperEffects.uninstall();     // onDisable: pending effects fail with an interruption
```

Tests install their own runtime with fake contexts:

```java
var runtime = EffectRuntime.builder()
        .sync(Context.of("sync", Executors.newSingleThreadExecutor()))
        .reporter(reports::add)
        .build()
        .install();
// ...
runtime.close();
```
