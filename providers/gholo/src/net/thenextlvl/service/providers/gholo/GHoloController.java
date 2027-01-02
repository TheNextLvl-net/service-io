package net.thenextlvl.service.providers.gholo;

import dev.geco.gholo.api.GHoloAPI;
import dev.geco.gholo.object.simple.SimpleLocation;
import dev.nonswag.effect.Effect;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.hologram.Hologram;
import net.thenextlvl.service.hologram.HologramController;
import net.thenextlvl.service.hologram.line.HologramLine;
import net.thenextlvl.service.hologram.line.PagedLine;
import org.bukkit.Location;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.List;
import java.util.Optional;

@NullMarked
public final class GHoloController implements HologramController {
    @Override
    public Optional<Hologram> getHologram(final String name) {
        return Optional.ofNullable(GHoloAPI.getHolo(name)).map(GHoloHologram::new);
    }

    @Override
    public @Unmodifiable List<Hologram> getHolograms() {
        return GHoloAPI.getHolos().stream().<Hologram>map(GHoloHologram::new).toList();
    }

    @Override
    public boolean canDisplay(final List<? extends HologramLine> lines) {
        return lines.stream().noneMatch(PagedLine.class::isInstance);
    }

    @Override
    public Effect<Hologram> createHologram(
            final String name, final Location location, final List<? extends HologramLine> lines
    ) {
        final var position = location.clone();
        final var content = List.<HologramLine>copyOf(lines);
        return Effect.on(PaperEffects.region(position), () -> {
            if (GHoloAPI.getHolo(name) != null)
                throw new IllegalArgumentException("There already is a hologram with the name " + name);
            final var rows = GHoloLines.write(List.of(), content);
            final var holo = GHoloAPI.createHolo(name, SimpleLocation.fromBukkitLocation(position));
            if (holo == null) throw new IllegalStateException("GHolo could not save the hologram " + name);
            GHoloLines.apply(holo, rows);
            return new GHoloHologram(holo);
        });
    }

    @Override
    public Effect<Boolean> deleteHologram(final Hologram hologram) {
        if (!(hologram instanceof GHoloHologram(final var holo))) return Effect.succeed(false);
        return Effect.defer(() -> Effect.on(PaperEffects.region(holo.getLocation()), () -> {
            if (GHoloAPI.getHolo(holo.getId()) != holo) return false;
            GHoloAPI.removeHolo(holo);
            return true;
        }));
    }

    @Override
    public Plugin getPlugin() {
        return GHoloAPI.getInstance();
    }

    @Override
    public String getName() {
        return "GHolo";
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Optional.of(GHoloAPI.getInstance()).filter(type::isInstance).map(type::cast);
    }
}
