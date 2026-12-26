---
"plugin": major
"api": major
---

Merge the permission, group and chat API into one `PermissionController`

- `getUser` and `getGroup` return handles; reads and changes are effects, `getCachedPrefix` and others answer from memory
- `in(world)` selects a world instead of a second variant of every method
- Changes complete once they are saved, and fail if they cannot be saved
- Groups, prefixes, metadata, inheritance and weights are features; `require` returns a feature or throws, `getFeature` returns an `Optional`
- Removed `GroupController`, `ChatController` and display names; `%serviceio_displayname%` shows Bukkit's display name
- `/service info`, `/service test` and `/service convert` have `permissions` or `permission` instead of `chat` and `groups` as well
- `/service convert permissions` converts groups, their inheritance, memberships, prefixes and suffixes, and what is set for single worlds
- GroupManager is registered with priority Normal instead of Low
