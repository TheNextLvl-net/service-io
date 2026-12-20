# 3. Serializing balance updates across wrapper instances

## Status

Accepted

## Context

`setBalance` on the Vault and VaultUnlocked wrappers reads the current balance, then deposits or withdraws the difference, because neither API has an atomic "set" operation; only deposit and withdraw are atomic. Two concurrent calls can interleave and leave a wrong total (e.g. 100 → `setBalance(200)` and `setBalance(300)` ends at 400). Account lookups create a new wrapper object each time, so `synchronized` on the wrapper does not help.

## Decision

`AccountLocks` keeps one `ReentrantLock` per underlying account, keyed by the wrapped economy (compared by identity) and the owner's UUID, or the bank name for banks. Locks are created on first use and removed once no thread holds or waits for them. `deposit`, `withdraw` and `setBalance` run while holding the lock. Waiting is limited to 1 second; on timeout the transaction is rejected with `FAILURE` and a warning is logged.

The world is deliberately not part of the key. A single-world provider treats a world account and the global account as the same account, which ServiceIO cannot tell apart, so all of a player's accounts in one economy share a lock.

## Alternatives considered

- **Striped monitors** (the first implementation): unrelated accounts shared stripes, waits could not time out, and worlds were keyed by name (see [ADR 1](0001-legacy-world-identification.md)).
- **Verifying the resulting balance and correcting it:** an outside deposit or withdrawal between the read and the write produces the same result as "set, then deposit", so a check cannot tell harmless interleavings from lost updates and would raise false alarms. The harmful case, another party's own read-then-write from a stale balance, lands after our write and is invisible to us. Rejected.

## Consequences and known problems

- Only calls that go through ServiceIO are serialized. A plugin doing its own read-then-write directly on the provider can still overwrite a concurrent `setBalance`, and this cannot be detected.
- One player's balance changes in different worlds of the same economy wait on each other.
- The provider call runs while the lock is held; a provider that takes longer than the timeout makes concurrent transactions on that account fail, and each rejection is logged.
