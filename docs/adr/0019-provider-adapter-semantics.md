# 19. Provider adapter semantics found by the integrity check

## Status

Accepted

## Context

`jpm run integrity` starts a real Paper server with the natively supported plugins and with economies on Vault and VaultUnlocked, and runs `service test` on it. Its first runs found failures in ServiceIO's adapters, not in the plugins. Several fixes had to settle what a ServiceIO call means for a plugin whose model differs from ServiceIO's.

## Decision

- **A plugin that disables itself while enabling is not hooked.** `PluginEnableEvent` fires even when the plugin turned itself off in `onEnable`, for example DecentHolograms on a server version it does not support. ServiceIO checks `isEnabled()` and logs a warning instead of registering a controller whose classes fail on first use.
- **GroupManager: no world means GroupManager's global groups.** `createGroup(name)`, `getGroup(name)`, `loadGroup(name)` and `deleteGroup(name)` act on the global groups, and so do the `World` overloads when the world is `null`. `getGroups()` lists the global groups and the groups of every world. Global groups have no world data, so they report no world and check permissions through `GlobalGroups`. Before, `createGroup(name)` created a global group that `getGroups()` did not list and `loadGroup(name)` did not find.
- **LuckPerms: one value per key and context.** Setting an info node, a weight or a display name replaces the values the holder has for that key in the controller's context, instead of adding one more. Removing an info node matches the meta key, not the node key (`meta.<key>.<value>`), and reports whether something was removed. Clearing a display name now saves the group and only clears the controller's context.
- **VaultUnlocked accounts get a valid name for nameless players.** VaultUnlocked's `createAccount` takes an account name. A player whose name the server does not know gets the first 16 hexadecimal characters of their UUID, which fits Minecraft's name limit that economies such as OpenEco enforce. When an economy refuses an account, the error says whether the account already exists or the economy refused it.
- **VaultUnlocked default currency is read on each call.** Providers may register their service before they load their configuration, and the default currency can change when they reload. Reading it in the wrapper's constructor failed for iConomyRevamped.
- **Wrapped providers are named after their API.** A provider wrapped from Vault is called "`<name>` (Vault)", one wrapped from VaultUnlocked "`<name>` (VaultUnlocked)". A plugin that registers on both APIs therefore gets two distinct names in reports instead of "`<name>` Wrapper" twice. The wrappers that expose ServiceIO to Vault keep their names.
- **FancyHolograms 3 uses only API that every 3.0.0 snapshot has.** ServiceIO compiles against 3.0.0-SNAPSHOT.4, but servers run later snapshots, which removed `showHologramTo`, `hideHologramFrom` and `shouldSeeHologram` from the controller. The adapter uses the hologram's `spawnTo` and `despawnFrom`, and `canSee` repeats FancyHolograms' own rule: the visibility setting allows the player, and the player is in the hologram's world within its visibility distance.
- **FancyNpcs: spawned means the NPC's `spawnEntity` flag.** A created character is not spawned until `spawn` is called. `spawn`, `despawn` and `respawn` return `false` when there is nothing to do.
- **SuperPerms changes permissions transiently.** ServiceIO's fallback permission provider sets and removes permissions in a `PermissionAttachment` that ServiceIO owns, through its own API and through Vault's and VaultUnlocked's `playerAdd` and `playerRemove`. The attachment is found again through the player's effective permissions, so ServiceIO keeps no state, and it is removed when it has no permissions left. Changes only apply to online players and last until they leave; groups stay unsupported.
- **Citizens: an NPC without a `SHOULD_SAVE` value is persistent,** which is what Citizens does with it.
- **Character display range is stored on the NPC.** FancyNpcs keeps it in the NPC's visibility distance, where a negative value means the configured default; Citizens keeps it in the `PlayerFilter` trait, which `setDisplayRange` adds when the NPC has none. Before, FancyNpcs ignored the call and Citizens ignored it for NPCs without the trait.
- **Citizens: viewers are the players of a `PlayerFilter` in allowlist mode.** A filter in denylist mode, Citizens' default, lists players the NPC is hidden from, so adding a viewer there would hide the NPC from them. The viewer methods ignore such a filter: `addViewer` and `removeViewer` return `false`, and there are no viewers. Citizens creates the filter's player set on the first `addPlayer`; until then it counts as empty.
- **GroupManager: removing a permission removes both forms.** GroupManager stores a denied permission as `-<permission>`. `removePermission` removes the granted and the denied form, so a permission set to `false` can be removed.

## Consequences and known problems

- The integrity check only covers what runs without a player and without `--mutating`. Permission and chat behaviour, and the viewer methods with an online player, are still untested.
- The FancyHolograms 3 visibility rule is a copy and drifts if FancyHolograms changes its own. Its `isViewer` reflects visibility, not whether the hologram was spawned for the player, so `removeViewer` does not change `isViewer` for a player who can see the hologram.
- Two nameless players whose UUIDs share the first 16 hexadecimal digits would get the same account name. With random UUIDs that is practically impossible; with hand-made UUIDs it is not.
- GroupManager users who called `getGroup(name, null)` or `loadGroup(name)` for a group of the default world now get the global group of that name, or none.
- Setting a FancyNpcs character's display range to the configured default pins that value on the NPC; it no longer follows the configuration.
- The hologram scenarios only add lines to providers with the `TEXT_LINES` and `MULTILINE` capabilities, so single-line providers such as FancyHolograms have no line checks.
- SuperPerms changes are lost when the player leaves or the server stops, and offline players cannot be changed. Callers that expect a lasting change get `true` all the same; nothing in the API tells them the change is transient. Bukkit's permission attachments are not thread-safe, and ServiceIO changes them on the calling thread.
- The VaultUnlocked default currency is looked up on every call, which costs a call into the provider each time.
- Holograms 1.5.5 and other plugins built against ServiceIO 2 implement methods that returned `CompletableFuture`, which ServiceIO 3 no longer calls (see [ADR 17](0017-effects.md)). They fail with `AbstractMethodError` until they are rebuilt.
