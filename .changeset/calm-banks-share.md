---
"plugin": major
"api": major
---

Rework the economy and bank API and support more plugins directly

- Balances and transactions are effects, amounts are `BigDecimal`, and a refused transaction tells the reason
- Transfers between any two accounts and banks, with a refund if the target refuses
- Optional abilities such as rankings, transaction histories and bank members are looked up with `getFeature`
- Native support for EssentialsX, ExcellentEconomy, EzEconomy, openeco, PlayerPoints, RedisEconomy, TheNewEconomy, TotalEconomy, zEssentials, BankAccounts and MultiBank
- The economies of EssentialsX and PlayerPoints are called `Essentials` and `PlayerPoints`, so `/service convert` needs no quotes for them
- Removed balances per world and the creation of currencies, including the economy and bank placeholders with a world
- `%serviceio_banks%` lists the banks of the player instead of every bank
