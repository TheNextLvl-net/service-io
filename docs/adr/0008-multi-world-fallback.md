# 8. Falling back to global scope

## Status

Accepted for permissions and prefixes; superseded for economies by [ADR 20](0020-economy-api.md), which removed accounts per world: the economy bridges ignore the world

## Context

Vault APIs accept an optional world name. ServiceIO controllers may throw `CapabilityException` for world-scoped calls when they lack `MULTI_WORLD`. Vault expects a global fallback for providers without world support.

## Decision

- The economy bridges only make world-scoped calls when the controller has `MULTI_WORLD`; otherwise they use the global account.
- When a world-scoped account is not found, the bridges fall back to the global account (existing behaviour).
- The permission and chat bridges use the global scope when the world is `null` or unknown, and for a group that does not exist in the world. They select the world with `in(world)`, which returns the same holder for providers without worlds (see [ADR 22](0022-permission-api.md)).

## Consequences and known problems

- Single-world providers work with world-aware Vault callers.
- A missing world account silently resolves to the global one, which callers cannot tell apart.
- Account creation in the bridges only falls back to a global account when the world is unknown or the controller lacks `MULTI_WORLD`. A failed world-scoped creation returns `false` and is logged, instead of silently creating a global account.
- An unknown world name resolves to the global scope in lookups and creation, as Vault expects for providers without world support; this is not reported, since it is valid Vault usage.
