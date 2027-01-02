package net.thenextlvl.service.plugin;

import dev.nonswag.effect.Effect;
import net.thenextlvl.service.action.ClickAction;
import net.thenextlvl.service.action.ClickType;
import net.thenextlvl.service.feature.Persistence;
import net.thenextlvl.service.hologram.Hologram;
import net.thenextlvl.service.hologram.HologramController;
import net.thenextlvl.service.hologram.HologramStyle;
import net.thenextlvl.service.hologram.feature.ClickActions;
import net.thenextlvl.service.hologram.feature.Styling;
import net.thenextlvl.service.hologram.line.HologramLine;
import net.thenextlvl.service.hologram.line.TextLine;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/**
 * Holograms in memory, which can be limited to text without click actions.
 */
public final class MemoryHolograms implements HologramController {
    private final Map<String, Hologram> holograms = new LinkedHashMap<>();
    private final Plugin plugin;
    private final boolean onlyText;

    public MemoryHolograms(final Plugin plugin, final boolean onlyText) {
        this.plugin = plugin;
        this.onlyText = onlyText;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "Memory";
    }

    @Override
    public Optional<Hologram> getHologram(final String name) {
        return Optional.ofNullable(holograms.get(name));
    }

    @Override
    public @Unmodifiable List<Hologram> getHolograms() {
        return List.copyOf(holograms.values());
    }

    @Override
    public boolean canDisplay(final List<? extends HologramLine> lines) {
        return !onlyText
                || lines.stream().allMatch(line -> line instanceof TextLine && line.settings().style() == null);
    }

    @Override
    public Effect<Hologram> createHologram(
            final String name, final Location location, final List<? extends HologramLine> lines
    ) {
        return Effect.of(() -> {
            if (!canDisplay(lines)) throw new UnsupportedOperationException();
            final var hologram = onlyText
                    ? new MemoryHologram(name, location, lines)
                    : new ClickableHologram(name, location, lines);
            if (holograms.putIfAbsent(name, hologram) != null) throw new IllegalArgumentException(name);
            return hologram;
        });
    }

    @Override
    public Effect<Boolean> deleteHologram(final Hologram hologram) {
        return Effect.of(() -> holograms.remove(hologram.getName(), hologram));
    }

    /**
     * Returns a hologram that does not belong to a controller.
     */
    static Hologram hologram(final String name, final Location location) {
        return new MemoryHologram(name, location, List.of());
    }

    private static class MemoryHologram implements Hologram, Styling, Persistence {
        private final String name;
        private Location location;
        private List<HologramLine> lines;
        private HologramStyle style = HologramStyle.DEFAULT;
        private boolean persistent;

        private MemoryHologram(final String name, final Location location, final List<? extends HologramLine> lines) {
            this.name = name;
            this.location = location.clone();
            this.lines = List.copyOf(lines);
        }

        @Override
        public String getName() {
            return name;
        }

        @Override
        public Location getLocation() {
            return location.clone();
        }

        @Override
        public Effect<Boolean> teleport(final Location location) {
            return Effect.of(() -> {
                final var changed = !this.location.equals(location);
                this.location = location.clone();
                return changed;
            });
        }

        @Override
        public List<HologramLine> getLines() {
            return lines;
        }

        @Override
        public Effect<Boolean> editLines(final Consumer<? super List<HologramLine>> change) {
            return Effect.of(() -> {
                final var before = lines;
                final var edited = new ArrayList<>(before);
                change.accept(edited);
                lines = List.copyOf(edited);
                return !before.equals(lines);
            });
        }

        @Override
        public boolean canSee(final Player player) {
            return true;
        }

        @Override
        public HologramStyle getStyle() {
            return style;
        }

        @Override
        public Effect<Boolean> editStyle(final UnaryOperator<HologramStyle> change) {
            return Effect.of(() -> {
                final var before = style;
                style = change.apply(before);
                return !before.equals(style);
            });
        }

        @Override
        public boolean isPersistent() {
            return persistent;
        }

        @Override
        public Effect<Boolean> setPersistent(final boolean persistent) {
            return Effect.of(() -> {
                final var changed = this.persistent != persistent;
                this.persistent = persistent;
                return changed;
            });
        }
    }

    private static final class ClickableHologram extends MemoryHologram implements ClickActions {
        private Map<ClickType, List<ClickAction>> actions = Map.of();

        private ClickableHologram(
                final String name, final Location location, final List<? extends HologramLine> lines
        ) {
            super(name, location, lines);
        }

        @Override
        public @Unmodifiable Map<ClickType, List<ClickAction>> getClickActions(final int page) {
            return actions;
        }

        @Override
        public Effect<Boolean> setClickActions(
                final int page, final Map<ClickType, ? extends List<? extends ClickAction>> actions
        ) {
            return Effect.of(() -> {
                final var before = this.actions;
                this.actions = actions.entrySet().stream().collect(
                        Collectors.toUnmodifiableMap(Map.Entry::getKey, entry -> List.copyOf(entry.getValue()))
                );
                return !before.equals(this.actions);
            });
        }
    }
}
