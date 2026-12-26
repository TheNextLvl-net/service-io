# 7. Synchronous account resolution in Vault bridges

## Status

Accepted

## Context

Vault and VaultUnlocked are synchronous APIs. ServiceIO's `getAccount` only read a cache, so accounts that are persisted but not loaded looked nonexistent through the VaultUnlocked bridge. The legacy Vault bridge already resolved accounts by waiting on the future, which ServiceIO's controllers returned at the time.

## Decision

All Vault and VaultUnlocked bridges (economy, chat, permission) run the lazy ServiceIO effects (see [ADR 17](0017-effects.md)) with `Effect.await`, at most 5 seconds, through `Blocking.await`. `Blocking` only exists to report problems in one place: every timeout, failure, defect and interruption is logged with the service involved, and the Vault caller receives a fallback value (no account, no profile, `false`, a failure response). The bank methods of the legacy Vault economy bridge call `Effect.await` directly and turn its `EffectException` into a logged failure response. `Effect.await` restores the interrupt flag and interrupts the effect when it gives up. The economy bridges run balances and transactions the same way. Account creation and `getUUIDNameMap` (which loads all accounts) use the same mechanism.

## Consequences

- Offline accounts are found and transactions on them work.
- The wait happens on the calling thread, often the main server thread. A slow provider can block a tick for up to 5 seconds per call, and `getUUIDNameMap` loads every account.
- A provider whose effect needs the server thread (`Effect.sync`, or a region or entity context that the server thread owns) no longer deadlocks until the timeout when a bridge is called on the server thread: `Effect.await` runs those steps on the waiting thread. Waits on work outside the effect, such as a third-party future that is completed by a server-thread task, are still only bounded by the timeout.
- Before the Paper runtime is installed (while plugins load) and after it is uninstalled, effects run on the default runtime, which has no server-thread context: a provider effect that uses `Effect.sync` then fails, and the bridge logs it and returns the fallback.
- A transaction that times out may still go through afterwards; the Vault caller is told that it failed. If it succeeds later, the console shows its amount. It is not reversed, because the reversal could fail or time out as well.
- Amounts are rounded to the currency. One that would become zero is refused, because a purchase would be free.
- For the Vault caller, a timeout is indistinguishable from a missing account; only the console shows the difference.
