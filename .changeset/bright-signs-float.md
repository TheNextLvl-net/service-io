---
"plugin": major
"api": major
---

Make the hologram API small enough for every plugin to support it

- Lines are immutable values (`HologramLine.text`, `item`, `block`, `entity`) in a list that `editLines` and `setLines` change
- Changes are effects that can be run from any thread and tell whether something changed
- Saving, viewers, view permissions, pages and styles are features; `require` returns a feature or throws
- Lines can have an offset, a style and a view permission of their own (`withOffset`, `withStyle`, `withViewPermission`), which GHolo supports and DecentHolograms except for the style
- `HologramLine.paged` is a line that shows one page after the other, on plugins that have such lines; `canDisplay` tells whether they do
- `Clickable` calls a handler when a player clicks a hologram (DecentHolograms, HologramLib, AdvancedDisplays), and `ClickActions` are saved along with it (DecentHolograms)
- `PrivateHolograms` creates a hologram only certain players see (DecentHolograms, FancyHolograms, HologramLib, AdvancedDisplays)
- Styles include text opacity, glow color, view distance, line width and the shadow on the ground
- `HologramController.canDisplay` tells whether a plugin can show a list of lines
- Added support for GHolo, HologramLib, AdvancedDisplays and Illusion
- DecentHolograms supports view permissions, and players see holograms that are visible by default according to `canSee`
- FancyHolograms 3 requires at least `3.0.0-SNAPSHOT.100`
- FancyHolograms and DecentHolograms remove a hologram from disk when it is no longer persistent
- Removed `HologramCapability`, `LineType`, renaming and everything only one plugin has; use `unwrap` for that
