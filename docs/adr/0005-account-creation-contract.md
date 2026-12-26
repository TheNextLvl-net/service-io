# 5. Failing account creation when the provider refuses

## Status

Accepted

## Context

The Vault and VaultUnlocked wrappers ignored the provider's `false` result and returned whatever account the lookup found afterwards, possibly an existing one.

## Decision

`AccountCreation.createAccount` takes an `OfflinePlayer` or their UUID, and no name. Only some economies store names, so a missing one is their adapter's concern: openeco, TheNewEconomy and economies wrapped from VaultUnlocked fail with an `IllegalStateException` if the server does not know the name. Vault economies get the player as is. ServiceIO never makes a name up.

Looking the name up by UUID is not possible through the API: on Paper 26.4.1, completing a `PlayerProfile` that only has an id does not find the name, and a profile cannot be turned into an `OfflinePlayer`.

`createAccount` produces `true` if it created the account and `false` if the account already existed. Both wrappers check that first, and fail the effect with an `IllegalStateException` (`Cause.Kind.DEFECT`, see [ADR 17](0017-effects.md)) when the provider refuses.

## Consequences

- Callers can no longer mutate an existing account while believing they created a new one.
- Vault's boolean result does not say why creation failed, so the message cannot either.
- VaultUnlocked callers pass a name, which is ignored. Accounts that do not belong to a player, such as those of a town, can only be created through the VaultUnlocked bridge if the economy does not need a name.
- An account that is created between the check and the creation looks like a refusal.
- The Vault bridges return the result as it is, which is what Vault expects.
