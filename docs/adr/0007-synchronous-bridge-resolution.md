# 7. Synchronous account resolution in Vault bridges

## Status

Accepted

## Context

Vault and VaultUnlocked are synchronous APIs. ServiceIO's `getAccount` only reads a cache, so accounts that are persisted but not loaded looked nonexistent through the VaultUnlocked bridge. The legacy Vault bridge already resolved accounts by waiting on the future.

## Decision

All Vault and VaultUnlocked bridges (economy, chat, permission) wait for asynchronous ServiceIO results through `Blocking.await`, at most 5 seconds. Timeouts, failures and interruptions are logged with the service involved, and the Vault caller receives a fallback value (no account, no profile, `false`, a failure response). The economy bridges resolve accounts with `resolveAccount(...)` instead of only reading the cache. Account creation and `getUUIDNameMap` (which loads all accounts) use the same mechanism.

## Consequences

- Offline accounts are found and transactions on them work.
- The wait happens on the calling thread, often the main server thread. A slow provider can block a tick for up to 5 seconds per call, and `getUUIDNameMap` loads every account.
- For the Vault caller, a timeout is indistinguishable from a missing account; only the console shows the difference.
