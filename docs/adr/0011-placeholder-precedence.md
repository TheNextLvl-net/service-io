# 11. Placeholder pattern precedence and late providers

## Status

Accepted. Since version 3, it only applies to the placeholders of VaultUnlocked, see [27](0027-placeholder-api.md).

## Context

Placeholder resolvers were kept in a `HashMap`, and `%s` matches separators, so a parameter like `balance_currency_gold_world_nether` matched several patterns and the winner depended on hash order. Stores without a provider at startup were dropped from the expansion for good.

## Decision

- Patterns are ordered by length of their literal text (longest first), then by fewer wildcards, then by the pattern string. The first resolver that returns a value wins.
- All stores are kept in the expansion in registration order, and the expansion registers even if no store has a provider yet.

## Consequences

- Resolution is deterministic and prefers the most specific pattern.
- Literal length is a heuristic. Two patterns of equal literal length that both match still depend on the tie-break order.
- If the most specific resolver returns `null`, a broader pattern is tried and may interpret the parameter differently.
- The expansions are now registered even on servers without any matching service; they just resolve nothing.
