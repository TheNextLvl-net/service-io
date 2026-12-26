# 13. Unlimited currency precision

## Status

Accepted

## Context

Vault reports `-1` fractional digits for currencies whose amounts are never rounded. The API had no value for that.

## Decision

`Currency.getFractionalDigits()` returns an `OptionalInt`, empty for unlimited or unknown precision. `Currency.round` leaves amounts of such currencies unchanged. The wrappers map Vault's `-1` to empty, and the bridges map empty back to `-1`.

## Consequences

- Breaking API change for anyone implementing `Currency`; v3 is unreleased, so it ships with the major version.
- Consumers must handle an empty value.
