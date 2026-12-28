# Architecture Decision Records

Each record describes one decision: the context it was made in, what was decided, and the trade-offs and known problems that come with it.

| ADR                                            | Title                                                          | Status   |
| ---------------------------------------------- | -------------------------------------------------------------- | -------- |
| [0001](0001-legacy-world-identification.md)    | Identifying worlds when bridging legacy APIs                   | Accepted |
| [0002](0002-vaultunlocked-currency-routing.md) | Currency routing for global VaultUnlocked accounts             | Accepted |
| [0003](0003-account-locking.md)                | Serializing balance updates across wrapper instances           | Accepted |
| [0004](0004-account-creation-contract.md)      | Failing account creation when the provider refuses             | Accepted |
| [0005](0005-synchronous-bridge-resolution.md)  | Synchronous account resolution in Vault bridges                | Accepted |
| [0006](0006-multi-world-fallback.md)           | Falling back to global scope                                   | Accepted |
| [0007](0007-vault-bank-wrapper.md)             | Wrapping Vault banks                                           | Accepted |
| [0008](0008-conversion-semantics.md)           | Conversion semantics                                           | Accepted |
| [0009](0009-reporting-problems.md)             | Reporting problems                                             | Accepted |
| [0010](0010-vaultunlocked-legacy-classes.md)   | Shipping the removed VaultUnlocked classes                     | Accepted |
| [0011](0011-effects.md)                        | Effects instead of futures                                     | Accepted |
| [0012](0012-diagnostics.md)                    | Diagnostics as scenarios with deadlines                        | Accepted |
| [0013](0013-provider-adapter-semantics.md)     | Provider adapter semantics                                     | Accepted |
| [0014](0014-economy-api.md)                    | The economy and bank API of version 3                          | Accepted |
| [0015](0015-economy-adapters.md)               | Economy and bank adapters                                      | Accepted |
| [0016](0016-permission-api.md)                 | The permission API of version 3                                | Accepted |
| [0017](0017-hologram-api.md)                   | The hologram API of version 3                                  | Accepted |
| [0018](0018-character-api.md)                  | The character API of version 3                                 | Accepted |
| [0019](0019-protection-api.md)                 | The protection API of version 3                                | Accepted |
| [0020](0020-block-log-api.md)                  | The block log API of version 3                                 | Accepted |
| [0021](0021-placeholder-api.md)                | The placeholder API of version 3                               | Accepted |
| [0022](0022-separate-diagnostics.md)           | The diagnostics are a plugin of their own                      | Accepted |
| [0023](0023-fast-paths.md)                     | Wrappers add next to nothing to a lookup                       | Accepted |
| [0024](0024-wrapper-selection.md)              | Wrappers only fill gaps                                        | Accepted |
| [0025](0025-threads-of-hooked-plugins.md)      | Plugins that are only hooked are called on the caller's thread | Accepted |
| [0026](0026-folia.md)                          | Folia is tested like Paper                                     | Accepted |
