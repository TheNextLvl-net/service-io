# 21. Economy and bank adapters

## Status

Accepted

## Context

ServiceIO reached economies only through Vault and VaultUnlocked. Both hide what a plugin can do (several currencies, rankings, a history, transfers), report success before a change is saved in several plugins, and use `double` in Vault's case. With [ADR 20](0020-economy-api.md) an adapter is small enough to write one per plugin.

We chose plugins that are free, maintained and have an API that can be compiled against: EssentialsX, ExcellentEconomy, EzEconomy, openeco, PlayerPoints, RedisEconomy, TheNewEconomy, TotalEconomy and zEssentials for economies; BankAccounts, EzEconomy, MultiBank and TheNewEconomy for banks.

## Decision

- **An adapter gets the priority of the plugin's own Vault economy,** so that callers of ServiceIO and of Vault use the same one. A plugin without a Vault economy is registered with the lowest priority. Bank plugins without an economy use the normal priority. EssentialsX is not hooked if its economy is turned off.
- **Success means the change happened.** Adapters check the balance afterwards where the plugin does not tell, and report `DENIED` if another plugin undid the change. If the outcome is unknown, the effect fails.
- **Withdrawals never go below zero,** also where the plugin leaves that check to its callers. The default configuration of zEssentials allows a balance far below zero. The Vault and VaultUnlocked wrappers check the balance first for the same reason. MultiBank's overdraft is an exception, because the bank itself grants it.
- **Balances after a transaction are read again** in the Vault wrapper, since some economies answer with a wrong one.
- **Each adapter uses the thread its plugin needs.** EssentialsX, openeco and zEssentials (players in memory) are changed on the server thread, database plugins on async workers.
- **Native transfers are used if they are atomic and move exactly the amount:** MultiBank, TheNewEconomy and TotalEconomy. The transfer of openeco is a payment between players with its own rules, so the default is used. RedisEconomy takes a tax on top of a withdrawal, which a refund includes.
- **Bank events of EzEconomy are fired by the adapter.** Its storage fires them on the server thread and blocks the caller, which deadlocks when the caller is awaited there.
- **Administrative paths are used for balances:** setting the balance of a frozen bank works, as with the plugins' own commands. Deleting a frozen bank is refused. Limits on the number of banks are not enforced, because the plugins only check them in their commands.
- **An account needs a name in some plugins.** If the server does not know the player's name, openeco and TheNewEconomy get the start of the player's id, like wrapped economies ([ADR 19](0019-provider-adapter-semantics.md)).
- **Vault callers cannot reach a bank whose name several banks have.** Vault knows banks by name only, and picking one could move the money of someone else.

## Left out

- **BankPlus:** its only published version is called "Release", which cannot be pinned, and it has no license.
- **Banks of RedisEconomy:** they are broken in the plugin.
- **Paid plugins.**

## Consequences and known problems

- `jpm run integrity` tests every adapter against the real plugin, except RedisEconomy and TotalEconomy, which need a Redis and a MySQL server. TheNewEconomy does not start on Paper 26.4 yet. Its profile needs `--paper 26.3`, where the bot cannot join, so scenarios that need a player are skipped there. Folia is not tested.
- ExcellentEconomy and TotalEconomy are compiled for Java 25. On an older Java version the plugins do not start, and ServiceIO does not load their adapters.
- RedisEconomy has no license file. zEssentials is CC BY-NC-ND. ServiceIO only compiles against them and ships none of their code.
- PlayerPoints saves with a delay. A withdrawal in that window can take more than the player has, which its own API shares.
- BankAccounts does not change balances atomically. The adapter serializes its own changes, but not those of the plugin's commands. Infinite accounts report the highest amount the database can hold.
- EzEconomy and BankAccounts log database errors and answer with nothing, so an outage can look like a missing account.
- EzEconomy, PlayerPoints and zEssentials create accounts on demand, so `exists()` is always `true`.
- RedisEconomy writes to Redis after it answered and does not report failures.
- openeco runs database statements on the server thread if it is configured to treat the database as authoritative.
- EssentialsX's ranking has no timeout of its own; use `Effect.timeout`.
- TheNewEconomy's YAML storage forgets the owners of shared accounts. The adapter falls back to who has the ownership permission.
- Two economies whose Vault priorities are one step apart can end up in a different order in ServiceIO, because wrappers rank one step below the original.
