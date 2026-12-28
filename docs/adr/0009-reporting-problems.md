# 9. Reporting problems

## Status

Accepted

## Context

ServiceIO sits between plugins. If something fails silently there, neither side notices, and the server owner cannot tell which plugin is to blame.

## Decision

ServiceIO always reports when something goes wrong, for example timeouts, failed tests and data loss during migrations, and reports it in advance wherever that is possible. How this looks for each part is described in its own record: [balance locks](0003-account-locking.md), [Vault bridges](0005-synchronous-bridge-resolution.md), [conversions](0008-conversion-semantics.md), [effects](0011-effects.md) and [diagnostics](0012-diagnostics.md).

## Consequences

- There is more console output when a provider misbehaves; a bridge that times out on every call logs on every call.
- A `false` setter result only counts as data loss where the API defines it as failure. Where it means "unchanged" (holograms, characters), the converter reads the value back and compares it instead.
