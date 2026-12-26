package net.thenextlvl.service.providers.fancyholograms.v2;

import de.oliver.fancyholograms.api.FancyHologramsPlugin;
import de.oliver.fancyholograms.api.data.property.Visibility;
import de.oliver.fancyholograms.api.data.property.Visibility.ManualVisibility;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.hologram.Hologram;
import net.thenextlvl.service.hologram.HologramController;
import net.thenextlvl.service.hologram.feature.PrivateHolograms;
import net.thenextlvl.service.hologram.line.HologramLine;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@NullMarked
public final class FancyHologramController implements HologramController, PrivateHolograms {
    @Override
    public Optional<Hologram> getHologram(final String name) {
        return FancyHologramsPlugin.get().getHologramManager().getHologram(name).map(FancyHologram::new);
    }

    @Override
    public List<Hologram> getHolograms() {
        return FancyHologramsPlugin.get().getHologramManager().getHolograms().stream().<Hologram>map(FancyHologram::new).toList();
    }

    @Override
    public boolean canDisplay(final List<? extends HologramLine> lines) {
        return FancyLines.canDisplay(lines);
    }

    @Override
    public Effect<Hologram> createHologram(final String name, final Location location, final List<? extends HologramLine> lines) {
        return create(name, location, lines, null);
    }

    @Override
    public Effect<Hologram> createPrivateHologram(final String name, final Location location, final Collection<? extends Player> viewers, final List<? extends HologramLine> lines) {
        return create(name, location, lines, List.copyOf(viewers));
    }

    private Effect<Hologram> create(final String name, final Location location, final List<? extends HologramLine> lines, @Nullable final List<Player> viewers) {
        final var position = location.clone();
        final var content = List.<HologramLine>copyOf(lines);
        return Effect.on(PaperEffects.region(position), () -> {
            if (getHologram(name).isPresent())
                throw new IllegalArgumentException("There already is a hologram with the name " + name);
            final var data = FancyLines.create(name, position.clone(), content);
            FancyLines.requireDisplayable(data, content);
            data.setPersistent(false);
            if (viewers != null) {
                data.setVisibility(Visibility.MANUAL);
                ManualVisibility.remove(name);
                viewers.forEach(viewer -> ManualVisibility.addDistantViewer(name, viewer.getUniqueId()));
            }
            final var hologram = FancyHologramsPlugin.get().getHologramManager().create(data);
            final var created = new FancyHologram(hologram);
            FancyHologram.CYCLES.write(created, List.of(content));
            FancyHologramsPlugin.get().getHologramManager().addHologram(hologram);
            return created;
        });
    }

    @Override
    public Effect<Boolean> deleteHologram(final Hologram hologram) {
        if (!(hologram instanceof FancyHologram(final var fancy))) return Effect.succeed(false);
        return Effect.defer(() -> Effect.on(PaperEffects.region(fancy.getData().getLocation()), () -> {
            if (FancyHologramsPlugin.get().getHologramManager().getHologram(fancy.getData().getName()).orElse(null) != fancy)
                return false;
            FancyHologramsPlugin.get().getHologramManager().removeHologram(fancy);
            ManualVisibility.remove(fancy);
            FancyHologram.CYCLES.forget(fancy.getData().getName());
            return true;
        }));
    }

    @Override
    public Plugin getPlugin() {
        return FancyHologramsPlugin.get().getPlugin();
    }

    @Override
    public String getName() {
        return "FancyHolograms";
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Optional.of(FancyHologramsPlugin.get()).filter(type::isInstance).map(type::cast);
    }
}
