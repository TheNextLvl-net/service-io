# 28. The diagnostics are a plugin of their own

## Status

Accepted. Supersedes the integration, the background runs and the settings of [ADR 18](0018-diagnostics.md).

## Context

The scenarios of [ADR 18](0018-diagnostics.md) were part of ServiceIO. They ran 30 seconds after the start and then every 30 minutes, to tell server owners about problems early. In practice:

- They wrote to live servers. Every run created and deleted accounts, banks, groups, characters and holograms in the installed plugins, which shows up in logs and transaction histories. ServiceIO only wraps other plugins and should not add anything to them on its own.
- Server owners cannot fix a failed scenario. It is information for the authors of ServiceIO and of providers.
- Whether ServiceIO works with a version of a plugin is what `jpm run integrity` finds out before a release.
- They were an eighth of the jar, and `api` depended on the framework without using it.

## Decision

- **`diagnostics-plugin` is a plugin**, ServiceIO-Diagnostics, with all scenarios. It needs ServiceIO, joins its classpath and is only installed to test something: by the integrity check, by authors of providers and to report a bug.
- **Scenarios only run on request,** with `/service-test`. There are no background runs, no messages on join and no settings. `diagnostics` has no schedules anymore.
- **The command is `/service-test`** instead of `/service test`, since two plugins cannot share a command. Its messages are English only.
- **`api` does not depend on `diagnostics`.** The framework is still published as `net.thenextlvl.services:diagnostics`. The plugin registers its `Diagnostics` in the services manager, so other plugins can add scenarios.
- **`diagnostics` expects `effect` to be there.** ServiceIO contains it. With a copy of its own, the plugin would have other `Effect` classes than the providers it tests.

## Consequences

- Server owners get no early warning. ServiceIO still reports what goes wrong when it happens, see [ADR 15](0015-reporting-problems.md).
- To test a provider on a server, a second jar has to be installed.
- `SELF_CLEANING` and `MUTATING` still differ: the first run with `/service-test`, the second only with `--mutating`.
