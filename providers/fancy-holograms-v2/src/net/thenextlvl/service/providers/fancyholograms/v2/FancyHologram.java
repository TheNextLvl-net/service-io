package net.thenextlvl.service.providers.fancyholograms.v2;

import de.oliver.fancyholograms.api.FancyHologramsPlugin;
import de.oliver.fancyholograms.api.data.DisplayHologramData;
import de.oliver.fancyholograms.api.data.HologramData;
import de.oliver.fancyholograms.api.data.TextHologramData;
import de.oliver.fancyholograms.api.data.property.Visibility;
import de.oliver.fancyholograms.api.data.property.Visibility.ManualVisibility;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.hologram.Hologram;
import net.thenextlvl.service.hologram.HologramStyle;
import net.thenextlvl.service.hologram.feature.Persistence;
import net.thenextlvl.service.hologram.feature.Styling;
import net.thenextlvl.service.hologram.feature.Viewers;
import net.thenextlvl.service.hologram.line.HologramLine;
import net.thenextlvl.service.providers.paged.LineCycles;
import net.thenextlvl.service.providers.paged.PagedHologram;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.joml.Vector3f;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A hologram of FancyHolograms, which itself sends changes to players within a second.
 */
@NullMarked
record FancyHologram(
        de.oliver.fancyholograms.api.hologram.Hologram hologram) implements Hologram, Persistence, Viewers, Styling, PagedHologram {
    static final LineCycles CYCLES = new LineCycles("FancyHolograms", name -> FancyHologramsPlugin.get().getHologramManager().getHologram(name).map(FancyHologram::new));

    @Override
    public String getName() {
        return hologram.getData().getName();
    }

    @Override
    public Location getLocation() {
        return hologram.getData().getLocation().clone();
    }

    @Override
    public Effect<Boolean> teleport(final Location location) {
        final var target = location.clone();
        return change(() -> {
            if (target.equals(getLocation())) return false;
            hologram.getData().setLocation(target.clone());
            return true;
        });
    }

    @Override
    public List<HologramLine> getLines() {
        return CYCLES.read(this).getFirst();
    }

    @Override
    public Effect<Boolean> editLines(final Consumer<? super List<HologramLine>> change) {
        return change(() -> {
            final var before = getLines();
            final var lines = new ArrayList<>(before);
            change.accept(lines);
            if (lines.equals(before)) return false;
            FancyLines.requireDisplayable(hologram.getData(), lines);
            CYCLES.write(this, List.of(lines));
            return true;
        });
    }

    @Override
    public List<List<HologramLine>> readLines() {
        return List.of(FancyLines.read(hologram.getData()));
    }

    @Override
    public void writeLines(final List<List<HologramLine>> lines) {
        FancyLines.write(hologram.getData(), lines.getFirst());
    }

    @Override
    public boolean isSaved() {
        return isPersistent();
    }

    @Override
    public boolean canSee(final Player player) {
        return hologram.getData().getVisibility().canSee(player, hologram);
    }

    @Override
    public boolean isPersistent() {
        return hologram.getData().isPersistent();
    }

    @Override
    public Effect<Boolean> setPersistent(final boolean persistent) {
        return change(() -> {
            if (persistent == isPersistent()) return false;
            hologram.getData().setPersistent(persistent);
            if (!persistent) {
                final var storage = FancyHologramsPlugin.get().getHologramStorage();
                FancyHologramsPlugin.get().getHologramThread().execute(() -> storage.delete(hologram));
            }
            CYCLES.persistenceChanged(getName());
            return true;
        });
    }

    @Override
    public boolean isVisibleByDefault() {
        return hologram.getData().getVisibility() == Visibility.ALL;
    }

    /**
     * {@inheritDoc}
     * <p>
     * FancyHolograms counts everyone who sees the hologram as a viewer, so it is hidden from them first.
     */
    @Override
    public Effect<Boolean> setVisibleByDefault(final boolean visible) {
        return change(() -> {
            if (visible == isVisibleByDefault()) return false;
            if (!visible) Bukkit.getOnlinePlayers().forEach(player -> hologram.hideHologram(player));
            hologram.getData().setVisibility(visible ? Visibility.ALL : Visibility.MANUAL);
            return true;
        });
    }

    @Override
    public Set<Player> getViewers() {
        if (hologram.getData().getVisibility() != Visibility.MANUAL) return Set.of();
        return Bukkit.getOnlinePlayers().stream().filter(this::canSee).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public Effect<Boolean> addViewer(final Player player) {
        return change(() -> {
            if (hologram.getData().getVisibility() != Visibility.MANUAL || canSee(player)) return false;
            ManualVisibility.addDistantViewer(hologram, player.getUniqueId());
            return true;
        });
    }

    @Override
    public Effect<Boolean> removeViewer(final Player player) {
        return change(() -> {
            if (hologram.getData().getVisibility() != Visibility.MANUAL || !canSee(player)) return false;
            ManualVisibility.removeDistantViewer(hologram, player.getUniqueId());
            hologram.hideHologram(player);
            return true;
        });
    }

    @Override
    public HologramStyle getStyle() {
        if (!(hologram.getData() instanceof final DisplayHologramData display)) return HologramStyle.DEFAULT;
        final var style = HologramStyle.DEFAULT.withBillboard(display.getBillboard()).withScale(display.getScale())
                .withBrightness(display.getBrightness()).withViewDistance(viewDistance())
                .withShadow(display.getShadowRadius(), display.getShadowStrength());
        if (!(display instanceof final TextHologramData text)) return style;
        return style.withBackground(text.getBackground()).withShadowed(text.hasTextShadow())
                .withSeeThrough(text.isSeeThrough()).withAlignment(text.getTextAlignment());
    }

    @Override
    public Effect<Boolean> editStyle(final UnaryOperator<HologramStyle> change) {
        return change(() -> {
            final var before = getStyle();
            final var style = change.apply(before);
            if (hologram.getData() instanceof final DisplayHologramData display) display.setBillboard(style.billboard())
                    .setScale(new Vector3f(style.scale())).setBrightness(style.brightness())
                    .setShadowRadius(style.shadowRadius()).setShadowStrength(style.shadowStrength());
            if (!Objects.equals(before.viewDistance(), style.viewDistance())) hologram.getData().setVisibilityDistance(
                    style.viewDistance() != null ? style.viewDistance() : HologramData.DEFAULT_VISIBILITY_DISTANCE);
            if (hologram.getData() instanceof final TextHologramData text) text.setBackground(style.background())
                    .setTextShadow(style.shadowed()).setSeeThrough(style.seeThrough()).setTextAlignment(style.alignment());
            return !before.equals(getStyle());
        });
    }

    private @Nullable Integer viewDistance() {
        final var distance = hologram.getData().getVisibilityDistance();
        return distance == FancyHologramsPlugin.get().getHologramConfiguration().getDefaultVisibilityDistance() ? null : distance;
    }

    private Effect<Boolean> change(final Supplier<Boolean> change) {
        return Effect.defer(() -> Effect.on(PaperEffects.region(getLocation()), change::get));
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Stream.of(hologram, hologram.getData()).filter(type::isInstance).map(type::cast).findFirst();
    }
}
