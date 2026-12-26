# 22. The permission API of version 3

## Status

Accepted

## Context

Permissions, groups and chat were three services: `PermissionController`, `GroupController` and `ChatController`. That split comes from Vault. The plugins do not have it: LuckPerms and GroupManager each store permissions, groups, prefixes and suffixes of a player as one thing, and had to be adapted three times. A caller who wanted to put a player into a group and give the group a prefix needed two services, each with its own way to get, load and resolve a holder. Changes returned before they were saved, and failures to save were lost.

We looked for other permission plugins to support. Apart from LuckPerms and GroupManager, none we found is both maintained and used by a relevant number of servers.

## Decision

- **One service.** `PermissionController` has users and groups. Both are a `PermissionHolder`. `GroupController`, `GroupHolder`, `ChatController`, `ChatProfile`, `Display` and `MetadataHolder` are gone.
- **Users and groups are handles,** like accounts (see [ADR 20](0020-economy-api.md)). `getUser` and `getGroup` load nothing and always return one. Whether a group exists is told by `exists()`.
- **Everything that can require IO is an effect,** and a change completes once the provider saved it. It produces whether something changed, and fails if it could not be saved. GroupManager saves on its own schedule, so there a change completes once it applies.
- **Cached reads for chat formats.** `getCachedPrefix`, `getCachedSuffix` and `getCachedPermission` answer from memory or not at all.
- **The world is a scope,** selected with `in(world)`, instead of a second variant of every method. Without a world, single values are what applies to the holder right now, and lists contain what is set for every world.
- **A denied permission is not a missing one.** `checkPermission` returns a `TriState`, and `removePermission` is separate from `setPermission(permission, false)`.
- **Everything but permissions is a feature:** `Groups` and `GroupManagement` of the controller, `GroupMember` of users, `Inheritance` and `Weight` of groups, `Prefixes`, `PrefixPriorities` and `Metadata` of both. `FeatureHolder.require(Class)` returns a feature or throws, so callers that cannot do without it need no `Optional`.
- **A change that is not supported fails** with `UnsupportedOperationException` instead of returning `false`, which means that there was nothing to change. This is left for gaps within a feature, such as denying a permission on Vault.
- **Vault keeps its two services.** The bridges offer a controller as Vault permissions and, if its users have `Prefixes`, as Vault chat. In the other direction, `PermissionServiceWrapper` combines the permissions and the chat of the same plugin, which it looks up on each call, since a plugin can register them in any order. The chat of a plugin without permissions is combined with the best permissions on Vault, as a controller of its own.
- **GroupManager is registered with priority Normal** instead of Low. A Vault bridge gets one priority less than its controller, and with Low it would tie with SuperPerms, the fallback.

Removed because the plugins do not share it: display names. LuckPerms has them only for groups, GroupManager not at all, and the display name of a user was a meta value only ServiceIO knew. `%serviceio_displayname%` shows Bukkit's display name now. The typed getters for metadata are gone too, `map` does the same.

## Alternatives considered

- **Keeping three services with a common base:** keeps the three registrations, which can come from different plugins, and the question which one to ask.
- **Groups and prefixes in the core, with `supportsGroups()` and `supportsPrefixes()`:** shorter calls, but callers have to know that they must check first, and a flag can disagree with the implementation, which is why the economy has none.
- **Expiring permissions and other contexts than the world:** only LuckPerms has them. Use `unwrap(LuckPerms.class)`.

## Consequences and known problems

- Every implementation and caller of the three services has to change. Version 3 is unreleased, so it ships with the major version.
- With LuckPerms, reads include what is limited to this server or another static context, but changes apply without one. Removing a permission that is set for the server only does nothing.
- LuckPerms does not report the expiry of a node through this API, so a conversion makes temporary permissions and groups permanent.
- The API does not tell that a change is transient, as it is with SuperPerms.
- Vault cannot create groups, deny permissions, list the permissions of a group or change the primary group. Changes to a prefix on Vault are checked by reading it back, because Vault's setters return nothing; for a plugin that applies them later they report `false`.
- The setters of the Vault chat bridge do not wait for the change. A failure is logged.
- `%serviceio_group%` and `%serviceio_groups%`, and the prefix and suffix of a player who is not in memory, are loaded at most once per second and show the last known value until then.
