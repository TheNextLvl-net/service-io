---
"plugin": major
"api": major
---

Make the hologram API small enough for every plugin to support it

- Lines are immutable values (`HologramLine.text`, `item`, `block`, `entity`) in a list that `editLines` and `setLines` change
- Changes are effects that can be run from any thread and tell whether something changed
- Saving, viewers, view permissions, pages and styles are features; `require` returns a feature or throws
- `HologramController.canDisplay` tells whether a plugin can show a list of lines
- Added support for GHolo and HologramLib
- DecentHolograms supports view permissions, and players see holograms that are visible by default according to `canSee`
- FancyHolograms and DecentHolograms remove a hologram from disk when it is no longer persistent
- Removed `HologramCapability`, `LineType`, paged lines, renaming and everything only one plugin has; use `unwrap` for that
