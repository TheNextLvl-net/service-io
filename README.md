# ServiceIO – Full Replacement for Vault

ServiceIO connects plugins with each other: a shop with the economy, a chat plugin with the prefixes, a tree feller with
the claims on your server. It replaces Vault and VaultUnlocked, and covers much of what they do not: protection, block
logs, holograms, NPCs and placeholders.

[Download on Modrinth](https://modrinth.com/project/MNPyHOe7#download) ·
[For server admins](#for-server-admins) ·
[For developers](#for-developers) ·
[Supported plugins](#supported-plugins)

## For server admins

**Replace Vault without changing anything else.** Remove Vault or VaultUnlocked, add ServiceIO, restart. Plugins that ask
for either of them find ServiceIO instead, and everything registered through the old API keeps working. The
[few known exceptions](https://github.com/TheNextLvl-net/service-io/issues/62) are listed.

**Switch plugins without losing data.** `/service convert` copies accounts, banks, groups, prefixes, holograms and NPCs from
one plugin to another. Before it writes anything, it checks whether the new plugin can hold the data, and afterwards it
reports what could not be copied. The source is not changed.

```
/service convert economy <from> <to>
```

**See what is going on.** Is the shop using the right economy? Why does nobody have a prefix?

| Command            | What it does                                                                                                                  |
| ------------------ | ----------------------------------------------------------------------------------------------------------------------------- |
| `/service info`    | Lists the plugins that were found, by category                                                                                |
| `/service convert` | Copies data between two plugins of the same category: `economy`, `banks`, `permissions`, `holograms`, `characters` (the NPCs) |

**Plugins respect your claims and regions.** A plugin made for ServiceIO asks all your protection plugins at once, along with
the spawn protection of the server. Its author does not have to support yours in particular.

**Does not freeze the server.** Vault makes the server wait until an economy or permission plugin has loaded its data.
ServiceIO loads the data of all plugins it supports natively in the background, and plugins that use its API get the answer when it is there. What is in memory is as fast as with Vault.

[![100 balances from an economy that needs 1 ms for each freeze the server for 105 ms with Vault and VaultUnlocked, and for less than half a millisecond with ServiceIO. A permission check in memory takes 90 ns with all three.](https://raw.githubusercontent.com/TheNextLvl-net/service-io/main/docs/performance.svg)](https://thenextlvl.net/docs/serviceio/performance)

[All measurements, also where ServiceIO is not faster](https://thenextlvl.net/docs/serviceio/performance)

**Nothing extra to look after.** ServiceIO stores no balances, groups or claims of its own. Everything stays in the plugin
it came from, so you can remove ServiceIO again without losing data. It runs on Paper and Folia and brings placeholders for
PlaceholderAPI and MiniPlaceholders, such as `%serviceio_balance%` and `<serviceio_balance>`. In PlaceholderAPI, those of
VaultUnlocked work as well.

If a plugin does not recognize ServiceIO as Vault and is not on the list, please
[report it](https://github.com/TheNextLvl-net/service-io/issues/new?template=incompatible_plugin.yml).

## For developers

**One API instead of one hook per plugin.** Write against ServiceIO once, and your plugin works with every plugin in the
[table below](#supported-plugins), and with those that are added later.

**Ask every protection plugin with one line.** There is no standard for protection plugins, so the usual choice is between a
dozen hooks and fake events that other plugins count, log or pay for. This follows the plugins' own rules, and never sends a
message to the player:

```java
if (!Protection.canDestroy(player, block.getLocation())) return;
```

**Transactions that cannot freeze the server.** Many economies keep their data in a database. Reading and changing it is an
`Effect`: it runs when you tell it to, away from the main thread if the plugin needs that, and you choose where to continue.
Amounts are `BigDecimal`, and a refused transaction tells you why:

```java
Services.require(EconomyController.class).getAccount(player)
        .withdraw(price)
        .thenSync(result -> {
            if (result.successful()) giveItem(player);
            else player.sendMessage("Not bought: " + result.status());
            return result;
        })
        .fork();
```

**Placeholders for PlaceholderAPI and MiniPlaceholders at once.** Define yours once, and they work in both. Texts can use
the placeholders of both, and a value that a player chose cannot smuggle in a click event:

```java
Expansion.builder(plugin, "duels")
        .player("wins", (player, arguments) -> Component.text(getWins(player)))
        .build().register();

player.sendMessage(Placeholders.parse("<green>%player_name% won <duels_wins> times", player));
```

**No surprises.** Every plugin supports the core of its category. Everything else is a feature that you look up, instead of a
method that throws once a server uses another plugin:

```java
controller.getFeature(Leaderboard.class).ifPresent(this::showRichestPlayers);
```

Need something only one plugin has? `unwrap` returns its own object. Nullability is annotated everywhere.

**Little work to be supported.** If your plugin is an economy, a protection plugin or any of the others, implement the
controller of its category and call `Services.install(controller, ServicePriority.Normal)`. An economy or permission plugin
then also works with everything that uses Vault. Install
[ServiceIO-Diagnostics](https://github.com/TheNextLvl-net/service-io/blob/main/diagnostics/README.md) next to ServiceIO to check your implementation on a running server with
`/service-test`.

**You do not have to switch at once.** The interfaces of Vault and VaultUnlocked are included and lead to the same data, so
old and new code can live next to each other.

### Getting started

The latest version is on [repo.thenextlvl.net](https://repo.thenextlvl.net/#/releases/net/thenextlvl/service-io).

```kts
repositories {
    maven("https://repo.thenextlvl.net/releases")
}

dependencies {
    compileOnly("net.thenextlvl:service-io:<version>")
}
```

Depend on `ServiceIO` in your `paper-plugin.yml`, or on `Vault` in a `plugin.yml` if you only use its interfaces.

> [!NOTE]
> The examples are for ServiceIO 3, which is still in development. The reasons behind its design are in
> [docs/adr](https://github.com/TheNextLvl-net/service-io/blob/main/docs/adr/README.md).

## Supported plugins

| Category                      | Supported natively                                                                                                                                                                                                                            |
| ----------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Economy                       | EssentialsX, ExcellentEconomy, EzEconomy, openeco, PlayerPoints, RedisEconomy, TheNewEconomy, TotalEconomy, zEssentials                                                                                                                       |
| Banks                         | BankAccounts, EzEconomy, MultiBank, TheNewEconomy                                                                                                                                                                                             |
| Permissions, groups, prefixes | LuckPerms, GroupManager                                                                                                                                                                                                                       |
| Protection                    | WorldGuard, GriefPrevention, PlotSquared, Towny, RedProtect, SuperiorSkyblock2, Bolt, Skyllia, BentoBox, Residence, SimpleClaimSystem, LandClaimPlugin, Dominion, IridiumSkyblock, HuskClaims, HuskTowns, LWCX, the server's spawn protection |
| Block logs                    | CoreProtect, Prism, Hawkeye                                                                                                                                                                                                                   |
| Holograms                     | DecentHolograms, FancyHolograms, GHolo, HologramLib, AdvancedDisplays, Illusion                                                                                                                                                               |
| NPCs                          | Citizens, FancyNpcs, NPC-Plugin, ZNPCsPlus, CustomNPCs                                                                                                                                                                                        |
| Placeholders                  | PlaceholderAPI, MiniPlaceholders                                                                                                                                                                                                              |

- Every other economy, permission or chat plugin that supports Vault or VaultUnlocked works as well.
- BentoBox includes its game modes, such as BSkyBlock and AcidIsland, and WorldGuard includes ProtectionStones.
- Plugins can also bring support for ServiceIO themselves.

Is yours missing? [Ask for it](https://github.com/TheNextLvl-net/service-io/issues/new?template=plugin_support.yml).

---

[![Usage](https://faststats.dev/embed/default:efdf3cff-84d3-46c5-8591-95b89a1926ad:servers-and-players?w=1012)](https://faststats.dev/project/service-io)
