# 2. Currency routing for global VaultUnlocked accounts

## Status

Accepted

## Context

VaultUnlocked offers balance, deposit and withdraw overloads with a currency only in combination with a world name: `(plugin, uuid, worldName, currency, amount)`. There is no overload for a currency on a global (world-less) account. The 4-argument overloads take `(plugin, uuid, worldName, amount)`, so passing a currency name there silently treats it as a world name.

## Decision

Accounts have no world since [ADR 20](0020-economy-api.md). For every `VaultUnlockedAccount`:

- the default currency uses the global overloads `(plugin, uuid[, amount])`;
- any other currency uses the overloads with a world name, passing the server's primary world (`Bukkit.getWorlds().getFirst().getName()`), which VaultUnlocked documents as the "default world".

`canHold` accepts every currency of the economy. When the provider refuses a transaction, `accountSupportsCurrency` tells whether the currency was the reason.

## Consequences

- For multi-world providers, a non-default currency is read from and written to the primary world's account, not a true global one. VaultUnlocked has no way to express the latter.
- Whether the currency is the default is decided by comparing names with `getDefaultCurrency(pluginName)` on every call.
