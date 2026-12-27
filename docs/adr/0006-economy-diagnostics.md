# 6. Disposable accounts in economy diagnostics

## Status

Accepted

## Context

`/service-test economy` (`/service test economy` before [ADR 28](0028-separate-diagnostics.md)) creates an account, deposits, withdraws, sets the balance to 1000 and deletes the account. It used the executing player's account, so it could modify or delete real money. Since [ADR 18](0018-diagnostics.md) the same checks run as the `account lifecycle` scenario.

## Decision

The scenario uses a player with a random name (`sio_` and 12 characters) who never joined, looked up with `Server.getOfflinePlayer(String)`. That gives the player a name, which some economies need; an online-mode server asks Mojang for it, so the lookup runs async. It checks that no account exists for it, and only then creates one. Its cleanup deletes the account and checks that it is gone, also after a failed or interrupted step.

The scenario only exists for economies with the feature `AccountCreation`. Economies without `AccountDeletion`, such as every economy on the Vault API, cannot delete the account. For them the scenario is declared `MUTATING` instead of `SELF_CLEANING`, so it only runs with `/service-test --mutating`.

The scenario `player account` checks the same transactions with the account of an online player, which also covers economies that cannot create accounts. It is `MUTATING`, and its cleanup sets the balance back to what it was.

## Consequences

- Real player accounts are never touched.
- Every run against an economy that can delete accounts creates and deletes one disposable account.
- A run against a Vault economy, which only happens on request, leaves an empty disposable account behind. If deletion fails, the account stays with a balance of 1000, the scenario is `CLEANUP_FAILED`, and the report names the account's UUID and provider.
- Money a player receives or spends while `player account` runs is lost when the balance is restored.
- A step that does not finish within 30 seconds times out, and the cleanup still runs (see [ADR 18](0018-diagnostics.md)).
- Providers that refuse accounts for players who never joined fail the scenario, even though they work for real players.
- Withdrawing more than the balance must be refused; a refusal with another status than `INSUFFICIENT_FUNDS` passes with a note.
