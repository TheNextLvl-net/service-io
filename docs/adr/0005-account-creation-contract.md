# 5. Failing account creation when the provider refuses

## Status

Accepted

## Context

`EconomyController.createAccount` is documented to throw `IllegalStateException` if a similar account already exists. The Vault and VaultUnlocked wrappers ignored the provider's `false` result and returned whatever account the lookup found afterwards, possibly an existing one.

## Decision

Both wrappers fail the effect with an `IllegalStateException` (`Cause.Kind.FAILURE`, see [ADR 17](0017-effects.md)) when the provider returns `false`.

## Consequences

- Callers can no longer mutate an existing account while believing they created a new one.
- Vault's boolean result does not say why creation failed, so the message says the account "may already exist" even when the cause was something else.
- Callers that relied on getting the existing account back must resolve it first, as the economy converter does.
- The Vault bridges check for an existing account before creating one and return `false` for it, as Vault expects, instead of logging the resulting exception as an error.
