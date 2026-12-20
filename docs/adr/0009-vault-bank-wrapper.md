# 9. Wrapping Vault banks

## Status

Accepted

## Context

Vault's bank API is limited: no existence check, no member management, no world scope, and it reports results as `EconomyResponse`.

## Decision

- `createBank` fails when the provider's response is not successful.
- `getBank(name)` treats a successful `bankBalance(name)` as proof the bank exists.
- `MULTI_WORLD` is not advertised; all world-scoped methods throw `CapabilityException`.
- `isMember` uses `isBankMember`. `addMember`, `removeMember` and `setOwner` return `false`.

## Consequences

- A provider that fails `bankBalance` for an existing bank (e.g. due to permissions) makes it look nonexistent.
- `getOwner` and `getMembers` scan all offline players, which is slow on large servers.
- Converting banks into a Vault target cannot copy members.
