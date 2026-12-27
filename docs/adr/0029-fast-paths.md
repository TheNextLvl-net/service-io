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

## Why this way

- **Lookups cost what the provider costs.** A permission check of LuckPerms takes 98 ns through the VaultUnlocked wrapper and 92 ns through the plugin's own Vault hook. For a balance of EssentialsX, there is no measurable difference.
- **It is fast by default.** Providers and callers do not have to do anything. An effect of one step is fast because it is one step, not because someone chose a faster method.
- **There is still one API.** `Effect` stays the only way to describe work. There is no second, synchronous API for callers in a hurry that providers would have to implement and keep consistent.
- **Answers are never outdated.** Wrappers remember which provider to ask, but not what it said. A permission that was just revoked is gone with the next check, and there is no cache whose size or lifetime somebody has to configure.
- **Memory stays with the plugin that owns the data.** Only a provider knows when its value changes, so it decides with `getCached` whether there is an answer in memory. ServiceIO keeps no copies.
- **Nothing is given up for it.** Effects that wait still have timeouts, interruption and an orderly shutdown. Only effects that cannot use any of these skip the preparation for them.
- **The server thread does not wait for other threads** to get a value that was in memory all along.
- **Less garbage.** What is not created does not have to be collected. A lookup allocated up to 1.2 KB before, which adds up at thousands of lookups per tick.
- **Threads do not slow each other down.** Lookups no longer write to anything that all threads share: neither the set of running fibers nor the usage record of LuckPerms.
- **It helps everyone who awaits an effect,** not only the wrappers, because most of it is in the effect library.

## Alternatives

These were weighed, not measured.

| Alternative                                                 | Why not                                                                                                                                                                                                                                                 |
| ----------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Cache the answers in the wrappers                           | It would be the fastest, but permissions and balances change behind the back of the wrapper. A revoked permission that still works or money that is spent twice is worse than a slow lookup. LuckPerms and others already cache, and know when to stop. |
| A synchronous method next to each effect                    | Twice the API for providers and callers. Those that load from a database would block the thread, which is what effects are there to prevent.                                                                                                            |
| Let the wrappers skip effects and call each plugin directly | Fast, but every wrapper would need code for every plugin. The point of a controller is that one wrapper fits all.                                                                                                                                       |
| Pool the fibers and queues instead of not creating them     | A pool has to be shared or kept per thread, and a fiber that is returned too early mixes up the results of two callers. Creating nothing is simpler and cheaper.                                                                                        |
| Look the provider up once, when the wrapper is created      | Chats and permissions of a plugin can be registered in any order and replaced later. The wrapper would ask the wrong provider, or none.                                                                                                                 |
| Search for the provider on every call, as before            | Always right, but the search takes longer than a permission check. Remembering it until a service changes is just as right.                                                                                                                             |
| Keep the names that Vault passes on                         | Finding the player by name takes 60 ns each time, and does not work for players without a known name.                                                                                                                                                   |
| Leave it as it was                                          | A few hundred nanoseconds are nothing once, but plugins check permissions for each player, block and message. An API layer must not cost more than the check itself.                                                                                    |

## Consequences

- A wrapper adds 5 to 20 ns to a permission or prefix lookup and 5 to 70 ns to a balance, if the provider answers with an effect of one step.
- An effect of several steps still needs a fiber, which costs 100 to 150 ns and about 500 bytes. Group checks of LuckPerms are one, see [ADR 30](0030-wrapper-selection.md).
- There are two ways to run an awaited effect, with and without a fiber, that have to behave the same. Tests cover both.
- `EffectRuntime#running` does not count an awaited effect before it waits.
- Asking by name still costs the lookup of the name on the server. Plugins should pass the player.
- `getCachedBalance` has to be right, not only recent: it is what Vault callers get for online players.
- Transactions still run as a fiber, since a caller has to learn about one that completes too late.
