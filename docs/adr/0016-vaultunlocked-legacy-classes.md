# 16. Shipping the removed VaultUnlocked classes

## Status

Accepted

## Context

ServiceIO bundles VaultUnlockedAPI, so the classes it ships are the ones every other plugin links against at runtime.

VaultUnlockedAPI 2.21 is published as a minor update over 2.15 but removes two public classes:

- `net.milkbowl.vault2.chat.Chat`
- `net.milkbowl.vault2.permission.Permission`

They are replaced by the interfaces `ChatUnlocked` and `PermissionUnlocked`, a new design built on `Context`, `Subject` and `TriState` with synchronous and asynchronous variants. The replacements are not source or binary compatible with the removed classes. `Economy` only gains methods with default implementations.

VaultUnlocked 2.21.0 itself provides no compatibility for the removal. Its release jars contain neither class, and nothing in them maps references to the old classes onto the new interfaces. A plugin compiled against the removed classes fails on a server running VaultUnlocked 2.21.0.

Shipping 2.21 alone would make any plugin compiled against the old `vault2` chat or permission API fail with `NoClassDefFoundError`, and ServiceIO's own wrappers and the SuperPerms provider would no longer compile.

jpm resolves one version of a runtime dependency for the whole workspace, so 2.15 and 2.21 cannot both be depended on.

## Decision

ServiceIO depends on VaultUnlockedAPI 2.21 and keeps shipping the 2.15 `Chat` and `Permission` classes.

The two classes live unchanged in the workspace module `compat/vault-unlocked-legacy`, under their original package names, copied from the official 2.15 sources jar. VaultUnlockedAPI is LGPL-3.0, which permits this, and the module declares that license. The module is excluded from formatting so it stays identical to upstream.

`plugin` and `superperms` depend on the module. The existing wrappers, `ServiceListener` and `SuperPermsPermissionUnlocked` continue to target the old classes.

## Consequences

- Plugins built against VaultUnlockedAPI 2.15 or earlier keep working, as do plugins built against 2.21's additions to `Economy`.
- This goes beyond what VaultUnlocked offers: such plugins run on ServiceIO but not on VaultUnlocked 2.21.0. Upstream's behaviour is therefore no reason to drop the module.
- The bundle contains classes in `net.milkbowl.vault2.*` that upstream no longer provides. If a server also runs another plugin that ships VaultUnlockedAPI, which copy is loaded depends on class loading order, as it already does for the rest of the API.
- `ChatUnlocked` and `PermissionUnlocked` are not wrapped or provided yet. Plugins that look them up through the services manager find nothing until wrappers and a SuperPerms implementation are added.
- `AsyncEconomy` is not offered either. ServiceIO's VaultUnlocked economies do not tell that they support it, so plugins use the synchronous methods, which can wait for a database ([ADR 7](0007-synchronous-bridge-resolution.md)).
- The legacy module is maintained by hand. It can be removed once ServiceIO no longer needs to support plugins built against the removed classes, which would be a breaking change.
