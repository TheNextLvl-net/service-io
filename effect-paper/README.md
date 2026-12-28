# Effects on Paper and Folia

`PaperEffects` runs the effects of [effect4j](https://github.com/NonSwag/effect4j) on Paper and Folia. Its README explains effects themselves; this one only covers what is specific to Minecraft servers.

## Setup

Install the runtime when the plugin is enabled and uninstall it when it is disabled, as `ServicePlugin` does:

```java
PaperEffects.install(this);   // onEnable
PaperEffects.uninstall();     // onDisable: pending effects fail with an interruption
```

Failures nobody looks at are logged to the plugin's `ComponentLogger`.

## Contexts

| Context                                                          | Where a step runs                                                                  |
| ---------------------------------------------------------------- | ---------------------------------------------------------------------------------- |
| `Effect.sync`, `PaperEffects.global()`                           | The server thread on Paper, the global region on Folia                             |
| `Effect.async`, `PaperEffects.async()`                           | The async scheduler of the plugin                                                  |
| `PaperEffects.region(location)`, `region(world, chunkX, chunkZ)` | The thread that owns the region                                                    |
| `PaperEffects.entity(entity)`                                    | The thread that owns the entity, which the scheduler follows from region to region |

`Effect.sync(action)` replaces `Bukkit.getScheduler().runTask(plugin, runnable)`.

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

If the player leaves before the second step is scheduled or runs, the effect fails with `EntityRemovedException` instead of silently dropping the step, and `fork()` logs it. A step that needs no thread switch runs without that check, see [ADR 11](../docs/adr/0011-effects.md).

**Block at a legacy boundary.** Synchronous APIs such as Vault cannot return an effect:

```java
public double getBalance(OfflinePlayer player) {
    try {
        return loadBalance(player).await(Duration.ofSeconds(3));
    } catch (EffectException e) {
        logger.warn("Could not load the balance of {}", player.getName(), e);
        return 0;
    }
}
```

Called on the server thread for an effect that needs the server thread, `await` runs those steps itself instead of deadlocking.
