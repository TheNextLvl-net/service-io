# 6. Falling back to global scope

## Status

Accepted

## Context

Vault APIs accept an optional world name, and expect providers without worlds to ignore it.

## Decision

- The permission and chat bridges use the global scope when the world is `null` or unknown, and for a group that does not exist in the world. They select the world with `in(world)`, which returns the same holder for providers without worlds (see [ADR 16](0016-permission-api.md)).
- The economy bridges ignore the world, because accounts have none (see [ADR 14](0014-economy-api.md)).

## Consequences and known problems

- Callers cannot tell whether the global scope was used. An unknown world name is not reported, since it is valid Vault usage.
