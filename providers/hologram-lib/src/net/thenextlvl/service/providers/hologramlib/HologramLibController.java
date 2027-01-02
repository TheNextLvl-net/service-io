package net.thenextlvl.service.providers.hologramlib;

import com.maximde.hologramlib.HologramLib;
import com.maximde.hologramlib.hologram.BlockHologram;
import com.maximde.hologramlib.hologram.HologramManager;
import com.maximde.hologramlib.hologram.ItemHologram;
import com.maximde.hologramlib.hologram.RenderMode;
import com.maximde.hologramlib.hologram.TextHologram;
import dev.nonswag.effect.Effect;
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

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;

@NullMarked
public final class HologramLibController implements HologramController, PrivateHolograms {
    private static final Duration TICK = Duration.ofMillis(50);
    private static final int MAX_TICKS = 100;

    private final Plugin plugin;

    public HologramLibController(final Plugin plugin) {
        this.plugin = plugin;
    }

    static HologramManager manager() {
        return HologramLib.getManager().orElseThrow(() -> new IllegalStateException("HologramLib is not enabled"));
    }

    private static boolean isSupported(final com.maximde.hologramlib.hologram.Hologram<?> hologram) {
        return hologram.getLocation() != null
                && (hologram instanceof TextHologram
                        || hologram instanceof ItemHologram
                        || hologram instanceof BlockHologram);
    }

    /**
     * Waits for something HologramLib does in the next tick.
     */
    static Effect<@Nullable Void> until(final BooleanSupplier condition) {
        return until(condition, MAX_TICKS);
    }

    private static Effect<@Nullable Void> until(final BooleanSupplier condition, final int ticks) {
        return Effect.defer(() -> {
            if (condition.getAsBoolean()) return Effect.succeed(null);
            if (ticks == 0) return Effect.fail(new IllegalStateException("HologramLib did not apply the change"));
            return Effect.sleep(TICK).andThen(until(condition, ticks - 1));
        });
    }

    @Override
    public Optional<Hologram> getHologram(final String name) {
        return manager().getHologram(name).filter(HologramLibController::isSupported).map(HologramLibHologram::new);
    }

    @Override
    public @Unmodifiable List<Hologram> getHolograms() {
        return manager().getHolograms().stream()
                .filter(HologramLibController::isSupported)
                .<Hologram>map(HologramLibHologram::new)
                .toList();
    }

    @Override
    public boolean canDisplay(final List<? extends HologramLine> lines) {
        return HologramLibLines.canDisplay(lines);
    }

    /**
     * {@inheritDoc}
     * <p>
     * The hologram is gone after a restart, HologramLib only saves those created with its commands.
     */
    @Override
    public Effect<Hologram> createHologram(
            final String name, final Location location, final List<? extends HologramLine> lines
    ) {
        return create(name, location, lines, RenderMode.ALL);
    }

    @Override
    public Effect<Hologram> createPrivateHologram(
            final String name, final Location location,
            final Collection<? extends Player> viewers, final List<? extends HologramLine> lines
    ) {
        final var selected = List.<Player>copyOf(viewers);
        return create(name, location, lines, RenderMode.VIEWER_LIST).tap(hologram -> {
            if (hologram instanceof HologramLibHologram(final var lib)) lib.addAllViewers(selected);
        });
    }

    private Effect<Hologram> create(
            final String name, final Location location, final List<? extends HologramLine> lines, final RenderMode mode
    ) {
        final var position = location.clone();
        final var content = List.<HologramLine>copyOf(lines);
        return Effect.on(PaperEffects.region(position), () -> {
            if (name.contains(" ")) throw new IllegalArgumentException("A name cannot have spaces: " + name);
            if (manager().getHologram(name).isPresent())
                throw new IllegalArgumentException("There already is a hologram with the name " + name);
            final var hologram = HologramLibLines.create(name, mode, content);
            manager().spawn((com.maximde.hologramlib.hologram.Hologram) hologram, position.clone());
            return hologram;
        })
                .flatMap(hologram -> until(() -> hologram.getLocation() != null)
                        .map(ignored -> new HologramLibHologram(hologram)));
    }

    @Override
    public Effect<Boolean> deleteHologram(final Hologram hologram) {
        if (!(hologram instanceof HologramLibHologram(final var lib))) return Effect.succeed(false);
        return Effect.defer(() -> Effect.on(PaperEffects.region(lib.getLocation()), () -> {
            if (manager().getHologram(lib.getId()).orElse(null) != lib) return false;
            HologramLib.getPersistentHolograms().ifPresent(persistent -> persistent.delete(lib.getId()));
            manager().remove(lib);
            HologramLibHologram.CLICKS.remove(lib.getId());
            return true;
        }));
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "HologramLib";
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Optional.of(manager()).filter(type::isInstance).map(type::cast);
    }
}
