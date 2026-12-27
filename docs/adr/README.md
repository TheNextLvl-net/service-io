# Architecture Decision Records

Each record describes one decision: the context it was made in, what was decided, and the trade-offs and known problems that come with it.

| ADR                                            | Title                                                   | Status     |
| ---------------------------------------------- | ------------------------------------------------------- | ---------- |
| [0001](0001-legacy-world-identification.md)    | Identifying worlds when bridging legacy APIs            | Accepted   |
| [0002](0002-vaultunlocked-currency-routing.md) | Currency routing for global VaultUnlocked accounts      | Accepted   |
| [0003](0003-account-locking.md)                | Serializing balance updates across wrapper instances    | Accepted   |
| [0004](0004-scoped-account-deletion.md)        | World-scoped account deletion on VaultUnlocked          | Superseded |
| [0005](0005-account-creation-contract.md)      | Failing account creation when the provider refuses      | Accepted   |
| [0006](0006-economy-diagnostics.md)            | Disposable accounts in economy diagnostics              | Accepted   |
| [0007](0007-synchronous-bridge-resolution.md)  | Synchronous account resolution in Vault bridges         | Accepted   |
| [0008](0008-multi-world-fallback.md)           | Falling back to global scope                            | Accepted   |
| [0009](0009-vault-bank-wrapper.md)             | Wrapping Vault banks                                    | Accepted   |
| [0010](0010-conversion-semantics.md)           | Conversion semantics                                    | Accepted   |
| [0011](0011-placeholder-precedence.md)         | Placeholder pattern precedence and late providers       | Accepted   |
| [0012](0012-wrapper-lifecycle.md)              | Unregistering wrappers with their original service      | Accepted   |
| [0013](0013-unlimited-currency-precision.md)   | Unlimited currency precision                            | Accepted   |
| [0015](0015-reporting-problems.md)             | Reporting problems                                      | Accepted   |
| [0016](0016-vaultunlocked-legacy-classes.md)   | Shipping the removed VaultUnlocked classes              | Accepted   |
| [0017](0017-effects.md)                        | Effects instead of futures                              | Accepted   |
| [0018](0018-diagnostics.md)                    | Diagnostics as scenarios with deadlines                 | Accepted   |
| [0019](0019-provider-adapter-semantics.md)     | Provider adapter semantics found by the integrity check | Accepted   |
| [0020](0020-economy-api.md)                    | The economy and bank API of version 3                   | Accepted   |
| [0021](0021-economy-adapters.md)               | Economy and bank adapters                               | Accepted   |
| [0022](0022-permission-api.md)                 | The permission API of version 3                         | Accepted   |
| [0023](0023-hologram-api.md)                   | The hologram API of version 3                           | Accepted   |
| [0024](0024-character-api.md)                  | The character API of version 3                          | Accepted   |
| [0025](0025-protection-api.md)                 | The protection API of version 3                         | Accepted   |
| [0026](0026-block-log-api.md)                  | The block log API of version 3                          | Accepted   |
| [0027](0027-placeholder-api.md)                | The placeholder API of version 3                        | Accepted   |
| [0028](0028-separate-diagnostics.md)           | The diagnostics are a plugin of their own               | Accepted   |
| [0029](0029-fast-paths.md)                     | Wrappers add next to nothing to a lookup                | Accepted   |
| [0030](0030-wrapper-selection.md)              | Wrappers only fill gaps                                 | Accepted   |
