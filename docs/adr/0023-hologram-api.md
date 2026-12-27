# 23. The hologram API of version 3

## Status

Accepted

## Context

The hologram API described what TheNextLvl's Holograms can do. `Hologram` had around 25 methods to add and replace lines, a line was a mutable object with up to 30 properties, and pages were a kind of line. The other providers could implement only a part and answered the rest with `false` or a `CapabilityException`. Callers had to be on the right thread themselves, and a change of several properties was not one change.

We compared the hologram plugins that have an API:

| Plugin              | Lines of a hologram              | Saved              | Viewers | View permission | Style | Pages |
| ------------------- | -------------------------------- | ------------------ | ------- | --------------- | ----- | ----- |
| AdvancedDisplays    | text, or one item, block, entity | when created       | yes     | write-only      | yes   |       |
| DecentHolograms     | text, item, block, entity, mixed | per hologram       | yes     | yes             |       | yes   |
| FancyHolograms 2, 3 | text, or one item, or one block  | per hologram       | yes     | fixed           | yes   |       |
| GHolo               | text, item, block, entity, mixed | always             |         | yes             | yes   |       |
| HologramLib         | text, or one item, or one block  | only from commands | yes     | write-only      | yes   |       |
| Illusion            | text, item, mixed                | always             | yes     |                 |       |       |
| Holograms           | text, item, block, entity, mixed | per hologram       | yes     | yes             | yes   | yes   |

## Decision

- **Lines are values.** `HologramLine` is sealed: `TextLine`, `ItemLine`, `BlockLine`, `EntityLine` and `PagedLine`. A hologram has a list of them, and `editLines` changes that list like any other. One method replaces adding, inserting, replacing, removing, swapping and moving.
- **Text is a component,** which every plugin can show, instead of a string in the format of one plugin. `TextLine` flattens it, so lines that look the same are equal, and `split` makes one line for each line break.
- **`canDisplay` answers for a list of lines** whether a new hologram can show them. It is not a feature, because it depends on the combination: FancyHolograms shows an item or text but not both. Creating or changing a hologram with other lines fails with `UnsupportedOperationException` and changes nothing.
- **Everything not every plugin has is a feature** of the hologram, as in [ADR 22](0022-permission-api.md): `Persistence`, `Viewers`, `ViewPermission`, `Pages` and `Styling`. The capabilities of holograms are gone.
- **The style belongs to the hologram** and is one immutable `HologramStyle`, changed with `editStyle`. It has every property at least two plugins share. Plugins ignore what they do not have, so `getStyle` tells what was kept.
- **A line can have settings of its own:** an offset, a style that replaces the one of the hologram, and a view permission. GHolo and Holograms have all three, DecentHolograms has no style. FancyHolograms and HologramLib show all lines with one entity and have none. `canDisplay` answers for settings too, and a conversion leaves out what the target does not have and warns about it.
- **ServiceIO only wraps what a plugin has.** It does not imitate missing features and saves nothing itself. Paged lines are the example: ServiceIO could turn the pages of a line on a timer, but then it would have to save them next to the plugin, which only knows the page it shows, and both would disagree as soon as someone edits the hologram with the plugin. So only plugins with such lines display a `PagedLine`, which are TheNextLvl's Holograms and AdvancedDisplays, and `canDisplay` tells. The pages of a whole hologram, which players turn, are `Pages`.
- **Clicks are two features.** `Clickable` runs code of a plugin and is not saved. `ClickActions` are saved and belong to a page, as in DecentHolograms. They have only the actions DecentHolograms and Holograms share; cost, cooldown and chance stay in Holograms.
- **A hologram for certain players is created as such.** Creating one and hiding it afterwards shows it to everyone for a moment. `PrivateHolograms` is a feature of the controller, because it has to be known before there is a hologram.
- **There is no text for each player.** Only HologramLib and Holograms could do that with one hologram; the others would need one for each player. Placeholders of PlaceholderAPI already differ between players in all of them, and `PrivateHolograms` covers the rest.
- **Changes are effects that switch to the region of the hologram themselves** and produce whether something changed. Reads answer from memory.
- **A new hologram is not saved** where the plugin leaves the choice, so that plugins that create theirs on each start leave nothing behind.
- **We added GHolo, HologramLib, AdvancedDisplays and Illusion.** The APIs of the last two only know what the asking plugin created: they cannot list holograms, and Illusion does not name or save them. The providers therefore use the classes behind their commands, which can change without notice. Illusion continues HolographicDisplays, which no longer supports new versions of the game. The others we looked at have no API (DisplayEntities), are closed source without a documented one (ez-hologram, axohologram, simple-holograms), or are used by very few servers (dHolograms, Pandora, jholograms).

Removed because the plugins do not share it: renaming, interpolation and rotation of displays, item transforms, viewers of single lines, pages in random order, and the players tracking a hologram. Use `unwrap` for the hologram of the plugin.

## Alternatives considered

- **Line objects with setters:** need a handle to a line, which gets stale when the lines change, and cannot be compared or reused for another hologram.
- **A builder for holograms:** `createHologram` with lines followed by features says the same without another type.
- **Text as MiniMessage strings:** DecentHolograms and HologramLib do not store them, and escaping would be left to callers.

## Consequences and known problems

- DecentHolograms makes every hologram clickable while anyone listens to its click event, which puts invisible entities in front of players. ServiceIO only listens while there is a handler.
- DecentHolograms and HologramLib do not tell which line was clicked. FancyHolograms and GHolo have no clicks on holograms in their API.
- DecentHolograms only plays sounds of the game, without a source.
- Every implementation has to be rewritten, including the one in TheNextLvl's Holograms.
- TheNextLvl's Holograms got pages for this API, and paged lines are its own, so each player has a page of their own there. It only has styles of lines. The style of a hologram is remembered until a restart, after which it is that of the first line. Click actions belong to lines as well: all lines of a page get them, and a page without lines keeps none.
- DecentHolograms keeps the type, enchantment glint, skull and custom model data of an item, GHolo only its type. FancyHolograms, DecentHolograms and GHolo keep only the type of a block. `getLines` returns what was kept.
- DecentHolograms has text with colors and decorations only. Fonts, hover and click events are lost, and an `&` followed by a color code in text becomes a color.
- The type of the glow color in FancyHolograms 3 is part of FancyLib, which FancyNpcs has a copy of as well. Linking to it fails on servers with both, so the provider uses reflection for it. It has only 16 glow colors, and the closest one is used.
- HologramLib 2.1.1 swaps red and blue of a glow color. The provider checks what was stored and swaps them before if necessary.
- GHolo stores the block light but not the sky light, which is always 15. It writes to its database on the thread that owns the hologram.
- HologramLib does not save holograms created with ServiceIO. It saves those from its commands, but not what ServiceIO changes about them. Its view permission can only be set, not read, so there is no `ViewPermission`.
- DecentHolograms 2.10.2 does not enable on Minecraft 26.4, so the integrity check covers it with `--paper 26.3`, where its bot cannot join and the scenario with a player is skipped.
- AdvancedDisplays 1.7.3 gives every plugin the displays of the first one that asks for its API, and the saved ones of the others never load. ServiceIO does not ask, but registers its own displays, so it is never the first. It finds the displays of all plugins and those from commands.
- AdvancedDisplays decides whether a display is saved when it is created, so holograms created with ServiceIO are gone after a restart, as with HologramLib. Changes to those from commands are saved. A display cannot move to another world or change from text to an item. All players see the same page of a paged line. They always have a brightness.
- AdvancedDisplays has one click handler for each display, which replaces the actions from its file. The provider runs both.
- AdvancedDisplays and Illusion describe text with codes. Lines that do not change keep their description, such as a gradient, an animation or a placeholder. In a changed line, an `&` followed by a color code becomes a color, and Illusion loses fonts, hover and click events.
- Illusion saves every hologram, but not who sees it. It clears its click handlers with every change and does not tell which button was clicked, so there is no `Clickable`.
- Illusion has no releases to download, only snapshots in a repository. JPM can build neither Illusion nor AdvancedDisplays from Git.
- Illusion does not support Minecraft 26.4 yet, so the integrity check covers it on Paper 26.3 together with CustomNPCs.
