# 30. Wrappers only fill gaps

## Status

Accepted. Replaces how [ADR 12](0012-wrapper-lifecycle.md) decides which wrappers exist.

## Context

`ServiceListener` made the same wrappers for every service, whatever else its plugin had registered. A plugin with a controller and a Vault hook of its own was available through Vault twice, and its hook was wrapped back into a second controller. `@DoNotWrap` on the controller avoided the first, but also turned off VaultUnlocked. That was then made from the Vault hook, with one currency and `double` amounts, although the controller could do more. Nearly all economy adapters were affected.

## Decision

- **A plugin's own service always wins.** No wrapper is made for an API the plugin provides itself.
- **The controller is the best source.** If a plugin has a controller, VaultUnlocked asks it instead of the Vault hook. The hook only creates accounts there if the controller cannot, as with EssentialsX.
- **The listener plans all wrappers of a plugin** whenever one of its services changes, and only applies the differences. The order of registration does not matter, and unchanged wrappers stay registered.
- **`@DoNotWrap` means that a service does not put its plugin on another API.** Adapters keep it: PlayerPoints and others let admins turn their Vault hook off, and ServiceIO must not turn it on again. If the hook is there, the adapter still answers for VaultUnlocked.
- **A plugin that is being disabled gets no new wrappers.**
- **A service belongs to the plugin whose code it is.** RedisEconomy registers its Vault hook in the name of the plugin Vault, which is ServiceIO. It was therefore not recognized as RedisEconomy's own, and its adapter ranked last.

An annotation that names the APIs, such as `@DoNotWrap(VAULT)`, was rejected. Every author would have to get it right, and it would be wrong for plugins whose hook can be turned off.

## Consequences

- Permission checks of LuckPerms and balances of EssentialsX through VaultUnlocked got faster (133 to 98 ns and 175 to 124 ns). Group checks of LuckPerms got slower (130 to 235 ns), because the controller answers them with an effect of several steps. The adapter reads the inherited groups from the resolved permissions, since collecting them took 640 ns.
- Plugins find one controller per plugin instead of `Essentials` and `EssentialsX Economy (Vault)`.
- A plugin with a Vault and a VaultUnlocked hook, but without a controller, still gets a controller for each of them.
- The VaultUnlocked names of natively supported plugins changed, for example from `LuckPerms (Vault)` to `LuckPerms Wrapper`.
- `jpm run integrity` tests natively supported economies only through their controller, no longer through their Vault hook as well.
