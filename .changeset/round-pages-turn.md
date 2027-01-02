---
"plugin": patch
---

Fix cached balances, large amounts and rankings of openeco

- The cached balance is empty for a currency of another economy that has the same id
- Amounts that only become too large for openeco when they are rounded are formatted instead of throwing
- Parts of the ranking deep down no longer load all accounts before them
