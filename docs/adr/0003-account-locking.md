# 3. Serializing balance updates across wrapper instances

## Status
Under discussion

## Context
`setBalance` on the Vault and VaultUnlocked wrappers reads the current balance, then deposits or withdraws the difference. Two concurrent calls can interleave and leave a wrong total (e.g. 100 → `setBalance(200)` and `setBalance(300)` ends at 400). Account lookups create a new wrapper object each time, so `synchronized` on the wrapper does not help.

## Decision (current implementation)
`AccountLocks` holds 256 striped monitor objects. A lock is picked by hashing the economy's identity hash together with the owner and world name, or bank name. `deposit`, `withdraw` and `setBalance` run inside `synchronized` on that lock.

## Consequences and known problems
- Only calls that go through ServiceIO are serialized. Plugins that use the Vault provider directly can still interleave with a `setBalance`.
- Unrelated accounts can share a stripe and briefly block each other.
- The provider call runs while the lock is held; a slow or blocking provider stalls every account on that stripe. Monitors also cannot time out or be interrupted.
- `System.identityHashCode` can collide; collisions only cost contention, not correctness.
- Worlds are keyed by name, which goes against [ADR 1](0001-legacy-world-identification.md).
- Alternatives are being evaluated.
