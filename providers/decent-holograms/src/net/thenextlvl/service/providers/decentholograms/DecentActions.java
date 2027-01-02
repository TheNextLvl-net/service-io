package net.thenextlvl.service.providers.decentholograms;

import eu.decentsoftware.holograms.api.actions.Action;
import eu.decentsoftware.holograms.api.actions.ActionType;
import eu.decentsoftware.holograms.api.holograms.HologramPage;
import eu.decentsoftware.holograms.api.utils.location.LocationUtils;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.sound.Sound.Source;
import net.thenextlvl.service.action.ClickAction;
import net.thenextlvl.service.action.ClickType;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Translates between click actions and those of a page of DecentHolograms.
 */
@NullMarked
final class DecentActions {
    private DecentActions() {
    }

    static Map<ClickType, List<ClickAction>> copy(final Map<ClickType, ? extends List<? extends ClickAction>> actions) {
        final var copy = new EnumMap<ClickType, List<ClickAction>>(ClickType.class);
        actions.forEach((type, list) -> {
            if (!list.isEmpty()) copy.put(type, List.copyOf(list));
        });
        return copy;
    }

    static @Unmodifiable Map<ClickType, List<ClickAction>> read(final HologramPage page) {
        final var actions = new EnumMap<ClickType, List<ClickAction>>(ClickType.class);
        for (final var type : ClickType.values()) {
            final var list = page.getActions(decent(type)).stream()
                    .flatMap(action -> read(page, action).stream())
                    .toList();
            if (!list.isEmpty()) actions.put(type, list);
        }
        return Map.copyOf(actions);
    }

    /**
     * Replaces the actions of a page. All of them are translated first, so that nothing changes if one is not supported.
     */
    static boolean write(final HologramPage page, final Map<ClickType, List<ClickAction>> actions) {
        final var written = new EnumMap<ClickType, List<Action>>(ClickType.class);
        actions.forEach((type, list) -> written.put(type, list.stream().map(action -> write(page, action)).toList()));
        final var unchanged = Arrays.stream(ClickType.values()).allMatch(type -> page.getActions(decent(type)).stream()
                .map(Action::toString).toList()
                .equals(written.getOrDefault(type, List.of()).stream().map(Action::toString).toList()));
        if (unchanged) return false;
        for (final var type : ClickType.values()) {
            page.clearActions(decent(type));
            written.getOrDefault(type, List.of()).forEach(action -> page.addAction(decent(type), action));
        }
        return true;
    }

    private static eu.decentsoftware.holograms.api.actions.ClickType decent(final ClickType type) {
        return eu.decentsoftware.holograms.api.actions.ClickType.valueOf(type.name());
    }

    private static Optional<ClickAction> read(final HologramPage page, final Action action) {
        final var data = action.getData() == null ? "" : action.getData();
        final var name = page.getParent().getName();
        return Optional.ofNullable(switch (action.getType().getName()) {
            case "MESSAGE" -> new ClickAction.Message(DecentLines.readText(data));
            case "COMMAND" -> data.startsWith("/") ? new ClickAction.PlayerCommand(data.substring(1)) : null;
            case "CONSOLE" -> new ClickAction.ConsoleCommand(data);
            case "CONNECT" -> new ClickAction.Connect(data);
            case "TELEPORT" -> teleport(page, data);
            case "SOUND" -> sound(data);
            case "NEXT_PAGE" -> data.isEmpty() || data.equals(name) ? new ClickAction.NextPage() : null;
            case "PREV_PAGE" -> data.isEmpty() || data.equals(name) ? new ClickAction.PreviousPage() : null;
            case "PAGE" -> page(data.startsWith(name + ":") ? data.substring(name.length() + 1) : data);
            default -> null;
        });
    }

    private static @Nullable ClickAction page(final String number) {
        return number.matches("[1-9]\\d{0,8}") ? new ClickAction.ShowPage(Integer.parseInt(number) - 1) : null;
    }

    private static @Nullable ClickAction teleport(final HologramPage page, final String data) {
        final var parts = data.split(":").length;
        final var world = page.getParent().getLocation().getWorld();
        // jpm-ignore lint/suspicious/ObsoleteApiUsage: see docs/adr/0001-legacy-world-identification.md
        final var location = LocationUtils.asLocation(parts == 3 || parts == 5 ? world.getName() + ":" + data : data);
        return location != null && location.getWorld() != null ? new ClickAction.Teleport(location) : null;
    }

    private static @Nullable ClickAction sound(final String data) {
        final var parts = data.split(":", 3);
        try {
            final var name = parts[0].replace('.', '_');
            final var sounds = RegistryAccess.registryAccess().getRegistry(RegistryKey.SOUND_EVENT);
            final var key = sounds.stream()
                    .map(sounds::getKey)
                    .filter(Objects::nonNull)
                    .filter(sound -> sound.getKey().replace('.', '_').equalsIgnoreCase(name))
                    .findFirst().orElse(null);
            if (key == null) return null;
            final var volume = parts.length == 3 ? Float.parseFloat(parts[1]) : 1;
            final var pitch = parts.length == 3 ? Float.parseFloat(parts[2]) : 1;
            return new ClickAction.PlaySound(Sound.sound(key, Source.MASTER, volume, pitch));
        } catch (final IllegalArgumentException e) {
            return null;
        }
    }

    private static Action write(final HologramPage page, final ClickAction action) {
        final var name = page.getParent().getName();
        return switch (action) {
            case ClickAction.Message(final var text) -> new Action(ActionType.MESSAGE, DecentLines.writeText(text));
            case ClickAction.PlayerCommand(final var command) -> new Action(ActionType.COMMAND, "/" + command);
            case ClickAction.ConsoleCommand(final var command) -> new Action(ActionType.CONSOLE, command);
            case ClickAction.Connect(final var server) -> new Action(ActionType.CONNECT, server);
            // jpm-ignore lint/suspicious/ObsoleteApiUsage: see docs/adr/0001-legacy-world-identification.md
            case ClickAction.Teleport(final var target) -> new Action(ActionType.TELEPORT, target.getWorld().getName()
                    + ":" + target.getX() + ":" + target.getY() + ":" + target.getZ() + ":" + target.getYaw() + ":"
                    + target.getPitch());
            case ClickAction.PlaySound(final var sound) -> {
                final var constant = sound.name().asString().equals("minecraft:" + sound.name().value())
                        ? sound.name().value().toUpperCase(Locale.ROOT).replace('.', '_')
                        : "";
                if (sound(constant) == null)
                    throw new UnsupportedOperationException(
                            "DecentHolograms only plays sounds of the game, not " + sound.name()
                    );
                yield new Action(ActionType.SOUND, constant + ":" + sound.volume() + ":" + sound.pitch());
            }
            case ClickAction.NextPage() -> new Action(ActionType.NEXT_PAGE, name);
            case ClickAction.PreviousPage() -> new Action(ActionType.PREV_PAGE, name);
            case ClickAction.ShowPage(final var index) -> new Action(ActionType.PAGE, name + ":" + (index + 1));
        };
    }
}
