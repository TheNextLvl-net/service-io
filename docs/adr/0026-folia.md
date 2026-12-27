# 26. Folia is tested like Paper

## Status

Accepted

## Context

ServiceIO is marked as compatible with Folia, so the integrity check has to cover it. There is no Folia for 26.4 yet, and the bot of the check only speaks the protocol of the newest version.

## Decision

- **`jpm run integrity --folia`** runs the same scenarios on Folia. Plugins that do not support Folia are left out, and so are profiles that have none that do.
- **ViaVersion lets the bot join older servers.** It is installed when the server is not the one from `project.lock`.
- **Nothing is worked around.** Errors of a plugin on Folia stay visible as failures of the check.

## Consequences and known problems

Tested with Folia 26.3:

- AdvancedDisplays 1.7.3 cannot create most displays. It starts tasks with a period of 0 and teleports entities synchronously, both of which Folia refuses.
- Citizens cannot hide an NPC from players. It looks for a field of the server that Folia does not have.
- The location of an NPC of Citizens can be one tick old, because only the thread that owns its entity may read it.
- NPC-Plugin sometimes logs an error when it shows an NPC to a player who joins.
- EssentialsX, ExcellentEconomy, TheNewEconomy, TotalEconomy, BankAccounts, MultiBank, GroupManager, CustomNPCs, Illusion, GriefPrevention, PlotSquared, SuperiorSkyblock2, BentoBox, IridiumSkyblock, RedProtect, LWCX, HuskClaims, HuskTowns and Prism do not support Folia in the tested versions, so there is nothing to test.
- The check has one player in one region. Changes from several regions at the same time are not covered.
