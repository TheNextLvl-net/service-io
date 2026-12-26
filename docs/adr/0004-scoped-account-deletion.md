# 4. World-scoped account deletion on VaultUnlocked

## Status

Superseded by [ADR 20](0020-economy-api.md), which removed accounts per world

## Context

VaultUnlocked has no operation to delete an account in a single world, only `deleteAccount(plugin, uuid)`, which removes the account everywhere. ServiceIO's `deleteAccount(player, world)` and the default `deleteAccount(Account)` for scoped accounts used to call it.

## Decision

`deleteAccount(player, world)` on the VaultUnlocked wrapper returns `false` without calling the provider.

## Consequences

- Deleting one world's account never wipes balances in other worlds.
- World-scoped accounts cannot be deleted through this wrapper at all. Callers only learn about it through the `false` result.
- The wrapper still advertises `MULTI_WORLD`, because lookups and transactions do support worlds.
