# 24. The character API of version 3

## Status

Accepted

## Context

The character API described what Citizens can do. `Character` had an optional location and world, five ways to spawn and despawn, viewers by UUID, trackers and a display range, and `CharacterController` had one lookup for each kind of argument. Plugins without entities answered a part of it with `false`, empty values or capabilities. Callers had to be on the right thread, and FancyNpcs could only answer some calls by blocking that thread.

We compared the NPC plugins that have an API and are free:

| Plugin     | Entity | Saved   | Viewers | View permission | View distance | Skin, equipment, glow, look, scale | Collision, tab list | Invulnerable | Click actions  |
| ---------- | ------ | ------- | ------- | --------------- | ------------- | ---------------------------------- | ------------------- | ------------ | -------------- |
| Characters | yes    | per NPC | yes     | yes             | yes           | yes                                | yes                 | yes          | yes            |
| Citizens   | yes    | per NPC | yes     |                 | yes           | yes                                | yes                 | yes          | cannot be read |
| CustomNPCs | yes    | per NPC |         |                 |               | skin and equipment                 |                     |              | not in the API |
| FancyNpcs  |        | per NPC | yes     | fixed           | yes           | yes                                | yes                 |              | yes            |
| NPC-Plugin |        | per NPC | yes     |                 |               | yes                                | yes                 |              | not in the API |
| ZNPCsPlus  |        | per NPC |         | yes             | yes           | yes, depending on the type         |                     |              | cannot be read |

## Decision

- **A character is what every plugin has:** an ID, a type, a display name, a location, whether it is spawned, and whether a player can see it. Everything else is a feature, as in [ADR 22](0022-permission-api.md) and [ADR 23](0023-hologram-api.md).
- **Characters are identified by the ID of the plugin,** a string. Names are not unique in Citizens and NPC-Plugin, and numbers are not unique between the registries of Citizens. The name is only an argument of `createCharacter`, because FancyNpcs and ZNPCsPlus need one.
- **A character always has a location,** also while it is not spawned. An NPC that never was anywhere, or whose world is not loaded, is left out of the lookups. That removes `Optional` from every use.
- **`setSpawned` is one switch** for spawning, despawning and respawning. A character of Citizens whose chunk is not loaded has no entity and still counts as spawned, because it comes back with the chunk.
- **The entity is native access,** `unwrap(Entity.class)`, because only Citizens, CustomNPCs and Characters have one. `getCharacter(Entity)` stays, since callers start from an event with an entity, and is empty elsewhere.
- **`canCreate` tells which types a plugin has,** and `createCharacter` fails for the others. Characters that look like players are the default.
- **Features depend on the character.** Only players have a skin and a place in the tab list, and only living entities equipment and a size. ZNPCsPlus tells which properties a type has.
- **`Persistence`, `Viewers`, `ViewPermission`, `ClickAction` and `ClickType` are shared with holograms** and moved to packages of their own. A caller that hides holograms and characters needs to learn that once.
- **Clicks are an event,** `PlayerInteractCharacterEvent`, and not a feature as for holograms: every plugin reports them. The event has a `ClickType`, which includes whether the player sneaks.
- **Changes are effects that switch threads themselves.** FancyNpcs changes run on its own thread, where it wants its spawn events, and nothing blocks anymore.
- **ServiceIO only wraps what a plugin has.** It does not make characters invulnerable, turn their heads or save them.
- **Capabilities are gone.** Characters were the last to use them, so the package `capability` is removed.

Removed because the plugins do not share it: trackers, attributes, health, navigation and lookups by world or player. Use `unwrap` for the NPC of the plugin.

We looked at Adyeshach as well. Its API is written in Kotlin on top of the TabooLib framework, and needs that at runtime.

## Alternatives considered

- **Keeping an optional location:** correct for Citizens NPCs that were never spawned, but every caller has to handle a case that is an NPC nobody can see.
- **One feature for the whole appearance,** like `Styling` for holograms: the plugins share the properties, but not for the same types, and entities have no common value to describe all of them.
- **Reading the commands of Citizens NPCs as click actions:** Citizens has no way to read them, and replacing what cannot be read would lose them.

## Consequences and known problems

- FancyNpcs loads its NPCs five seconds after the server started and forgets all others then. NPC-Plugin starts its API shortly after the server. `createCharacter` waits for both, and `getCharacters` is empty until then.
- A new Citizens NPC gets its entity a few ticks after it was created.
- Citizens NPCs fall if there is no ground below them, those without an entity do not. A conversion ignores the height when it looks for characters that are already there.
- Citizens and NPC-Plugin only remove a saved NPC from disk when it is deleted. `setPersistent(false)` fails with an `UnsupportedOperationException` for one that is saved, instead of pretending. FancyNpcs and ZNPCsPlus only remove it when it is unregistered, so the provider registers it again.
- Citizens does not save a player filter without players, and shows an NPC with such a filter to everyone. A hidden NPC therefore lists the player `00000000-0000-0000-0000-000000000000`, who does not exist. Setting whether an NPC is visible by default removes the players of its filter, since they mean the opposite afterwards.
- FancyNpcs keeps viewers in memory. After a restart, a hidden NPC is still hidden, but nobody is a viewer.
- FancyNpcs saves where a skin comes from and not the skin, so the provider passes the address of the textures. A range to look at players is rounded up to whole blocks. It does not tell whether a player sneaks when it runs actions, so `ClickActions` for sneaking players that differ from the others are refused.
- FancyNpcs plays sounds at their usual volume and pitch only, and cannot teleport a player who clicks.
- NPC-Plugin cannot move an NPC to another world, and shows an NPC that is not spawned to administrators.
- NPC-Plugin only has a build of its API on JitPack. JPM cannot build it from Git, because it needs Minecraft's own classes.
- ZNPCsPlus shows the text of a hologram as the name. The display name are its lines without items. Skins that it looks up for each player who sees the NPC are not returned.
- ZNPCsPlus 2.0.0 does not enable on Minecraft 26.4, and the tested snapshot of 2.1 neither on 26.4 nor on 26.3. It is therefore not part of the default profiles of the integrity check. It was tested with a snapshot and `--paper 26.1.2`, where the bot cannot join.
- Real clicks are not covered by the integrity check, only that ServiceIO listens to them.
- CustomNPCs writes its file on another thread and does not wait for the previous write. Two changes in a row can mix in the file, and it then loads no NPC at all. The provider saves one after the other, and a change completes when it is written. Commands of the plugin can still interfere.
- CustomNPCs reports clicks with an event the server finds no listeners for, so the provider adds its listener itself. Only right clicks on interactive NPCs are reported, and new characters are interactive. Administrators who sneak open the editor instead.
- CustomNPCs keeps skins differently in 1.8 and 1.9, so the provider reads the skin of the entity, which it gets by reflection.
- CustomNPCs shows changes only after the NPC is spawned again, which the provider does. It spawns all NPCs after a restart and cannot move one to another world. Its lines are one display name with line breaks.
- CustomNPCs is resolved from Modrinth, because JPM cannot build it from Git. 1.8.2 supports Minecraft up to 26.2 and 1.9.0-pre1 up to 26.3, so the integrity check covers it on Paper 26.3 without the bot.
