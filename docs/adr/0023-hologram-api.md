# 23. The hologram API of version 3

## Status

Accepted

## Context

The hologram API described what TheNextLvl's Holograms can do. `Hologram` had around 25 methods to add and replace lines, a line was a mutable object with up to 30 properties, and pages were a kind of line. The other providers could implement only a part and answered the rest with `false` or a `CapabilityException`. Callers had to be on the right thread themselves, and a change of several properties was not one change.

We compared the hologram plugins that have an API:

| Plugin              | Lines of a hologram              | Saved              | Viewers | View permission | Style | Pages |
| ------------------- | -------------------------------- | ------------------ | ------- | --------------- | ----- | ----- |
| DecentHolograms     | text, item, block, entity, mixed | per hologram       | yes     | yes             |       | yes   |
| FancyHolograms 2, 3 | text, or one item, or one block  | per hologram       | yes     | fixed           | yes   |       |
| GHolo               | text, item, block, entity, mixed | always             |         | yes             | yes   |       |
| HologramLib         | text, or one item, or one block  | only from commands | yes     | write-only      | yes   |       |
| Holograms           | text, item, block, entity, mixed | per hologram       | yes     | yes             | yes   | yes   |

## Decision

- **Lines are values.** `HologramLine` is sealed: `TextLine`, `ItemLine`, `BlockLine` and `EntityLine`. A hologram has a list of them, and `editLines` changes that list like any other. One method replaces adding, inserting, replacing, removing, swapping and moving.
- **Text is a component,** which every plugin can show, instead of a string in the format of one plugin. `TextLine` flattens it, so lines that look the same are equal, and `split` makes one line for each line break.
- **`canDisplay` answers for a list of lines** whether a new hologram can show them. It is not a feature, because it depends on the combination: FancyHolograms shows an item or text but not both. Creating or changing a hologram with other lines fails with `UnsupportedOperationException` and changes nothing.
- **Everything not every plugin has is a feature** of the hologram, as in [ADR 22](0022-permission-api.md): `Persistence`, `Viewers`, `ViewPermission`, `Pages` and `Styling`. The capabilities of holograms are gone.
- **The style belongs to the hologram** and is one immutable `HologramStyle`, changed with `editStyle`. FancyHolograms and HologramLib have nothing smaller to style.
- **Changes are effects that switch to the region of the hologram themselves** and produce whether something changed. Reads answer from memory.
- **A new hologram is not saved** where the plugin leaves the choice, so that plugins that create theirs on each start leave nothing behind.
- **We added GHolo and HologramLib.** The others we looked at have no API (DisplayEntities), are closed source without a documented one (ez-hologram, axohologram, simple-holograms), or are used by very few servers (dHolograms, Pandora, jholograms).

Removed because the plugins do not share it: renaming, opacity of text, line width, offsets, glowing, view range, shadow and interpolation of displays, item transforms, permissions, viewers and styles of single lines, timed and random pages, and the players tracking a hologram. Use `unwrap` for the hologram of the plugin.

## Alternatives considered

- **Line objects with setters:** need a handle to a line, which gets stale when the lines change, and cannot be compared or reused for another hologram.
- **A builder for holograms:** `createHologram` with lines followed by features says the same without another type.
- **Text as MiniMessage strings:** DecentHolograms and HologramLib do not store them, and escaping would be left to callers.

## Consequences and known problems

- Every implementation has to be rewritten, including the one in TheNextLvl's Holograms.
- TheNextLvl's Holograms got pages for this API. It also has lines that cycle through pages of their own, which the API cannot describe: `getLines` returns the first page of such a line, and a conversion copies only that. The line keeps its pages until it is changed itself. A style is read from the first line and set for all of them.
- DecentHolograms keeps the type, enchantment glint, skull and custom model data of an item, GHolo only its type. FancyHolograms, DecentHolograms and GHolo keep only the type of a block. `getLines` returns what was kept.
- DecentHolograms has text with colors and decorations only. Fonts, hover and click events are lost, and an `&` followed by a color code in text becomes a color.
- GHolo stores the block light but not the sky light, which is always 15. It writes to its database on the thread that owns the hologram.
- HologramLib does not save holograms created with ServiceIO. It saves those from its commands, but not what ServiceIO changes about them. Its view permission can only be set, not read, so there is no `ViewPermission`.
- DecentHolograms 2.10.2 does not enable on Minecraft 26.4, so the integrity check covers it with `--paper 26.3`, where its bot cannot join and the scenario with a player is skipped.
