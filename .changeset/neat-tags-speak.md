---
"plugin": major
"api": major
---

Add an API for placeholders that works with PlaceholderAPI and MiniPlaceholders at once

- An `Expansion` defines the placeholders of a plugin once and offers them in every placeholder plugin that is installed, for nobody in particular, a player or two players, and with arguments
- `Placeholders.parse` replaces the placeholders of all placeholder plugins in a MiniMessage text. Tags in their values are not parsed
- `Placeholders.resolver` returns the placeholders as tags for texts that something else parses, such as translations. Those of PlaceholderAPI are available as `<papi:player_name>`
- The placeholders of ServiceIO are now available in MiniPlaceholders as well, such as `<serviceio_balance>` and `<serviceio_prefix>`, and `serviceio_version` is new
- `%serviceio_displayname%` and the formatted balances keep their colors in PlaceholderAPI
- `/service info placeholders` and `/service test placeholder`
