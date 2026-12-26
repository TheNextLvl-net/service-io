# 10. Conversion semantics

## Status

Accepted

## Context

`/service convert` copies data between two providers. It used to report success before destination work finished, hid failures, copied only some currencies, raced on account creation, and silently skipped or lost data.

## Decision

- **Preflight:** before writing anything, converters check for data the target cannot hold and record it as blockers. If there are any, nothing is written and the sender gets the list. Checks:
  - economy and banks: currencies that do not exist in the target; several currencies that would end up in the same target currency; banks when the target cannot create them;
  - permissions: groups, prefixes and suffixes when the target does not support them;
  - holograms: lines the target cannot display (`canDisplay`), such as an item between lines of text on FancyHolograms;
  - characters: non-player characters when the target lacks `NON_PLAYER_ENTITIES`.
- **Items are isolated:** each account, bank, group, player, hologram and character is converted on its own. A failure is recorded with its cause and the remaining items are still converted.
- **Losses are warnings:** a setter that reports failure, or a value that reads back differently from the source, is recorded as a warning naming the item and the value. Items that already exist in a hologram or character target are skipped with a warning.
- **Results:** the command reports success, success with warnings, or incomplete (failures), and logs every warning and failure. At most 5 details are sent to the sender.
- Every conversion is a lazy effect (see [ADR 17](0017-effects.md)) that completes only after all destination work. `/service convert` runs it with `fork()`; the items run with `Effect.all`, each wrapped so that its failure is recorded instead of failing the conversion.
- Groups are created first, then filled, including the groups they inherit, then the players are converted.
- What is set for a world only is converted for that world: converters read a user or group without a world, then in each loaded world, and copy the difference.
- The prefix of a player is not copied if one of their groups has the same and the source does not tell which prefixes are the player's own (`PrefixPriorities`), because it is probably inherited.
- Each economy account is created if the target supports it, then every currency is copied. Banks copy every currency too. A balance with more digits than the target currency is rounded with a warning.
- Currencies are matched by name. If the source default currency is missing in the target, it maps to the target default (reported as a warning before writing); any other missing currency blocks the conversion.
- Failures before the conversion runs, including sending the start message, and an interruption of the conversion (for example when the plugin is disabled) still release the conversion lock, which is released in an `ensuring` finalizer.
- Hologram and character conversions run their preflight on the server thread (`Effect.sync`, the global region on Folia) and convert each item in the region that owns its location: hologram effects switch there themselves (see [ADR 23](0023-hologram-api.md)), characters are converted with `PaperEffects.region`, those without a location on the global region. Economy, bank and permission conversions do not switch threads themselves; their steps run wherever the providers' effects end.

## Consequences and known problems

- Pages, style, view permission and viewers of a hologram are lost with a warning if the target does not have the feature. Whether it has `Pages` is only known once the first hologram exists there, so this cannot block the conversion. If the target does not tell whether it saves holograms, there is one warning for all of them. Only viewers who are online are converted.
- A bank is left out with a warning if its owner already has one with that name in the target, so that converting twice does not duplicate money. A bank whose balance failed to copy has to be deleted before trying again.
- There is no rollback. Items converted before a failure stay in the target; a partially converted item (e.g. a hologram whose third line failed) stays partially converted.
- Currencies have to be created in the target by hand before converting an economy with several currencies.
- Read-back comparisons warn whenever a provider normalizes a value (e.g. reformats text, clamps a range), even if nothing meaningful was lost.
- Hologram and character conversions used to run on an asynchronous thread, so providers that require the main thread for entity operations failed every item. They now run on the region that owns the item's location, which is the main thread on Paper. The source and the new item share that location, so both are read and written there; a character without a location is converted on the global region, which on Folia does not own any entity.
- A conversion runs once per command; its report collects the problems of every run, so the same converter must not be run twice.
- Metadata of users and groups is not converted, because the API cannot list it.
- Permissions, groups and prefixes set for a world that is not loaded are not converted, and temporary ones become permanent.
- The weight of a group is lost with a warning if the target has none.
