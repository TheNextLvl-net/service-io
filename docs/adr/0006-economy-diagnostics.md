# 6. Disposable accounts in economy diagnostics

## Status
Accepted

## Context
`/service test economy` creates an account, deposits, withdraws, sets the balance to 1000 and deletes the account. It used the executing player's account, so it could modify or delete real money.

## Decision
The lifecycle test uses an offline player with a random UUID, checks that no account exists for it, and only then creates one.

## Consequences
- Real player accounts are never touched.
- Vault cannot delete accounts, so every run against a Vault economy leaves a disposable account with a balance of 1000 behind. The same happens whenever deletion fails.
- Providers that refuse accounts for players who never joined fail the test, even though they work for real players.
