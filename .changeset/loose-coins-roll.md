---
"plugin": minor
"api": patch
"luckperms": patch
---

Only create wrappers for the APIs a plugin does not provide itself

- An economy or permission plugin with a controller and its own Vault hook is no longer listed twice
- Its VaultUnlocked wrapper asks the controller instead of the Vault hook, so all currencies are available and amounts are exact. This includes the plugins ServiceIO supports natively
- The order in which a plugin registers its services does not matter, and wrappers come back if it removes its own hook
- Vault hooks that a plugin registers in the name of Vault, as RedisEconomy does, are recognized as its own
- Checking whether a LuckPerms user is in a group is faster
- `@DoNotWrap` is only needed for controllers that should not be available through Vault at all
