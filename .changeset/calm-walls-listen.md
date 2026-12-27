---
"plugin": major
"api": major
---

Add an API for protection plugins and one for block logs

- `Protection` asks all installed protection plugins at once whether an entity can place, destroy, use, step on, shear, attack or knock back something, or enter and leave an area. It never sends messages to players
- `ProtectionController` answers for one plugin; its areas with owners and members (`Areas`) and its rules for entering and leaving (`Movement`) are features
- Support for WorldGuard, GriefPrevention, PlotSquared, Towny, RedProtect, SuperiorSkyblock2, Bolt, Skyllia, BentoBox, Residence, SimpleClaimSystem, LandClaimPlugin, Dominion, IridiumSkyblock, HuskClaims, HuskTowns and LWCX
- Support for the spawn protection of the server (`spawn-protection` in the `server.properties`)
- `BlockLogController` looks up who placed, destroyed, deposited or withdrew what; logging blocks (`Recording`) and items (`ContainerRecording`) and undoing changes (`Rollback`) are features
- An `Actor` is a player or an entity with a UUID, a plugin, or a name for everything else, such as fire
- Support for CoreProtect, Prism and Hawkeye
- `/service info protections`, `/service info block-logs`, `/service test protection` and `/service test block-log`
