# plugin

## 3.0.0-rc.2

### Minor Changes

- Support XConomy (XConomy Reload 2.26.7 or newer) natively, including its ranking, its transaction history and transfers that cannot lose money

### Patch Changes

- Report which plugins have no native support.
  This allows us to add native support to more plugins depending on the amount of people using them.
- Fix protection checks of PlotSquared failing for blocks that WorldEdit does not know, and sounds of DecentHolograms failing on Minecraft 1.21.4
- Fix cached balances, large amounts and rankings of openeco

  - The cached balance is empty for a currency of another economy that has the same id
  - Amounts that only become too large for openeco when they are rounded are formatted instead of throwing
  - Parts of the ranking deep down no longer load all accounts before them

## 3.0.0-rc.1

### Major Changes

- Effects moved to the library [effect4j](https://github.com/NonSwag/effect4j): import `dev.nonswag.effect` instead of `net.thenextlvl.effect`. `PaperEffects` stays in `effect-paper`

## 3.0.0-rc.0

### Major Changes

- Make the hologram API small enough for every plugin to support it
  
  - Lines are immutable values (`HologramLine.text`, `item`, `block`, `entity`) in a list that `editLines` and `setLines` change
  - Changes are effects that can be run from any thread and tell whether something changed
  - Saving, viewers, view permissions, pages and styles are features; `require` returns a feature or throws
  - Lines can have an offset, a style and a view permission of their own (`withOffset`, `withStyle`, `withViewPermission`), which GHolo supports and DecentHolograms except for the style
  - `HologramLine.paged` is a line that shows one page after the other, on plugins that have such lines; `canDisplay` tells whether they do
  - `Clickable` calls a handler when a player clicks a hologram (DecentHolograms, HologramLib, AdvancedDisplays), and `ClickActions` are saved along with it (DecentHolograms)
  - `PrivateHolograms` creates a hologram only certain players see (DecentHolograms, FancyHolograms, HologramLib, AdvancedDisplays)
  - Styles include text opacity, glow color, view distance, line width and the shadow on the ground
  - `HologramController.canDisplay` tells whether a plugin can show a list of lines
  - Added support for GHolo, HologramLib, AdvancedDisplays and Illusion
  - DecentHolograms supports view permissions, and players see holograms that are visible by default according to `canSee`
  - FancyHolograms 3 requires at least `3.0.0-SNAPSHOT.100`
  - FancyHolograms and DecentHolograms remove a hologram from disk when it is no longer persistent
  - Removed `HologramCapability`, `LineType`, renaming and everything only one plugin has; use `unwrap` for that
- Rework the economy and bank API and support more plugins directly
  
  - Balances and transactions are effects, amounts are `BigDecimal`, and a refused transaction tells the reason
  - Transfers between any two accounts and banks, with a refund if the target refuses
  - Optional abilities such as rankings, transaction histories and bank members are looked up with `getFeature`
  - Native support for EssentialsX, ExcellentEconomy, EzEconomy, openeco, PlayerPoints, RedisEconomy, TheNewEconomy, TotalEconomy, zEssentials, BankAccounts and MultiBank
  - The economies of EssentialsX and PlayerPoints are called `Essentials` and `PlayerPoints`, so `/service convert` needs no quotes for them
  - Removed balances per world and the creation of currencies, including the economy and bank placeholders with a world
  - `%serviceio_banks%` lists the banks of the player instead of every bank
- Add an API for protection plugins and one for block logs
  
  - `Protection` asks all installed protection plugins at once whether an entity can place, destroy, use, step on, shear, attack or knock back something, or enter and leave an area. It never sends messages to players
  - `ProtectionController` answers for one plugin; its areas with owners and members (`Areas`) and its rules for entering and leaving (`Movement`) are features
  - Support for WorldGuard, GriefPrevention, PlotSquared, Towny, RedProtect, SuperiorSkyblock2, Bolt, Skyllia, BentoBox, Residence, SimpleClaimSystem, LandClaimPlugin, Dominion, IridiumSkyblock, HuskClaims, HuskTowns and LWCX
  - Support for the spawn protection of the server (`spawn-protection` in the `server.properties`)
  - `BlockLogController` looks up who placed, destroyed, deposited or withdrew what; logging blocks (`Recording`) and items (`ContainerRecording`) and undoing changes (`Rollback`) are features
  - An `Actor` is a player or an entity with a UUID, a plugin, or a name for everything else, such as fire
  - Support for CoreProtect, Prism and Hawkeye
  - `/service info protections` and `/service info block-logs`
- Merge the permission, group and chat API into one `PermissionController`
  
  - `getUser` and `getGroup` return handles; reads and changes are effects, `getCachedPrefix` and others answer from memory
  - `in(world)` selects a world instead of a second variant of every method
  - Changes complete once they are saved, and fail if they cannot be saved
  - Groups, prefixes, metadata, inheritance and weights are features; `require` returns a feature or throws, `getFeature` returns an `Optional`
  - Removed `GroupController`, `ChatController` and display names; `%serviceio_displayname%` shows Bukkit's display name
  - `/service info` and `/service convert` have `permissions` instead of `chat` and `groups`
  - `/service convert permissions` converts groups, their inheritance, memberships, prefixes and suffixes, and what is set for single worlds
  - GroupManager is registered with priority Normal instead of Low
- Add an API for placeholders that works with PlaceholderAPI and MiniPlaceholders at once
  
  - An `Expansion` defines the placeholders of a plugin once and offers them in every placeholder plugin that is installed, for nobody in particular, a player or two players, and with arguments
  - `Placeholders.parse` replaces the placeholders of all placeholder plugins in a MiniMessage text. Tags in their values are not parsed
  - `Placeholders.resolver` returns the placeholders as tags for texts that something else parses, such as translations. Those of PlaceholderAPI are available as `<papi:player_name>`
  - The placeholders of ServiceIO are now available in MiniPlaceholders as well, such as `<serviceio_balance>` and `<serviceio_prefix>`, and `serviceio_version` is new
  - `%serviceio_displayname%` and the formatted balances keep their colors in PlaceholderAPI
  - `/service info placeholders`
- ServiceIO 3: async operations return effects, and adapters report what they changed
- Move `/service test` into a plugin of its own
  
  - ServiceIO-Diagnostics tests the installed providers with `/service-test`. Server owners do not need it, it is for authors of providers and for bug reports
  - ServiceIO itself has no `/service test` anymore, which makes it smaller
- Make the character API small enough for every plugin to support it
  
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

### Minor Changes

- Support the current VaultUnlocked API
  
  - `PermissionUnlocked` and `ChatUnlocked` are available for every permission plugin, and plugins that only offer those work with everything else
  - Economies support `AsyncEconomy`, so plugins can load balances and pay without waiting on the server thread
  - Transfers through VaultUnlocked use the transfer of the economy instead of a withdrawal and a deposit
  - Plugins that only register through VaultUnlocked are available to plugins that use Vault
- Only create wrappers for the APIs a plugin does not provide itself
  
  - An economy or permission plugin with a controller and its own Vault hook is no longer listed twice
  - Its VaultUnlocked wrapper asks the controller instead of the Vault hook, so all currencies are available and amounts are exact. This includes the plugins ServiceIO supports natively
  - The order in which a plugin registers its services does not matter, and wrappers come back if it removes its own hook
  - Vault hooks that a plugin registers in the name of Vault, as RedisEconomy does, are recognized as its own
  - Checking whether a LuckPerms user is in a group is faster
  - `@DoNotWrap` is only needed for controllers that should not be available through Vault at all
- Make the Vault wrappers fast
  
  - Permission, group, prefix and balance lookups through Vault and VaultUnlocked add a few nanoseconds instead of several hundred
  - Looking up LuckPerms users no longer slows down when many threads check permissions at the same time
  - Balances in memory are returned right away instead of being loaded on another thread
  - Vault answers for players without a known name
  - Awaiting an effect that does not wait for anything costs next to nothing

### Patch Changes

- Fix problems found by testing on Folia and by converting real data
  
  - Citizens works on Folia, except for hiding NPCs from players, which Citizens itself does not support there
  - NPCs of Citizens have the right type before their chunk is loaded
  - Permissions that other plugins only give a player while they are online are no longer among the player's own ones in LuckPerms, so `/service convert permissions` does not copy them
  - `/service convert` lists the available names if one is unknown
- Leave out temporary permissions, groups and prefixes of LuckPerms and GroupManager when converting, with a warning, instead of making them permanent
- Fix the compatibility mode, which disabled the support for all other plugins and logged a `NoClassDefFoundError` for each
- Calls through Vault wait at most 3 seconds for a slow plugin instead of 5
