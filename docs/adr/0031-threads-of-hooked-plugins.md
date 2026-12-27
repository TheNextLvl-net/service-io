# 31. Plugins that are only hooked are called on the caller's thread

## Status

Accepted

## Context

ServiceIO supports some plugins natively. For those it knows which thread may read and change their data. All others are only known through the hook they register with Vault or VaultUnlocked. Neither API says which thread a hook may be called on, or whether it waits for a database.

## Decision

The wrappers of hooks run on the thread that runs the effect. They do not switch to the server thread or to another one.

## Alternatives

- **Always on the server thread:** right for most old plugins, but a slow one would freeze the server even if the caller took care not to do that. On Folia, there is no single server thread.
- **Always on another thread:** many hooks change Bukkit objects or unprotected maps. Data would be lost or damaged where it works today.
- **A setting for each plugin:** server owners cannot know the answer.

## Consequences

- A slow hook freezes the server if it is called on the server thread, as with Vault. Callers can use `Effect.async`, if they know that the plugin allows it.
- Changes of ServiceIO to the same account run one after another ([ADR 3](0003-account-locking.md)), but a hook that is not thread safe can still lose changes that its own plugin makes at the same time.
- A plugin that uses Vault gets the hook of the other plugin directly. ServiceIO is not involved and cannot protect it.
- Only native support or a controller of the plugin itself solves this, so popular plugins should get one.
