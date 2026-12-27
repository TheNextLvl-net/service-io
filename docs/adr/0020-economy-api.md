# 20. The economy and bank API of version 3

## Status

Accepted

## Context

The economy API had grown from what Vault offers and from what single plugins could do. Getting a balance took four decisions (cached, loaded or resolved; with or without a world), transactions were synchronous although most economies store balances in a database, amounts were `Number`, and controllers had to implement methods that nearly all of them could only answer with `CapabilityException` or `false`.

Before changing it, we compared the public APIs of nine maintained economy plugins and five bank plugins. Something belongs in ServiceIO only if several plugins can implement it the same way; everything else is better used through the plugin's own API.

## Decision

- **Accounts are handles.** `EconomyController.getAccount(UUID)` always returns an account, without loading anything. Whether it exists is told by `exists()`, by the results of transactions, and by a balance of zero. This replaces the `get`, `load` and `resolve` variants.
- **Everything that can require IO is an effect** (see [ADR 17](0017-effects.md)), including balances and transactions. The same call serves synchronous and asynchronous callers, who choose with `await`, `thenSync` or `fork`. `getCachedBalance` is the only synchronous read; it answers from memory or not at all.
- **Amounts are `BigDecimal`.** `deposit(double)` and `withdraw(double)` exist for convenience and round to the currency. An amount the currency cannot represent is refused with `INVALID_AMOUNT` instead of being rounded silently.
- **A refused transaction is a result, a technical problem is a failure.** `TransactionResult.Status` names the reasons several plugins tell apart. The balance is optional, because some plugins do not report it; it is never made up.
- **Transfers are part of the API.** The default withdraws, deposits and refunds, as one `Effect.uninterruptible()` effect. Providers with an atomic transfer override `applyTransfer`.
- **Optional abilities are interfaces** that extend `Feature` and are looked up with `getFeature(Class)`, or `require(Class)` by callers that cannot do without. They replace `EconomyCapability` and `CapabilityException` for economies and banks: a flag could disagree with the implementation, an interface cannot. The features are `AccountCreation`, `AccountDeletion`, `Leaderboard`, `TransactionHistory`, `BankManagement` and `BankMembers`.
- **The rest is reached with `unwrap(Class)`,** which returns the object of the plugin's own API.
- **Banks are accounts with an opaque id.** Names are not unique in several plugins, and players can own several banks, so `getBank(OfflinePlayer)` is gone and `getBanks(UUID)` returns every bank a player owns or is a member of. `isAllowed` replaces `canDeposit` and `canWithdraw`.
- **`BankController` is separate from `EconomyController`** and has its own currencies, since the two are often different plugins.
- **`AbstractAccount` validates** amounts and currencies, so that every provider refuses the same things in the same way.

Removed because at most two of the nine economies could implement them: balances per world, creating and deleting currencies (`CurrencyData`), and changing the owner of a bank. Considered and left out for the same reason, or because the plugins mean different things by them: currency exchange, disabling payments, balance change events, transaction reasons, bank levels, interest and loans.

## Alternatives considered

- **Keeping capabilities next to the interfaces:** two sources of truth. They were later removed from all services ([ADR 24](0024-character-api.md)).
- **Returning `Optional<Account>` from `getAccount`:** needs IO to answer, or a cache that lies, and forces every caller through a lookup that most follow with the same transaction.
- **Failing effects for refused transactions:** a player without enough money is ordinary, and callers would have to tell exceptions apart.
- **Synchronous transactions with asynchronous variants:** doubles every method, and the synchronous ones would block the server thread for database economies.

## Consequences and known problems

- Every implementation and caller of the economy and bank API has to change. Version 3 is unreleased, so it ships with the major version.
- A handle for a player who never joined looks like any other. Callers that care have to check `exists()`.
- The default transfer is not atomic in the database: if the server crashes between its steps, the money is gone. A refund that is refused is tried three times and then fails the effect with the amount and currency. A refund that another plugin changes, for example with a booster, is not corrected.
- A transaction that fails or times out has an unknown outcome. Callers must not simply repeat it.
- The result of a transfer does not tell which of the two accounts refused it.
- A balance can have more digits than the currency, so withdrawing the whole balance needs `Currency.round` first.
- Vault economies with balances per world are reduced to the balance they report without a world.
- `getCachedBalance` is empty for many offline players and for economies that do not tell what is in memory. `%serviceio_balance%` and the bank placeholders then show the last known balance, which is loaded at most once per second, or zero until the first one is loaded. The list of banks is loaded every ten seconds.
- `%serviceio_balance_<world>%`, `%serviceio_balance_formatted_<world>%` and the bank placeholders with a world are gone, and `%serviceio_banks%` lists the banks of the player instead of every bank.
