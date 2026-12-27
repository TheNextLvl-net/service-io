# 12. Unregistering wrappers with their original service

## Status

Accepted. [ADR 30](0030-wrapper-selection.md) replaces how it is decided which wrappers exist.

## Context

For every registered service, ServiceIO registers wrappers in the other API families. Unregistering the original service left its wrappers registered, so clients kept using a backend that was gone.

## Decision

`ServiceListener` records the wrappers it registers for each plugin. When a service they ask is unregistered, they are unregistered too. Paper fires unregister events after releasing its lock, so unregistering from the event handler is safe.

## Consequences and known problems

- The wrapper of a plugin's Vault permissions finds its chat whenever it was registered, and the chat of a plugin without permissions uses the best Vault permissions there are. Both remember what they found until a service changes ([ADR 29](0029-fast-paths.md)). Only the VaultUnlocked chat bridge of such a plugin keeps the permission service it was created with, for `Chat`'s deprecated permission methods.
- Wrappers for a provider registered again later are created anew; the old ones are not reused.
