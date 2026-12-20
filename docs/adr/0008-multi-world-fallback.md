# 8. Falling back to global scope

## Status
Accepted

## Context
Vault APIs accept an optional world name. ServiceIO controllers may throw `CapabilityException` for world-scoped calls when they lack `MULTI_WORLD`. Vault expects a global fallback for providers without world support.

## Decision
- The economy bridges only make world-scoped calls when the controller has `MULTI_WORLD`; otherwise they use the global account.
- When a world-scoped account is not found, the bridges fall back to the global account (existing behaviour).
- Chat and group permission bridges use the global scope when the world is `null`.

## Consequences and known problems
- Single-world providers work with world-aware Vault callers.
- A missing world account silently resolves to the global one, which callers cannot tell apart.
- `createPlayerAccount(player, world)` in the Vault bridge and `createAccount(uuid, name, world)` in the VaultUnlocked bridge also fall back to creating a global account when world-scoped creation fails, not only when it is unsupported. This predates v3 and is unchanged.
- Chat profile lookups do not check capabilities before world-scoped calls; only economy bridges do.
