# 26. The block log API of version 3

## Status

Accepted

## Context

CoreProtect is often mentioned together with protection plugins, but it answers a different question: not who may change a block, but who did. Plugins that change blocks want their changes to show up there, and moderation tools want to read and undo them.

We looked for free and open source loggers with an API on Modrinth, Hangar, SpigotMC, CurseForge, BuiltByBit and voxel.shop:

| Plugin      | Lookup | Log blocks | Log items | Undo                          |
| ----------- | ------ | ---------- | --------- | ----------------------------- |
| CoreProtect | yes    | yes        |           | placed and destroyed blocks   |
| Prism       | yes    | yes        | yes       | the same, and withdrawn items |
| Hawkeye     | yes    | yes        | yes       | only as a command             |

Not supported:

- LogBlock and StellarProtect: their licenses do not allow commercial use, so they are not open source.
- xRewind: listed as open source, but its repository cannot be found.
- UniversalProtect, ServerProtect and HyperProtect: forks of CoreProtect or copies of its API.
- AuxProtect: its API is its database.
- BlockLedger, Tracel, PaperProtect, Chronos and other small ones: hardly used, so we did not examine them any further.

## Decision

- **A service of its own,** `BlockLogController`, and not a part of the protection API. No plugin of the comparison does both today, and one that does can register both.
- **Four actions:** place, destroy, deposit and withdraw. Every plugin has them, and they are what other plugins cause. Chat, sessions, commands and kills differ too much.
- **One `LogQuery` for lookups and rollbacks,** with an area, an age, a player and actions. A query needs an area or a player, so nobody looks up or undoes a whole server by accident.
- **An area is a square column over the whole height of the world,** because that is how CoreProtect looks at a radius.
- **An `Actor` is identified by what it is:** a `PlayerActor` and an `EntityActor` by their UUID and a `PluginActor` by its plugin. Names change and are not unique, and a logger that stores UUIDs should not need them. An `EntityActor` also has a type, because the entity is often gone when somebody looks.
- **`NamedActor` is for what has no identity,** such as fire and water, and for loggers that do not store one. All three only store the type of an entity, and CoreProtect returns the names of players. Providers turn a name into a player or a plugin if the server knows it.
- **`Recording`, `ContainerRecording` and `Rollback` are features.** Items are separate from blocks because CoreProtect only logs whole containers for other plugins, and not a single item. Its development version has a method for that, so it can become a feature of CoreProtect with the next release.
- **`Rollback.getActions` tells what can be undone.** Other actions of a query are left out.
- **Lookups and rollbacks are effects,** because all of them read a database. Logging returns immediately and is written later.

## Alternatives considered

- **Offset and pages:** every plugin counts its entries differently once two kinds are merged. A limit and an age are enough to go on.
- **Emulating rollbacks for Hawkeye** by placing the old blocks: ServiceIO would need its own rules for containers, signs and physics, and Hawkeye would not know that the entries were undone.

## Consequences and known problems

- A new entry can take seconds until it is found. CoreProtect needed four in our tests.
- CoreProtect logs a replaced block as destroyed, right before the placed one, and the provider does the same. A rollback of only `PLACE` leaves air there; ask for `DESTROY` as well.
- CoreProtect applies a rollback with a location but without a radius to the whole world, so the provider refuses a radius of zero.
- Prism replaces blocks that it must not place, such as bedrock, with air and counts them as partial. They are part of the number of changes.
- CoreProtect, Prism and Hawkeye need the name of a player to log or look up something. The provider takes it from the server, and refuses players that never joined.
- An `EntityActor` that is logged comes back as a `NamedActor` with its type.
- A plugin that is not installed anymore, or a player whose name changed and is not in the cache of the server, is a `NamedActor` too.
- Entries of blocks and items that no longer exist in this version of Minecraft are left out.
- CoreProtect 25.0 does not start on Minecraft 26.4. The integrity check uses Paper 26.3 for block logs, without a player.
- Prism needs the plugin NBTAPI.
- The diagnostics leave a few entries behind, since no plugin can delete them. They only run with `--mutating`.
