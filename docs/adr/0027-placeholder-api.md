# 27. The placeholder API of version 3

## Status

Accepted

## Context

A plugin that offers placeholders has to write an expansion for PlaceholderAPI and another one for MiniPlaceholders, and a plugin that shows text has to ask both. They differ in almost everything on the surface: `%name_value%` or `<name_value>`, strings or components, `OfflinePlayer` or `Audience`. What they can do is the same:

| Placeholders about | PlaceholderAPI         | MiniPlaceholders          |
| ------------------ | ---------------------- | ------------------------- |
| nobody             | yes, without a player  | yes, `globalPlaceholder`  |
| a player           | yes, also offline      | yes, only online          |
| two players        | yes, `Relational`      | yes, `RelationalAudience` |
| arguments          | the rest of the string | separated by colons       |

## Decision

- **An `Expansion` is defined once and registered as a service.** `ExpansionListener` hands every expansion to every `PlaceholderController`, so the order in which plugins are enabled does not matter, and Bukkit removes the expansion when its plugin is disabled.
- **`Placeholders` asks all controllers.** Like `Protection`, since both plugins can be installed at the same time and a text can use both formats.
- **Texts are MiniMessage.** Paper brings it, and a component can hold everything a string with color codes can. A controller prepares the text by adding its tags. PlaceholderAPI's controller first replaces its placeholders with tags of its own, so they also work inside gradients and hover texts.
- **`Placeholders.resolver` is for texts that something else parses,** such as translations. Tweaks needs it for its chat format, which is parsed for each viewer while the placeholders are about the sender. A controller therefore must not rely on the target of the text. PlaceholderAPI takes part with `<papi:player_name>`, since nobody can look for `%player_name%` in a text they do not see.
- **Values are inserted and never parsed.** A nickname or the name of a bank can contain tags, and parsing them would let players add click events to messages of others. Color codes in the values of PlaceholderAPI are applied, since they can only change the style.
- **`FormattedText` is the exception for text of administrators,** such as prefixes. PlaceholderAPI gets it as it was written, because its users expect that, and everyone else gets the parsed component.
- **Arguments are separated by colons in both plugins.** An underscore would be ambiguous, since names of placeholders contain them.
- **ServiceIO's own placeholders use the same API.** Those of VaultUnlocked stay an expansion of PlaceholderAPI, because they imitate one that exists there, with a format that has no names and arguments.

## Alternatives

- **Turning one plugin into an expansion of the other:** would only help where that plugin is installed, and an administrator can already do it.
- **Replacing placeholders in the parsed component,** as `PAPIComponents` does: a gradient has split the placeholder into single letters by then.
- **Resolving expansions without a placeholder plugin:** ServiceIO only connects plugins and does not become one.

## Consequences

- Without a placeholder plugin, placeholders stay in the text.
- MiniPlaceholders only knows online players, so its player placeholders stay in a text about an offline player.
- In the argument of a click event or an insertion, only `%placeholders%` are replaced, and only by values without quotes, colons, backslashes and angle brackets. Anything else could end the argument.
- MiniMessage tags in values of other PlaceholderAPI expansions are shown as text, for example in a prefix of LuckPerms. `<serviceio_prefix>` and `%serviceio_prefix%` apply them.
- `%serviceio_displayname%` and the formatted balances now contain color codes in PlaceholderAPI if the display name or the currency has colors.
- The first expansion with a name wins. ServiceIO logs a warning for the second one.
