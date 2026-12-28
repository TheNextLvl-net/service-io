# 19. The protection API of version 3

## Status

Accepted

## Context

Plugins that change the world for a player, such as tree fellers, shops or spells, have to ask every protection plugin separately, or fire fake events and hope that nobody else reacts to them ([issue 38](https://github.com/TheNextLvl-net/service-io/issues/38)).

We compared the protection plugins that have an API and are free. TheNextLvl's Protect already has a `ProtectionService` that answers these questions, so its methods are the base.

| Plugin            | Build | Use blocks and entities | Attack          | Enter and leave | Areas with owners and members | Other entities than players    |
| ----------------- | ----- | ----------------------- | --------------- | --------------- | ----------------------------- | ------------------------------ |
| Protect           | yes   | yes                     | yes             | yes             | yes                           | yes                            |
| WorldGuard        | yes   | yes                     | yes             | yes             | yes                           | yes, by the region they are in |
| GriefPrevention   | yes   | yes, by trust           | yes             |                 | yes                           | like players nobody trusts     |
| Towny             | yes   | yes                     | yes             |                 | yes                           | like outsiders                 |
| PlotSquared       | yes   | yes                     | yes             | yes             | yes                           | like strangers                 |
| RedProtect        | yes   | yes                     | yes             | yes             | yes                           | by the flags of the region     |
| SuperiorSkyblock2 | yes   | yes                     | yes             | yes             | yes                           | like guests                    |
| Bolt              | break | yes, locked ones        | locked entities |                 |                               | only what is public            |
| Skyllia           | yes   | yes                     | yes             | enter           | yes                           | like visitors                  |
| BentoBox          | yes   | yes                     | yes             | enter           | yes                           | like visitors                  |
| Residence         | yes   | yes                     | yes             | enter           | yes                           | yes                            |
| SimpleClaimSystem | yes   | yes                     | yes             | enter           | yes                           | like visitors                  |
| LandClaimPlugin   | yes   | yes                     | yes             | enter           | yes                           | like visitors                  |
| Dominion          | yes   | yes                     | yes             | enter           | yes                           | like guests                    |
| IridiumSkyblock   | yes   | yes                     | yes             | enter           | yes                           | like visitors                  |
| HuskClaims        | yes   | yes                     | yes             | enter           | yes                           | yes                            |
| HuskTowns         | yes   | yes                     | yes             |                 | yes                           | yes                            |
| LWCX              | break | yes, locked ones        | locked entities |                 |                               | only what is public            |
| The server        | yes   | blocks                  | decorations     |                 | without owners                | like players without operator  |

## Decision

- **The questions are those of Protect's `ProtectionService`:** `canPlace`, `canDestroy`, `canEdit`, `canInteract`, `canInteractPhysical`, `canTrample`, `canShear`, `canAttack` and `canKnockback`. The narrow ones have a default that asks the closest general one, so a provider only has to implement six.
- **`Protection` asks all plugins.** A server often has several, such as WorldGuard for the spawn and GriefPrevention for the players. Asking only the one with the highest priority would allow what another forbids.
- **Answers are immediate and not effects.** Every plugin keeps what it needs in memory, and callers decide inside an event. The methods have to be called on the thread that owns the location.
- **The entity can be `null`** for something that nobody does, such as a machine. The answer is what everyone may do.
- **The plugin looks at the block that is at the location.** The type matters for doors, chests or farmland, and a parameter for it would be ignored by half of the plugins.
- **Players are never notified.** The caller knows what the player tried to do and can tell them once.
- **`Areas` and `Movement` are features.** LWCX has no areas, and only some plugins control who enters.
- **An `Area` has an ID, owners and members.** Shapes, flags, ranks and prices differ too much; use `unwrap` for the region, claim or town.
- **Providers use the same rules as the listeners of the plugin,** including its bypass permissions. ServiceIO adds no rules.
- **The spawn protection of the server is a provider as well,** registered with the lowest priority and without another plugin. The server refuses these actions before plugins see them, so an answer without it would be wrong close to the spawn.

## Alternatives considered

- **Firing fake events:** works with every plugin, but other plugins count, log or pay for blocks that were never broken.
- **A method with an action as an argument:** easy to extend, but every caller has to learn the list of actions, and a provider can silently miss a new one.
- **Creating areas:** the plugins need a shape, a price, an owner or a town. Nothing useful is left in common.

## Consequences and known problems

- GriefPrevention, Towny and LWCX only know players. GriefPrevention never lets other entities trample farmland.
- WorldGuard treats an entity as a member of the regions it stands in.
- Towny calls its own events for each question about a player, so plugins that change its answers are respected.
- LWCX only knows what is locked, so everything can be placed. A block can only be destroyed by someone who administrates its protection.
- LWCX looks up protections in its cache and falls back to its database.
- RedProtect stores names instead of UUIDs in offline mode, and its own name for regions of the server. Those owners and members are left out.
- PlotSquared is open source, and only its jar and support are sold. The integrity check builds it from a fixed commit, which needs git and Java 21.
- The checks of PlotSquared send messages to the player, so the provider repeats its rules. They were compared with its listeners on a server for plots, unclaimed plots, roads and other worlds, and have to be compared again when its rules change.
- Only claimed plots are areas.
- SuperiorSkyblock2 has a service that answers without messages and is used by its own listeners. When it refuses to let a player use a villager or a horse, it closes the inventory that the player has open.
- SuperiorSkyblock2 only protects entities other than players from players.
- Bolt only knows what is locked, like LWCX. Using a locked container needs its permission to interact and the one to open it.
- Skyllia only protects entities from players, and does not protect boats and minecarts at all. Shearing is using an entity.
- BentoBox protects the islands of all its game modes, such as BSkyBlock, AOneBlock, AcidIsland and CaveBlock, so they need no provider of their own.
- The checks of BentoBox need an event and send messages, so the provider repeats which flag belongs to which block and entity.
- Residence asks the flags of the world when a mob attacks a decoration itself, even inside of a residence.
- LandClaimPlugin asks for the permission of animals depending on what is held. The provider answers for an empty hand.
- The API of Dominion does not know the settings for the land outside of dominions for nobody, so everything is allowed there. Players get the right answer.
- IridiumSkyblock only protects entities from direct attacks by players, so arrows can hurt animals on every island. Version 4.1.10 does not start on Paper 26.4, because it looks for a class of Spigot that Paper removed.
- HuskClaims and HuskTowns can check an operation without a message. They share the listeners that decide which operation an event is, so their providers share that too. HuskClaims has no ids for claims, so they are identified by their world and corners.
- The spawn protection does nothing as long as the server has no operators. Paper can allow signs in it, but does not tell plugins, so signs are refused.
- The integrity check only covers land without protections. The answers inside of regions, claims, towns and locks were checked by hand with one of each, for nobody, a stranger, a creeper and a trusted player. Attacks between players were not, because the check only has one.
