# 12. Unregistering wrappers with their original service

## Status

Accepted

## Context

For every registered service, ServiceIO registers wrappers in the other API families. Unregistering the original service left its wrappers registered, so clients kept using a backend that was gone.

## Decision

`ServiceListener` records the wrappers it registers per original provider object (identity). When that provider is unregistered, its wrappers are unregistered too. Paper fires unregister events after releasing its lock, so unregistering from the event handler is safe.

## Consequences and known problems

- If the same provider object is registered under several service types, unregistering one of them removes the wrappers for all of them.
- The wrapper of a plugin's Vault permissions looks its chat up on each call. The chat of a plugin without permissions uses the best Vault permissions at the time of the call. Only the VaultUnlocked chat bridge of such a plugin keeps the permission service it was created with, for `Chat`'s deprecated permission methods.
- Wrappers for a provider registered again later are created anew; the old ones are not reused.
