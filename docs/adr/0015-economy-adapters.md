# 15. Economy and bank adapters

## Status

Accepted

## Context

ServiceIO reached economies only through Vault and VaultUnlocked. Both hide what a plugin can do (several currencies, rankings, a history, transfers), report success before a change is saved in several plugins, and use `double` in Vault's case. With [ADR 14](0014-economy-api.md) an adapter is small enough to write one per plugin.

We chose plugins that are free, maintained and have an API that can be compiled against: EssentialsX, ExcellentEconomy, EzEconomy, openeco, PlayerPoints, RedisEconomy, TheNewEconomy, TotalEconomy, XConomy and zEssentials for economies; BankAccounts, EzEconomy, MultiBank and TheNewEconomy for banks.

## Decision

- **An adapter gets the priority of the plugin's own Vault economy,** so that callers of ServiceIO and of Vault use the same one. A plugin without a Vault economy is registered with the lowest priority. Bank plugins without an economy use the normal priority. EssentialsX is not hooked if its economy is turned off.
- **Success means the change happened.** Adapters check the balance afterwards where the plugin does not tell, and report `DENIED` if another plugin undid the change. If the outcome is unknown, the effect fails.
- **Withdrawals never go below zero,** also where the plugin leaves that check to its callers. The default configuration of zEssentials allows a balance far below zero. The Vault and VaultUnlocked wrappers check the balance first for the same reason. MultiBank's overdraft is an exception, because the bank itself grants it.
- **Balances after a transaction are read again** in the Vault wrapper, since some economies answer with a wrong one.
- **Each adapter uses the thread its plugin needs.** EssentialsX, openeco and zEssentials (players in memory) are changed on the server thread, database plugins on async workers.
- **Native transfers are used if they are atomic and move exactly the amount:** MultiBank, TheNewEconomy, TotalEconomy and XConomy. The transfer of openeco is a payment between players with its own rules, so the default is used. RedisEconomy takes a tax on top of a withdrawal, which a refund includes.
- **Bank events of EzEconomy are fired by the adapter.** Its storage fires them on the server thread and blocks the caller, which deadlocks when the caller is awaited there.
- **Administrative paths are used for balances:** setting the balance of a frozen bank works, as with the plugins' own commands. Deleting a frozen bank is refused. Limits on the number of banks are not enforced, because the plugins only check them in their commands.
- **`KeyedLock` instead of locks per adapter.** ExcellentEconomy, PlayerPoints, RedisEconomy, BankAccounts and zEssentials (offline players) read a balance and write it back in separate steps, so two withdrawals at the same time could spend the same money. `KeyedLock` runs the transactions of one account one after another without blocking a thread. It is not built into `AbstractAccount`, because a lock held during a step on the server thread stalls when that thread awaits the same account.
- **zEssentials: a transaction of an offline player ends when the new balance is in the database.** The plugin always answers `true`, writes the balance later without telling when, and reads the old balance until then. There is no callback or event to wait for, so the adapter reads the balance every 20 ms with `Effect.repeatUntil`, for 10 seconds at most.
- **Dependencies come from the project's own Maven repository, otherwise from its Git repository.** JPM builds BankAccounts, openeco and TotalEconomy from source. These cannot be imported by JPM 0.39 and still come from JitPack or Modrinth: DecentHolograms (needs Spigot server jars that are not published), GHolo (its modules are named in the build script), EzEconomy (its source folder is set in the POM and ignored, which gives an empty jar), GroupManager (needs a PlaceholderAPI version that is not published), MultiBank (its Paper version is calculated in the build script) and RedisEconomy (compiles against a jar in its repository).
- **XConomy is only hooked from XConomy Reload 2.26.7 on.** The original XConomy has the same name, but writes balances without checking them in the database and has no transfer. It stays available through Vault. The adapter uses the classes behind `XConomyAPI`, because the API answers with one code for a missing account and a database error, and does not tell the new balance. It is not hooked while XConomy imports data, because the plugin does not open its database then.
- **XConomy comes from Modrinth,** because neither JitPack nor its own build publishes it.
- **Vault callers cannot reach a bank whose name several banks have.** Vault knows banks by name only, and picking one could move the money of someone else.

## Left out

- **BankPlus:** its only published version is called "Release", which cannot be pinned, and it has no license.
- **Banks of RedisEconomy:** they are broken in the plugin.
- **Paid plugins.**

## Consequences and known problems

- `jpm run integrity` tests every adapter against the real plugin. RedisEconomy and TotalEconomy get an empty Redis and MariaDB server that is stopped afterwards; the binaries come from Maven Central and only run on Linux with x86-64, elsewhere these profiles are skipped. TheNewEconomy does not start on Paper 26.4 yet. Its profile needs `--paper 26.3`. For Folia, see [ADR 26](0026-folia.md).
- ExcellentEconomy and TotalEconomy are compiled for Java 25. On an older Java version the plugins do not start, and ServiceIO does not load their adapters.
- RedisEconomy has no license file. zEssentials is CC BY-NC-ND. ServiceIO only compiles against them and ships none of their code.
- PlayerPoints saves with a delay. A withdrawal in that window can take more than the player has, which its own API shares.
- BankAccounts does not change balances atomically. The adapter serializes its own changes, but not those of the plugin's commands. Infinite accounts report the highest amount the database can hold.
- EzEconomy and BankAccounts log database errors and answer with nothing, so an outage can look like a missing account.
- EzEconomy, PlayerPoints and zEssentials create accounts on demand, so `exists()` is always `true`.
- Transactions of offline zEssentials players take about a quarter of a second each, and those of one player run one after another.
- RedisEconomy writes to Redis after it answered and does not report failures. For a moment, it does not know the owner of a new bank, and asking for it fails with an error inside the plugin.
- openeco runs database statements on the server thread if it is configured to treat the database as authoritative.
- openeco's API only tells that an amount cannot be stored since 1.8.0 (`isPersistableAmount`). On older versions, where that method is missing, the adapter counts the digits itself.
- openeco only returns whole pages of its ranking. The adapter asks for the smallest pages of which one contains all requested accounts, because two requests could see different rankings.
- If a listener cancels both the deposit and the refund of a transfer between openeco accounts, the sender stays debited and the effect fails, see [ADR 14](0014-economy-api.md). This needs an atomic transfer in openeco's API that moves exactly the amount, without the rules of `/pay`.
- EssentialsX's ranking has no timeout of its own; use `Effect.timeout`.
- XConomy stores balances as doubles. The adapter rounds them to the digits of the currency, and refuses amounts that a double cannot hold. XConomy itself cuts the error off when it loads a balance, so 0.29999999999999998 becomes 0.29.
- XConomy only ranks as many players as configured (10 by default), and the ranking can be incomplete for a moment while the plugin refreshes it.
- XConomy logs database errors when it loads accounts or transactions and answers with nothing, so an outage can look like a missing account or an empty history.
- XConomy's history does not contain balances that were set, because only the new balance is recorded. It needs MySQL, MariaDB or PostgreSQL.
- XConomy kicks online players whose account is deleted.
- TheNewEconomy's YAML storage forgets the owners of shared accounts. The adapter falls back to who has the ownership permission.
- Two economies whose Vault priorities are one step apart can end up in a different order in ServiceIO, because wrappers rank one step below the original.
