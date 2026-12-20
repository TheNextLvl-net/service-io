# 15. Reporting problems

## Status

Accepted

## Context

Several parts of ServiceIO failed silently: conversions reported success while data was missing, diagnostics could hang without a message, and Vault bridges could block forever or fall back without notice.

## Decision

ServiceIO always reports when something goes wrong, for example timeouts, failed tests and data loss during migrations, and reports it in advance wherever that is possible.

- **Conversions** check for data the target cannot hold before writing anything, and abort with a list of blockers if they find any (see [ADR 10](0010-conversion-semantics.md)). During the conversion, data that was not copied completely is a warning, and items that could not be converted are failures. Both are logged in full and summarized to the command sender.
- **Diagnostics** run in the background and report problems before players run into them (see [ADR 18](0018-diagnostics.md)). A step that does not finish in time is `TIMED_OUT`, and cleanup that fails, for example a disposable account that cannot be deleted, is `CLEANUP_FAILED` (see [ADR 6](0006-economy-diagnostics.md)). Problems are logged as warnings with every step, administrators with `service.diagnostics.notify` see them when they join, and `/service test` shows them to the sender. Every selected scenario is reported, also when it was skipped or never started.
- **Shutdown** gives running diagnostics up to 3 seconds to clean up before the effect runtime closes, and logs every scenario that is still running then, since it may have left state behind.
- **Vault bridges** never wait without a limit; every timeout, failure and interruption of an awaited effect is logged with the service involved (see [ADR 7](0007-synchronous-bridge-resolution.md)).
- **Effects** that nobody observes report their failures to the runtime's reporter, which logs to ServiceIO's logger once the Paper runtime is installed (see [ADR 17](0017-effects.md)). `/service convert` runs its conversion with `fork()` and reports the outcome itself.
- **Balance locks** log every transaction that is rejected because the lock could not be acquired in time (see [ADR 3](0003-account-locking.md)).

## Consequences

- Problems are visible, at the cost of more console output when a provider misbehaves; a bridge that times out on every call logs on every call, and a broken provider logs its diagnostics problems every 30 minutes.
- A `false` setter result only counts as data loss where the API defines it as failure. Where it means "unchanged" (holograms, characters), the converter reads the value back and compares it instead.
- Vault callers still only receive fallback values; the details are in the console, not in the return value.
