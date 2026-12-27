# 32. Folia is tested like Paper

## Status

Accepted

## Context

ServiceIO is marked as compatible with Folia, but was only tested on Paper. The integrity check could not run on Folia, because there is no version for 26.4 and its bot only speaks the protocol of the newest version.

## Decision

- **`jpm run integrity --folia`** runs the same scenarios on Folia. Plugins that do not support Folia are left out, and so are profiles that have none that do.
- **ViaVersion lets the bot join older servers.** It is installed when the server is not the one from `project.lock`. This also added a player to the profiles that need Paper 26.3.
- **Nothing is worked around.** Errors of a plugin on Folia stay visible as failures of the check.

## What it found

- The provider for Citizens read the location and the state of an NPC from its entity, which Folia only allows on the thread that owns it. It now asks Citizens, which knows both. The location can be one tick old.
- An NPC of Citizens that is created in a chunk without players was reported as a player, whatever its type. Citizens only remembers the type once the entity exists, so the provider sets it.

## Consequences and known problems

Tested with Folia 26.3:

- AdvancedDisplays 1.7.3 cannot create most displays. It starts tasks with a period of 0 and teleports entities synchronously, both of which Folia refuses.
- Citizens cannot hide an NPC from players. It looks for a field of the server that Folia does not have.
- NPC-Plugin sometimes logs an error when it shows an NPC to a player who joins.
- EssentialsX, ExcellentEconomy, TheNewEconomy, TotalEconomy, BankAccounts, MultiBank, GroupManager, CustomNPCs, Illusion, GriefPrevention, PlotSquared, SuperiorSkyblock2, BentoBox, IridiumSkyblock, RedProtect, LWCX, HuskClaims, HuskTowns and Prism do not support Folia in the tested versions, so there is nothing to test.
- The check has one player in one region. Changes from several regions at the same time are not covered.
