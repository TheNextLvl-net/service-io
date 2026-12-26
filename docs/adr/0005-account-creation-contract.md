# 5. Failing account creation when the provider refuses

## Status

Accepted

## Context

The Vault and VaultUnlocked wrappers ignored the provider's `false` result and returned whatever account the lookup found afterwards, possibly an existing one.

## Decision

`AccountCreation.createAccount(UUID, String)` takes the name of the account, because several economies store it. The variant for an `OfflinePlayer` fails with an `IllegalStateException` if the server does not know the name; ServiceIO never makes one up.

`createAccount` produces `true` if it created the account and `false` if the account already existed. Both wrappers check that first, and fail the effect with an `IllegalStateException` (`Cause.Kind.DEFECT`, see [ADR 17](0017-effects.md)) when the provider refuses.

## Consequences

- Callers can no longer mutate an existing account while believing they created a new one.
- Vault's boolean result does not say why creation failed, so the message cannot either.
- An account that is created between the check and the creation looks like a refusal.
- The Vault bridges return the result as it is, which is what Vault expects.
