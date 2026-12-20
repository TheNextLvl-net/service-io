# 7. Synchronous account resolution in Vault bridges

## Status
Accepted

## Context
Vault and VaultUnlocked are synchronous APIs. ServiceIO's `getAccount` only reads a cache, so accounts that are persisted but not loaded looked nonexistent through the VaultUnlocked bridge. The legacy Vault bridge already resolved accounts by waiting on the future.

## Decision
Both bridges resolve accounts with `resolveAccount(...)` and wait up to 5 seconds (`tryResolve`). A timeout or failure is logged and treated as "no account". Account creation and `getUUIDNameMap` (which loads all accounts) use the same mechanism.

## Consequences
- Offline accounts are found and transactions on them work.
- The wait happens on the calling thread, often the main server thread. A slow provider can block a tick for up to 5 seconds per call, and `getUUIDNameMap` loads every account.
- A timeout is indistinguishable from a missing account for the caller.
