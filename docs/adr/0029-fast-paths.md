# 29. Wrappers add next to nothing to a lookup

## Status

Accepted. Refines how awaited effects run on the runtime.

## Context

Plugins check permissions and balances through Vault thousands of times per tick, and permission checks are expensive on their own. Measured on Paper 26.4.1 with providers that do nothing, so that only the wrappers count, a lookup cost up to 450 ns and 1.2 KB, and several times that when eight threads did it at once. LuckPerms needs about 100 ns for a check. The time went into:

- Running an effect: each await made a fiber, a queue, two collections and an entry in the set of running fibers, which all threads share, even if the effect was a single step.
- Finding the service: wrappers searched the services manager for their provider on every call.
- Finding the player: Vault turns a player into a name before it calls the provider, and the wrapper looked the name up again. That alone is 60 ns, and players without a name got no answer.
- Loading balances that are in memory. Some economies load on another thread, so the server thread waited for one.
- Looking up LuckPerms users: its user manager records every lookup, and threads contend for that record.

## Decision

- **An awaited effect of one step runs without a fiber.** Nothing can interrupt or time out a step, so there is nothing to manage.
- **Other awaited effects are registered once they wait** or must not be interrupted. Until then only the awaiting thread knows them. They check between steps whether the runtime was closed.
- **Wrappers remember their provider** until any service is registered or unregistered.
- **Wrappers override the methods that take a player** instead of only those that take a name.
- **Wrappers answer with cached balances** and only load what is not in memory, as they already did for permissions and prefixes.
- **LuckPerms users of online players** are looked up with its `PlayerAdapter`, which records nothing.

## Consequences

- A wrapper adds around 10 ns to a permission, group or prefix lookup and 10 to 70 ns to a balance.
- `EffectRuntime#running` does not count an awaited effect before it waits.
- Asking by name still costs the lookup of the name on the server. Plugins should pass the player.
- `getCachedBalance` has to be right, not only recent: it is what Vault callers get for online players.
- Transactions still run as a fiber, since a caller has to learn about one that completes too late.
