package net.thenextlvl.service.providers.illusion;

import dev.nonswag.effect.Effect;
import me.filoghost.holographicdisplays.api.Position;
import me.filoghost.holographicdisplays.plugin.HolographicDisplays;
import me.filoghost.holographicdisplays.plugin.event.InternalHologramChangeEvent.ChangeType;
import me.filoghost.holographicdisplays.plugin.internal.hologram.InternalHologram;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.hologram.Hologram;
import net.thenextlvl.service.hologram.HologramController;
import net.thenextlvl.service.hologram.line.HologramLine;
import org.bukkit.Location;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The holograms of Illusion. Those of its API have no names and only belong to the plugin that created them, so this uses
 * the ones its commands create.
 */
@NullMarked
public final class IllusionController implements HologramController {
    private final HolographicDisplays plugin;

    public IllusionController(final Plugin plugin) {
        this.plugin = (HolographicDisplays) plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "Illusion";
    }

    @Override
    public Optional<Hologram> getHologram(final String name) {
        return Optional.ofNullable(plugin.getInternalHologramManager().getHologramByName(name))
                .filter(IllusionController::isPlaced).map(this::hologram);
    }

    @Override
    public @Unmodifiable List<Hologram> getHolograms() {
        return plugin.getInternalHologramManager().getHolograms().stream()
                .filter(IllusionController::isPlaced).map(this::hologram).toList();
    }

    @Override
    public boolean canDisplay(final List<? extends HologramLine> lines) {
        return lines.stream().allMatch(IllusionLines::canDisplay);
    }

    /**
     * {@inheritDoc}
     * <p>
     * Illusion saves all of these holograms.
     */
    @Override
    public Effect<Hologram> createHologram(
            final String name, final Location location, final List<? extends HologramLine> lines
    ) {
        final var position = location.clone();
        final var content = List.<HologramLine>copyOf(lines);
        return Effect.on(PaperEffects.region(position), () -> {
            if (!name.matches("[a-zA-Z0-9_\\-]+"))
                throw new IllegalArgumentException(
                        "A name can only have letters, digits, dashes and underscores: " + name
                );
            if (plugin.getInternalHologramManager().getHologramByName(name) != null)
                throw new IllegalArgumentException("There already is a hologram with the name " + name);
            final var written = IllusionLines.write(Map.of(), content);
            final var hologram = plugin.getInternalHologramManager().createHologram(name, Position.of(position));
            hologram.setLines(written);
            plugin.getInternalHologramEditor().saveChanges(hologram, ChangeType.CREATE);
            return hologram(hologram);
        });
    }

    @Override
    public Effect<Boolean> deleteHologram(final Hologram hologram) {
        if (!(hologram instanceof IllusionHologram(final var ignored, final var illusion)))
            return Effect.succeed(false);
        return Effect.defer(() -> Effect.on(PaperEffects.region(hologram.getLocation()), () -> {
            if (plugin.getInternalHologramManager().getHologramByName(illusion.getName()) != illusion) return false;
            plugin.getInternalHologramManager().deleteHologram(illusion);
            plugin.getInternalHologramEditor().saveChanges(illusion, ChangeType.DELETE);
            return true;
        }));
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Optional.of(plugin).filter(type::isInstance).map(type::cast);
    }

    private Hologram hologram(final InternalHologram hologram) {
        return new IllusionHologram(plugin, hologram);
    }

    private static boolean isPlaced(final InternalHologram hologram) {
        return hologram.getPosition().getWorldIfLoaded() != null;
    }
}
