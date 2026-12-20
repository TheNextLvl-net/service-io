# 1. Identifying worlds when bridging legacy APIs

## Status

Accepted

## Context

ServiceIO identifies worlds by `World` objects. Vault and VaultUnlocked identify them by name strings. Converting between the two in different ways (names, keys, key values) leads to lookups that disagree with each other: an account created under one identifier is not found under another.

## Decision

- When passing a world to a legacy name field or parameter, always use `World#getName`.
- When turning a legacy name into a world, always use `Server#getWorld(String)`.
- Never use world keys to identify worlds for legacy behaviour. Prefer passing the `World` object itself wherever possible.
- Keys are only used for human-readable output, or for internal serialization where applicable.

## Consequences

- Lookups in both directions round-trip consistently.
- A legacy name that does not match a loaded world resolves to no world. The bridges then fall back to the global scope (see [ADR 8](0008-multi-world-fallback.md)).
- Internal bookkeeping should key on `World` objects, not names. The current lock keys in `AccountLocks` still use world names; see [ADR 3](0003-account-locking.md).
