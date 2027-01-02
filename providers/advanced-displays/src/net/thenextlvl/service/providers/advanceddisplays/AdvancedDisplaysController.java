package net.thenextlvl.service.providers.advanceddisplays;

import dev.nonswag.effect.Effect;
import me.lucaaa.advanceddisplays.AdvancedDisplays;
import me.lucaaa.advanceddisplays.api.ADAPIImplementation;
import me.lucaaa.advanceddisplays.api.displays.visibility.Visibility;
import me.lucaaa.advanceddisplays.displays.ADBaseEntity;
import me.lucaaa.advanceddisplays.managers.DisplaysManager;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.hologram.Hologram;
import net.thenextlvl.service.hologram.HologramController;
import net.thenextlvl.service.hologram.feature.PrivateHolograms;
import net.thenextlvl.service.hologram.line.HologramLine;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * The displays of AdvancedDisplays. Its API only knows the displays of the plugin that asks and cannot list them, so this
 * uses the plugin itself to find those created with its commands and those of all plugins.
 */
@NullMarked
public final class AdvancedDisplaysController implements HologramController, PrivateHolograms {
    private final AdvancedDisplays plugin;

    public AdvancedDisplaysController(final Plugin plugin) {
        this.plugin = (AdvancedDisplays) plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "AdvancedDisplays";
    }

    @Override
    public Optional<Hologram> getHologram(final String name) {
        return managers().map(manager -> manager.getDisplayFromMap(name)).filter(Objects::nonNull)
                .findFirst().map(AdvancedDisplay::new);
    }

    @Override
    public @Unmodifiable List<Hologram> getHolograms() {
        return managers()
                .flatMap(manager -> manager.getDisplays().values().stream())
                .<Hologram>map(AdvancedDisplay::new)
                .toList();
    }

    @Override
    public boolean canDisplay(final List<? extends HologramLine> lines) {
        return AdvancedLines.canDisplay(lines);
    }

    /**
     * {@inheritDoc}
     * <p>
     * The hologram is gone after a restart. AdvancedDisplays decides whether a display is saved when it is created.
     */
    @Override
    public Effect<Hologram> createHologram(
            final String name, final Location location, final List<? extends HologramLine> lines
    ) {
        return create(name, location, lines, display -> {
        });
    }

    /**
     * {@inheritDoc}
     * <p>
     * AdvancedDisplays shows a new display to players a moment later, so nobody else sees it.
     */
    @Override
    public Effect<Hologram> createPrivateHologram(
            final String name, final Location location,
            final Collection<? extends Player> viewers, final List<? extends HologramLine> lines
    ) {
        final var players = List.<Player>copyOf(viewers);
        return create(name, location, lines, display -> {
            display.getVisibilityManager().setGlobalVisibility(Visibility.HIDE);
            players.forEach(player -> display.getVisibilityManager().setVisibility(Visibility.SHOW, player));
        });
    }

    private Effect<Hologram> create(
            final String name, final Location location,
            final List<? extends HologramLine> lines, final Consumer<ADBaseEntity> setup
    ) {
        final var position = location.clone();
        final var content = List.<HologramLine>copyOf(lines);
        return Effect.on(PaperEffects.region(position), () -> {
            if (getHologram(name).isPresent())
                throw new IllegalArgumentException("There already is a hologram with the name " + name);
            if (!canDisplay(content))
                throw new UnsupportedOperationException("AdvancedDisplays cannot display " + content);
            final var display = AdvancedLines.create(own(), name, position.clone(), content);
            setup.accept(display);
            display.setRotation(position.getYaw(), position.getPitch());
            return new AdvancedDisplay(display);
        });
    }

    @Override
    public Effect<Boolean> deleteHologram(final Hologram hologram) {
        if (!(hologram instanceof AdvancedDisplay(final var display))) return Effect.succeed(false);
        return Effect.defer(() -> Effect.on(PaperEffects.region(hologram.getLocation()), () -> {
            if (!isRegistered(display)) return false;
            display.remove();
            AdvancedDisplay.CLICKS.remove(display);
            return true;
        }));
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Optional.of(plugin).filter(type::isInstance).map(type::cast);
    }

    private boolean isRegistered(final ADBaseEntity display) {
        return managers().anyMatch(manager -> manager.getDisplayFromMap(display.getName()) == display);
    }

    private Stream<DisplaysManager> managers() {
        return Stream.concat(Stream.of(plugin.getDisplaysManager()),
                plugin.getApiDisplays().getApiMap().values().stream()
                        .map(ADAPIImplementation::getDisplaysManager));
    }

    /**
     * Returns the displays of ServiceIO. AdvancedDisplays 1.7.3 gives all plugins the displays of the first one that asks
     * for its API, and the saved ones of the others never load. ServiceIO must not be the first, so it registers its own.
     */
    private DisplaysManager own() {
        final var owner = JavaPlugin.getProvidingPlugin(AdvancedDisplaysController.class);
        return plugin.getApiDisplays().getApiMap()
                .computeIfAbsent(owner, ignored -> new ADAPIImplementation(plugin, owner)).getDisplaysManager();
    }
}
