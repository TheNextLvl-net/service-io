---
"plugin": major
"api": major
---

Make the character API small enough for every plugin to support it

- Characters have the ID of the plugin (`getId`, `getCharacter(id)`) and always a location
- Changes are effects that can be run from any thread and tell whether something changed; nothing waits for FancyNpcs anymore
- `setSpawned` replaces spawning, despawning and respawning, and `canCreate` tells which types a plugin has
- Saving, viewers, view permissions, view distance, skins, equipment, glowing, looking at players, size, collision, tab list, invulnerability and click actions are features; `require` returns a feature or throws
- `PlayerInteractCharacterEvent` has a `ClickType`, which holograms use as well
- `Persistence`, `Viewers` and `ViewPermission` moved to `net.thenextlvl.service.feature`, `ClickAction` and `ClickType` to `net.thenextlvl.service.action`
- Added support for NPC-Plugin, ZNPCsPlus and CustomNPCs
- Conversions of characters include skins, equipment, glowing, size, view permissions and click actions, and find characters that were already converted
- Changing the damage in `CharacterDamageEvent` changes it for Citizens
- Characters that are created while FancyNpcs still loads its own are no longer lost
- Removed the package `capability`, trackers and everything only one plugin has; use `unwrap` for that, also to get the entity
