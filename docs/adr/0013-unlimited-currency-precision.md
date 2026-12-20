# 13. Unlimited currency precision

## Status

Accepted

## Context

Vault reports `-1` fractional digits for currencies whose amounts are never rounded. `CurrencyData` rejected negative values, so these currencies could not be exported or converted.

## Decision

`Currency.getFractionalDigits()` and `CurrencyData.fractionalDigits()` return an `OptionalInt`, empty for unlimited precision. `CurrencyData.of(...)` and the `fractionalDigits(...)` setter accept an `OptionalInt`; the `int` variants remain as shorthands. Negative values are still rejected. The wrappers map Vault's `-1` to empty, and the bridges map empty back to `-1`.

## Consequences

- Breaking API change for anyone implementing `Currency`; v3 is unreleased, so it ships with the major version.
- Providers that create currencies must handle an empty value.
