package net.thenextlvl.service.providers.fancynpcs;

import de.oliver.fancynpcs.api.FancyNpcsPlugin;
import de.oliver.fancynpcs.api.NpcData;
import de.oliver.fancynpcs.api.actions.ActionTrigger;
import de.oliver.fancynpcs.api.actions.NpcAction.NpcActionData;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.thenextlvl.service.action.ClickAction;
import net.thenextlvl.service.action.ClickType;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * Translates between click actions and those of FancyNpcs, which does not tell whether a player sneaks.
 */
@NullMarked
final class FancyActions {
    private static final Map<ClickType, ActionTrigger> TRIGGERS = Map.of(
            ClickType.LEFT, ActionTrigger.LEFT_CLICK, ClickType.RIGHT, ActionTrigger.RIGHT_CLICK
    );

    private FancyActions() {
    }

    static Map<ClickType, List<ClickAction>> copy(final Map<ClickType, ? extends List<? extends ClickAction>> actions) {
        final var copy = new EnumMap<ClickType, List<ClickAction>>(ClickType.class);
        actions.forEach((type, list) -> {
            if (!list.isEmpty()) copy.put(type, List.copyOf(list));
        });
        return copy;
    }

    static @Unmodifiable Map<ClickType, List<ClickAction>> read(final NpcData data) {
        final var actions = new EnumMap<ClickType, List<ClickAction>>(ClickType.class);
        TRIGGERS.forEach((type, trigger) -> {
            final var list = Stream.of(ActionTrigger.ANY_CLICK, trigger).flatMap(
                    source -> data.getActions(source).stream()
                            .sorted(Comparator.comparingInt(NpcActionData::order))
            ).flatMap(action -> read(action).stream()).toList();
            if (!list.isEmpty()) actions.put(type, list);
        });
        return Map.copyOf(actions);
    }

    /**
     * Replaces all actions. They are translated first, so that nothing changes if one is not supported.
     */
    static boolean write(final NpcData data, final Map<ClickType, List<ClickAction>> actions) {
        for (final var type : List.of(ClickType.LEFT, ClickType.RIGHT)) {
            final var sneaking = actions.get(ClickType.of(type.isLeft(), true));
            if (sneaking != null && !sneaking.equals(actions.get(type)))
                throw new UnsupportedOperationException("FancyNpcs has no actions of their own for players who sneak");
        }
        final var written = new HashMap<ActionTrigger, List<NpcActionData>>();
        TRIGGERS.forEach((type, trigger) -> {
            final var list = actions.getOrDefault(type, List.of()).stream().map(FancyActions::write).toList();
            if (!list.isEmpty()) written.put(trigger, new ArrayList<>(IntStream.range(0, list.size())
                    .mapToObj(index -> new NpcActionData(index + 1, list.get(index).action(), list.get(index).value()))
                    .toList()));
        });
        final var before = new HashMap<>(data.getActions());
        before.keySet().removeIf(trigger -> trigger == ActionTrigger.CUSTOM);
        before.values().removeIf(List::isEmpty);
        if (written.equals(before)) return false;
        data.getActions(ActionTrigger.CUSTOM).stream().findFirst()
                .ifPresent(ignored -> written.put(ActionTrigger.CUSTOM, data.getActions(ActionTrigger.CUSTOM)));
        data.setActions(written);
        return true;
    }

    private static Optional<ClickAction> read(final NpcActionData action) {
        final var value = action.value() != null ? action.value() : "";
        return Optional.ofNullable(switch (action.action().getName()) {
            case "message" -> new ClickAction.Message(MiniMessage.miniMessage().deserialize(value));
            case "player_command" -> new ClickAction.PlayerCommand(value);
            case "console_command" -> new ClickAction.ConsoleCommand(value);
            case "send_to_server" -> new ClickAction.Connect(value);
            case "play_sound" -> Key.parseable(value)
                    ? new ClickAction.PlaySound(Sound.sound(Key.key(value), Sound.Source.MASTER, 1, 1))
                    : null;
            default -> null;
        });
    }

    private static NpcActionData write(final ClickAction action) {
        return switch (action) {
            case ClickAction.Message(final var text) -> data("message", MiniMessage.miniMessage().serialize(text));
            case ClickAction.PlayerCommand(final var command) -> data("player_command", command);
            case ClickAction.ConsoleCommand(final var command) -> data("console_command", command);
            case ClickAction.Connect(final var server) -> data("send_to_server", server);
            case ClickAction.PlaySound(final var sound) when sound.volume() == 1 && sound.pitch() == 1 ->
                    data("play_sound", sound.name().asString());
            default -> throw new UnsupportedOperationException("FancyNpcs does not have the action " + action);
        };
    }

    private static NpcActionData data(final String name, final String value) {
        return new NpcActionData(1, FancyNpcsPlugin.get().getActionManager().getActionByName(name), value);
    }
}
