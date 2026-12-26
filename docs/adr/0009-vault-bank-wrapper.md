# 9. Wrapping Vault banks

## Status

Accepted

## Context

Vault's bank API is limited: no existence check, no member management, no world scope, and it reports results as `EconomyResponse`.

## Decision

- The name is the id of the bank.
- `createBank` and `deleteBank` fail when the provider's response is not successful.
- A bank exists if `bankBalance(name)` succeeds with a balance other than zero, or if `bankHas(name, 0)` is not refused. RedisEconomy answers `bankBalance` with zero for every name.
- `deleteBank` waits up to 3 seconds until the bank is gone, because RedisEconomy answers earlier.
- The owner is looked up when the bank is loaded, by asking the economy about every player the server knows.
- `isAllowed` accepts owners and members. The feature `BankMembers` is not supported, because Vault cannot add or remove members.
- In the other direction, the Vault bridge finds a bank by id first and then by name, since Vault only knows names. If several banks have the name, it uses the one with the lowest id. It looks up the `BankController` on each call, so a bank plugin that registers later is found.

## Consequences

- A provider that fails `bankBalance` for an existing bank (e.g. due to permissions) makes it look nonexistent.
- Loading Vault banks scans all offline players, which is slow on large servers.
- Converting banks from or into Vault cannot copy members, which is reported as a warning.
