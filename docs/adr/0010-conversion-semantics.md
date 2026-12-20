# 10. Conversion semantics

## Status
Accepted

## Context
`/service convert` copies data between two providers. It used to report success before destination work finished, hid failures, copied only some currencies and raced on account creation.

## Decision
- Every conversion's future completes only after all destination work, and destination failures fail the conversion.
- Groups are created before group memberships are copied.
- Each economy account is resolved or created once, then every currency is copied. Banks copy every currency too.
- A rejected balance write (`TransactionResult` not successful) fails the conversion and names the account and currency.
- Currencies are matched by name. A missing currency is created if the target has `CURRENCY_CREATION`; otherwise the source default currency maps to the target default; otherwise the conversion fails.
- Failures thrown before a converter returns its future still release the conversion lock.

## Consequences and known problems
- There is no rollback. A failed conversion leaves everything written up to that point in the target.
- One failure fails the whole conversion; the remaining accounts may or may not have been copied, since they run concurrently.
- Name matching means a source "Dollars" default is copied into a newly created "Dollars" currency on a target whose default is "Coins", rather than into "Coins".
- The "conversion started" message is sent before the guarded block; if sending it throws, the lock stays held.
