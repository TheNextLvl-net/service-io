# luckperms

## 3.0.0-rc.2

## 3.0.0-rc.1

## 3.0.0-rc.0

### Patch Changes

- Fix problems found by testing on Folia and by converting real data
  
  - Citizens works on Folia, except for hiding NPCs from players, which Citizens itself does not support there
  - NPCs of Citizens have the right type before their chunk is loaded
  - Permissions that other plugins only give a player while they are online are no longer among the player's own ones in LuckPerms, so `/service convert permissions` does not copy them
  - `/service convert` lists the available names if one is unknown
- Leave out temporary permissions, groups and prefixes of LuckPerms and GroupManager when converting, with a warning, instead of making them permanent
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
