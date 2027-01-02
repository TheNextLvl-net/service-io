package net.thenextlvl.service.providers.decentholograms;

import dev.nonswag.effect.Effect;
import eu.decentsoftware.holograms.api.DecentHologramsAPI;
import eu.decentsoftware.holograms.api.utils.Common;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.hologram.Hologram;
import net.thenextlvl.service.hologram.HologramController;
import net.thenextlvl.service.hologram.feature.PrivateHolograms;
import net.thenextlvl.service.hologram.line.HologramLine;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@NullMarked
public final class DecentHologramController implements HologramController, PrivateHolograms {
    @Override
    public Optional<Hologram> getHologram(final String name) {
        return Optional.ofNullable(eu.decentsoftware.holograms.api.holograms.Hologram.getCachedHologram(name))
                .map(DecentHologram::new);
    }

    @Override
    public @Unmodifiable List<Hologram> getHolograms() {
        return eu.decentsoftware.holograms.api.holograms.Hologram.getCachedHolograms().stream()
                .<Hologram>map(DecentHologram::new)
                .toList();
    }

    @Override
    public boolean canDisplay(final List<? extends HologramLine> lines) {
        return lines.stream().allMatch(DecentLines::canDisplay);
    }

    /**
     * {@inheritDoc}
     * <p>
     * A hologram can only be saved later if it is created with a file, so it gets one that is deleted right away.
     */
    @Override
    public Effect<Hologram> createHologram(
            final String name, final Location location, final List<? extends HologramLine> lines
    ) {
        return create(name, location, lines, null);
    }

    @Override
    public Effect<Hologram> createPrivateHologram(
            final String name, final Location location,
            final Collection<? extends Player> viewers, final List<? extends HologramLine> lines
    ) {
        return create(name, location, lines, List.copyOf(viewers));
    }

    private Effect<Hologram> create(
            final String name, final Location location,
            final List<? extends HologramLine> lines, @Nullable final List<Player> viewers
    ) {
        final var position = location.clone();
        final var content = List.<HologramLine>copyOf(lines);
        return Effect.on(PaperEffects.region(position), () -> {
            if (!name.matches(Common.NAME_REGEX))
                throw new IllegalArgumentException(
                        "A name can only have letters, digits, dashes and underscores: " + name
                );
            if (eu.decentsoftware.holograms.api.holograms.Hologram.getCachedHologram(name) != null)
                throw new IllegalArgumentException("There already is a hologram with the name " + name);
            if (!canDisplay(content))
                throw new UnsupportedOperationException("DecentHolograms cannot display " + content);
            final var hologram = new eu.decentsoftware.holograms.api.holograms.Hologram(name, position.clone(), true);
            hologram.setSaveToFile(false);
            hologram.getConfig().delete();
            if (viewers != null) {
                hologram.setDefaultVisibleState(false);
                viewers.forEach(hologram::setShowPlayer);
            }
            DecentLines.apply(hologram, 0, DecentLines.write(List.of(), content));
            hologram.showAll();
            return new DecentHologram(hologram);
        });
    }

    @Override
    public Effect<Boolean> deleteHologram(final Hologram hologram) {
        if (!(hologram instanceof DecentHologram(final var decent))) return Effect.succeed(false);
        return Effect.defer(() -> Effect.on(PaperEffects.region(decent.getLocation()), () -> {
            if (eu.decentsoftware.holograms.api.holograms.Hologram.getCachedHologram(decent.getName()) != decent)
                return false;
            decent.delete();
            DecentClicks.forget(decent.getName());
            return true;
        }));
    }

    @Override
    public Plugin getPlugin() {
        return DecentHologramsAPI.get().getPlugin();
    }

    @Override
    public String getName() {
        return "DecentHolograms";
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Optional.of(DecentHologramsAPI.get()).filter(type::isInstance).map(type::cast);
    }
}
