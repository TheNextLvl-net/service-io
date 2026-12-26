package net.thenextlvl.service.providers.gholo;

import dev.geco.gholo.api.GHoloAPI;
import dev.geco.gholo.object.holo.GHolo;
import dev.geco.gholo.object.holo.GHoloData;
import dev.geco.gholo.object.holo.GHoloRow;
import dev.geco.gholo.object.holo.GHoloUpdateType;
import dev.geco.gholo.object.simple.SimpleLocation;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.hologram.Hologram;
import net.thenextlvl.service.hologram.HologramStyle;
import net.thenextlvl.service.hologram.feature.Styling;
import net.thenextlvl.service.hologram.feature.ViewPermission;
import net.thenextlvl.service.hologram.line.HologramLine;
import net.thenextlvl.service.providers.paged.LineCycles;
import net.thenextlvl.service.providers.paged.PagedHologram;
import org.bukkit.Location;
import org.bukkit.entity.Player;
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

/**
 * A hologram of GHolo, which saves every change right away.
 */
@NullMarked
record GHoloHologram(GHolo holo) implements Hologram, ViewPermission, Styling, PagedHologram {
    static final LineCycles CYCLES = new LineCycles("GHolo", name -> Optional.ofNullable(GHoloAPI.getHolo(name)).map(GHoloHologram::new));

    @Override
    public String getName() {
        return holo.getId();
    }

    @Override
    public Location getLocation() {
        final var location = holo.getRawLocation();
        return new Location(location.getWorld(), location.getX(), location.getY(), location.getZ());
    }

    @Override
    public Effect<Boolean> teleport(final Location location) {
        final var target = location.clone();
        return change(() -> {
            final var before = getLocation();
            final var position = SimpleLocation.fromBukkitLocation(target);
            if (!before.equals(position)) GHoloAPI.updateHoloLocation(holo, position);
            return !before.equals(getLocation());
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
            CYCLES.write(this, List.of(lines));
            return true;
        });
    }

    @Override
    public List<List<HologramLine>> readLines() {
        return List.of(GHoloLines.read(holo.getRows()));
    }

    @Override
    public void writeLines(final List<List<HologramLine>> lines) {
        GHoloLines.apply(holo, GHoloLines.write(holo.getRows(), lines.getFirst()));
    }

    @Override
    public void showLines(final List<List<HologramLine>> lines) {
        GHoloLines.show(holo, GHoloLines.write(holo.getRows(), lines.getFirst()));
    }

    @Override
    public boolean isSaved() {
        return true;
    }

    @Override
    public boolean canSee(final Player player) {
        return getViewPermission().map(player::hasPermission).orElse(true);
    }

    @Override
    public Optional<String> getViewPermission() {
        return Optional.ofNullable(holo.getRawData().getPermission());
    }

    @Override
    public Effect<Boolean> setViewPermission(@Nullable final String permission) {
        return change(() -> {
            if (getViewPermission().equals(Optional.ofNullable(permission))) return false;
            update(holo.getData().setPermission(permission), Set.of(GHoloUpdateType.PERMISSION));
            return true;
        });
    }

    @Override
    public HologramStyle getStyle() {
        return GHoloStyles.read(holo.getRawData());
    }

    /**
     * {@inheritDoc}
     * <p>
     * GHolo only stores the block light, the sky light is always 15.
     */
    @Override
    public Effect<Boolean> editStyle(final UnaryOperator<HologramStyle> change) {
        return change(() -> {
            final var before = getStyle();
            final var data = GHoloStyles.write(holo.getData(), change.apply(before));
            if (data.toString().equals(holo.getRawData().toString())) return false;
            update(data, GHoloStyles.UPDATES);
            return !before.equals(getStyle());
        });
    }

    private void update(final GHoloData data, final Set<GHoloUpdateType> types) {
        GHoloAPI.updateHoloData(holo, data);
        holo.getRows().stream().map(GHoloRow::getHoloRowContent).filter(Objects::nonNull)
                .forEach(content -> types.forEach(content::publishUpdate));
    }

    private Effect<Boolean> change(final Supplier<Boolean> change) {
        return Effect.defer(() -> Effect.on(PaperEffects.region(getLocation()), change::get));
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(holo) ? Optional.of(type.cast(holo)) : Optional.empty();
    }
}
