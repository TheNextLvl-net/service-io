# 24. Wrappers only fill gaps

## Status

Accepted

## Context

Plugins can register on several APIs at once: a controller, a hook for Vault and one for VaultUnlocked. Wrapping each of them into every other API offers the same plugin twice, and can hide what its controller is able to do behind a hook with one currency and `double` amounts.

## Decision

- **A plugin's own service always wins.** No wrapper is made for an API the plugin provides itself.
- **The controller is the best source.** If a plugin has a controller, VaultUnlocked asks it instead of the Vault hook. The hook only creates accounts there if the controller cannot, as with EssentialsX.
- **VaultUnlocked is translated to Vault as well**, through a controller. If a plugin offers both interfaces of VaultUnlocked for permissions or chat, the current one is used.
- **The listener plans all wrappers of a plugin** whenever one of its services changes, and only applies the differences. The order of registration does not matter, and unchanged wrappers stay registered.
- **`@DoNotWrap` means that a service does not put its plugin on another API.** Adapters keep it: PlayerPoints and others let admins turn their Vault hook off, and ServiceIO must not turn it on again. If the hook is there, the adapter still answers for VaultUnlocked.
- **A plugin that is being disabled gets no new wrappers.**
- **A service belongs to the plugin whose code it is.** RedisEconomy registers its Vault hook in the name of the plugin Vault, which is ServiceIO.

An annotation that names the APIs, such as `@DoNotWrap(VAULT)`, was rejected. Every author would have to get it right, and it would be wrong for plugins whose hook can be turned off.

## Consequences

- Group checks of LuckPerms through VaultUnlocked are slower than if VaultUnlocked asked its Vault hook (235 instead of 130 ns), because the controller answers them with an effect of several steps.
- Vault only sees the default currency of an economy that registers through VaultUnlocked, and waits for its answers ([ADR 5](0005-synchronous-bridge-resolution.md)).
- A plugin with a Vault and a VaultUnlocked hook, but without a controller, still gets a controller for each of them.
- The VaultUnlocked names of natively supported plugins changed, for example from `LuckPerms (Vault)` to `LuckPerms Wrapper`.
- The VaultUnlocked chat bridge of a plugin without permissions of its own keeps the permission service it was created with, for the deprecated permission methods of `Chat`.
- `jpm run integrity` tests natively supported economies only through their controller, not through their Vault hook.
