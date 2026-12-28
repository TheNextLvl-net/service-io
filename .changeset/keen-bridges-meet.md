---
"plugin": minor
---

Support the current VaultUnlocked API

- `PermissionUnlocked` and `ChatUnlocked` are available for every permission plugin, and plugins that only offer those work with everything else
- Economies support `AsyncEconomy`, so plugins can load balances and pay without waiting on the server thread
- Transfers through VaultUnlocked use the transfer of the economy instead of a withdrawal and a deposit
- Plugins that only register through VaultUnlocked are available to plugins that use Vault
