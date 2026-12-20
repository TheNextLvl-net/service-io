# 14. Pinning the Paper API

## Status

Accepted (temporary)

## Context

The build depends on `paper-api:26.3.+`. Builds after `26.3.build.238-stable`, and all 26.4 builds so far, no longer declare `Automatic-Module-Name: org.bukkit`. The modules' `module-info.java` files `require org.bukkit`, so compilation fails against newer builds.

## Decision

`paper-api` is pinned to `26.3.build.238-stable`.

## Consequences

- The project does not pick up newer Paper API builds until the pin is removed.
- A permanent fix is still needed: either Paper restores the module name, or the module descriptors change.
