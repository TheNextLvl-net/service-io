# 2. Currency routing for global VaultUnlocked accounts

## Status

Accepted

## Context

VaultUnlocked offers balance, deposit and withdraw overloads with a currency only in combination with a world name: `(plugin, uuid, worldName, currency, amount)`. There is no overload for a currency on a global (world-less) account. The 4-argument overloads take `(plugin, uuid, worldName, amount)`, so passing a currency name there silently treats it as a world name.

## Decision

For a global `VaultUnlockedAccount`:

- the default currency uses the global overloads `(plugin, uuid[, amount])`;
- any other currency uses the overloads with a world name, passing the server's primary world (`Bukkit.getWorlds().getFirst().getName()`), which VaultUnlocked documents as the "default world".

World-scoped accounts always pass their own world's name together with the currency. `canHold` also asks the provider via `accountSupportsCurrency`.

## Consequences

- Non-default currencies work on global accounts for single-world providers, which ignore the world.
- For multi-world providers, a non-default currency on a global account is read from and written to the primary world's account, not a true global one. VaultUnlocked has no way to express the latter.
- Whether the currency is the default is decided by comparing names with `getDefaultCurrency(pluginName)` on every call.
