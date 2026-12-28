# effect

## 3.0.0-rc.0

### Minor Changes

- Make the Vault wrappers fast
  
  - Permission, group, prefix and balance lookups through Vault and VaultUnlocked add a few nanoseconds instead of several hundred
  - Looking up LuckPerms users no longer slows down when many threads check permissions at the same time
  - Balances in memory are returned right away instead of being loaded on another thread
  - Vault answers for players without a known name
  - Awaiting an effect that does not wait for anything costs next to nothing
- Add `KeyedLock`, which runs effects with the same key one after another, and `Effect.repeatUntil`, which waits for something that does not call back
