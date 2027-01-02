package net.thenextlvl.service.providers.illusion;

import dev.nonswag.effect.Effect;
import me.filoghost.holographicdisplays.api.Position;
import me.filoghost.holographicdisplays.api.hologram.VisibilitySettings;
import me.filoghost.holographicdisplays.api.hologram.VisibilitySettings.Visibility;
import me.filoghost.holographicdisplays.plugin.HolographicDisplays;
import me.filoghost.holographicdisplays.plugin.event.InternalHologramChangeEvent.ChangeType;
import me.filoghost.holographicdisplays.plugin.internal.hologram.InternalHologram;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.feature.Viewers;
import net.thenextlvl.service.hologram.Hologram;
import net.thenextlvl.service.hologram.line.HologramLine;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@NullMarked
record IllusionHologram(HolographicDisplays plugin, InternalHologram hologram) implements Hologram, Viewers {
    @Override
    public String getName() {
        return hologram.getName();
    }

    @Override
    public Location getLocation() {
        return hologram.getPosition().toLocation();
    }

    /**
     * {@inheritDoc}
     * <p>
     * Holograms of Illusion always face the player and have no rotation.
     */
    @Override
    public Effect<Boolean> teleport(final Location location) {
        final var target = location.clone();
        return change(() -> {
            final var before = getLocation();
            if (target.getWorld().equals(before.getWorld()) && target.toVector().equals(before.toVector()))
                return false;
            hologram.setPosition(Position.of(target));
            plugin.getInternalHologramEditor().saveChanges(hologram, ChangeType.EDIT_POSITION);
            return true;
        });
    }

    @Override
    public @Unmodifiable List<HologramLine> getLines() {
        return IllusionLines.read(hologram);
    }

    @Override
    public Effect<Boolean> editLines(final Consumer<? super List<HologramLine>> change) {
        return change(() -> {
            final var before = getLines();
            final var lines = new ArrayList<>(before);
            change.accept(lines);
            if (lines.equals(before)) return false;
            hologram.setLines(IllusionLines.write(IllusionLines.known(hologram), lines));
            plugin.getInternalHologramEditor().saveChanges(hologram, ChangeType.EDIT_LINES);
            return true;
        });
    }

    @Override
    public boolean canSee(final Player player) {
        return visibility().isVisibleTo(player);
    }

    @Override
    public boolean isVisibleByDefault() {
        return visibility().getGlobalVisibility() == Visibility.VISIBLE;
    }

    /**
     * {@inheritDoc}
     * <p>
     * Illusion does not save this, so everyone sees the hologram again after a restart.
     */
    @Override
    public Effect<Boolean> setVisibleByDefault(final boolean visible) {
        return change(() -> {
            if (visible == isVisibleByDefault()) return false;
            visibility().clearIndividualVisibilities();
            visibility().setGlobalVisibility(visible ? Visibility.VISIBLE : Visibility.HIDDEN);
            return true;
        });
    }

    @Override
    public @Unmodifiable Set<Player> getViewers() {
        if (isVisibleByDefault()) return Set.of();
        return Bukkit.getOnlinePlayers().stream().filter(this::canSee).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public Effect<Boolean> addViewer(final Player player) {
        return change(() -> {
            if (isVisibleByDefault() || canSee(player)) return false;
            visibility().setIndividualVisibility(player, Visibility.VISIBLE);
            return true;
        });
    }

    @Override
    public Effect<Boolean> removeViewer(final Player player) {
        return change(() -> {
            if (isVisibleByDefault() || !canSee(player)) return false;
            visibility().removeIndividualVisibility(player);
            return true;
        });
    }

    private VisibilitySettings visibility() {
        return hologram.getRenderedHologram().getVisibilitySettings();
    }

    private Effect<Boolean> change(final Supplier<Boolean> change) {
        return Effect.defer(() -> Effect.on(PaperEffects.region(getLocation()), change::get));
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Stream.of(hologram, hologram.getRenderedHologram()).filter(type::isInstance).map(type::cast).findFirst();
    }
}
