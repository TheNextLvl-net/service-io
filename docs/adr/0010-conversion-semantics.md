# 10. Conversion semantics

## Status

Accepted

## Context

`/service convert` copies data between two providers. It used to report success before destination work finished, hid failures, copied only some currencies, raced on account creation, and silently skipped or lost data.

## Decision

- **Preflight:** before writing anything, converters check for data the target cannot hold and record it as blockers. If there are any, nothing is written and the sender gets the list. Checks:
  - economy and banks: world-scoped accounts or banks when the target lacks `MULTI_WORLD`; currencies that neither exist in the target nor can be created;
  - holograms: line types and paged lines the target lacks the capability for, multi-line holograms on single-line targets;
  - characters: non-player characters when the target lacks `NON_PLAYER_ENTITIES`.
- **Items are isolated:** each account, bank, group, player, hologram and character is converted on its own. A failure is recorded with its cause and the remaining items are still converted.
- **Losses are warnings:** a setter that reports failure, or a value that reads back differently from the source, is recorded as a warning naming the item and the value. Items that already exist in a hologram or character target are skipped with a warning.
- **Results:** the command reports success, success with warnings, or incomplete (failures), and logs every warning and failure. At most 5 details are sent to the sender.
- Every conversion's future completes only after all destination work.
- Groups are created before group memberships are copied.
- Each economy account is resolved or created once, then every currency is copied. Banks copy every currency too.
- Currencies are matched by name. A missing currency is created if the target has `CURRENCY_CREATION`; otherwise the source default currency maps to the target default (reported as a warning before writing); otherwise the conversion is blocked. Currencies are only created after all checks passed.
- Failures before a converter returns its future, including sending the start message, still release the conversion lock.

## Consequences and known problems

- There is no rollback. Items converted before a failure stay in the target; a partially converted item (e.g. a hologram whose third line failed) stays partially converted.
- Name matching means a source "Dollars" default is copied into a newly created "Dollars" currency on a target whose default is "Coins", rather than into "Coins".
- Read-back comparisons warn whenever a provider normalizes a value (e.g. reformats text, clamps a range), even if nothing meaningful was lost.
- Hologram and character conversions run on an asynchronous thread. Providers that require the main thread for entity operations fail every item; these failures are reported, but such conversions cannot succeed yet.
- Group and permission conversion have no capability checks, because the group API has no capabilities.
