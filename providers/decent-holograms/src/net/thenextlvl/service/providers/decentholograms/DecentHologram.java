package net.thenextlvl.service.providers.decentholograms;

import eu.decentsoftware.holograms.api.DHAPI;
import eu.decentsoftware.holograms.api.DecentHologramsAPI;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.hologram.Hologram;
import net.thenextlvl.service.hologram.action.ClickAction;
import net.thenextlvl.service.hologram.action.ClickType;
import net.thenextlvl.service.hologram.action.HologramClick;
import net.thenextlvl.service.hologram.feature.ClickActions;
import net.thenextlvl.service.hologram.feature.Clickable;
import net.thenextlvl.service.hologram.feature.Pages;
import net.thenextlvl.service.hologram.feature.Persistence;
import net.thenextlvl.service.hologram.feature.ViewPermission;
import net.thenextlvl.service.hologram.feature.Viewers;
import net.thenextlvl.service.hologram.line.HologramLine;
import net.thenextlvl.service.providers.paged.LineCycles;
import net.thenextlvl.service.providers.paged.PagedHologram;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@NullMarked
record DecentHologram(
        eu.decentsoftware.holograms.api.holograms.Hologram hologram) implements Hologram, Persistence, Viewers, ViewPermission, Pages, Clickable, ClickActions, PagedHologram {
    static final LineCycles CYCLES = new LineCycles("DecentHolograms", name -> Optional.ofNullable(
            eu.decentsoftware.holograms.api.holograms.Hologram.getCachedHologram(name)).map(DecentHologram::new));

    @Override
    public String getName() {
        return hologram.getName();
    }

    @Override
    public Location getLocation() {
        return hologram.getLocation().clone();
    }

    @Override
    public Effect<Boolean> teleport(final Location location) {
        final var target = location.clone();
        return change(() -> {
            final var before = getLocation();
            final var leaves = !Objects.equals(before.getWorld(), target.getWorld());
            if (leaves) hologram.hideAll();
            DHAPI.moveHologram(hologram, target);
            if (leaves) hologram.showAll();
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
            DecentLines.requireDisplayable(lines);
            final var pages = new ArrayList<>(getPages());
            pages.set(0, lines);
            CYCLES.write(this, pages);
            return true;
        });
    }

    @Override
    public List<List<HologramLine>> readLines() {
        return IntStream.range(0, Math.max(1, hologram.size())).mapToObj(page -> DecentLines.read(hologram, page)).toList();
    }

    @Override
    public void writeLines(final List<List<HologramLine>> lines) {
        final var existing = hologram.getPages().stream().flatMap(page -> page.getLines().stream()).toList();
        final var written = lines.stream().map(page -> DecentLines.write(existing, page)).toList();
        while (hologram.size() < written.size()) hologram.addPage();
        while (hologram.size() > written.size()) hologram.removePage(hologram.size() - 1);
        for (var page = 0; page < written.size(); page++) DecentLines.apply(hologram, page, written.get(page));
    }

    @Override
    public void showLines(final List<List<HologramLine>> lines) {
        for (var page = 0; page < lines.size(); page++)
            DecentLines.show(hologram, page, DecentLines.write(hologram.getPage(page).getLines(), lines.get(page)));
    }

    @Override
    public boolean isSaved() {
        return isPersistent();
    }

    @Override
    public Effect<Boolean> onClick(final Plugin plugin, final Consumer<? super HologramClick> handler) {
        return change(() -> DecentClicks.set(hologram, plugin, handler));
    }

    @Override
    public Effect<Boolean> removeClickHandler(final Plugin plugin) {
        return change(() -> DecentClicks.remove(hologram, plugin));
    }

    @Override
    public Map<ClickType, List<ClickAction>> getClickActions(final int page) {
        Objects.checkIndex(page, Math.max(1, hologram.size()));
        final var holder = hologram.getPage(page);
        return holder == null ? Map.of() : DecentActions.read(holder);
    }

    @Override
    public Effect<Boolean> setClickActions(final int page, final Map<ClickType, ? extends List<? extends ClickAction>> actions) {
        final var copy = DecentActions.copy(actions);
        return change(() -> {
            Objects.checkIndex(page, Math.max(1, hologram.size()));
            if (hologram.size() == 0) hologram.addPage();
            final var holder = hologram.getPage(page);
            if (!DecentActions.write(holder, copy)) return false;
            hologram.save();
            hologram.hideClickableEntitiesAll();
            hologram.showClickableEntitiesAll();
            return true;
        });
    }

    @Override
    public boolean canSee(final Player player) {
        return hologram.isEnabled() && hologram.canShow(player) && !hologram.isHideState(player)
                && (hologram.isDefaultVisibleState() || hologram.isShowState(player));
    }

    @Override
    public List<List<HologramLine>> getPages() {
        return CYCLES.read(this);
    }

    @Override
    public Effect<Boolean> setPages(final List<? extends List<? extends HologramLine>> pages) {
        final var copy = pages.isEmpty() ? List.of(List.<HologramLine>of()) : pages.stream().map(List::<HologramLine> copyOf).toList();
        return change(() -> {
            if (copy.equals(getPages())) return false;
            copy.forEach(DecentLines::requireDisplayable);
            CYCLES.write(this, copy);
            return true;
        });
    }

    @Override
    public int getPage(final Player player) {
        return hologram.getPlayerPage(player);
    }

    @Override
    public Effect<Boolean> setPage(final Player player, final int page) {
        return change(() -> {
            Objects.checkIndex(page, hologram.size());
            return getPage(player) != page && hologram.show(player, page);
        });
    }

    @Override
    public boolean isPersistent() {
        return hologram.isSaveToFile();
    }

    /**
     * {@inheritDoc}
     * <p>
     * Fails with an {@link UnsupportedOperationException} for a hologram that another plugin created without a file.
     */
    @Override
    public Effect<Boolean> setPersistent(final boolean persistent) {
        return change(() -> {
            if (persistent == isPersistent()) return false;
            if (hologram.getConfig() == null)
                throw new UnsupportedOperationException("The hologram " + getName() + " was created without a file");
            hologram.setSaveToFile(persistent);
            if (persistent) hologram.save();
            else hologram.getConfig().delete();
            CYCLES.persistenceChanged(getName());
            return true;
        });
    }

    @Override
    public Optional<String> getViewPermission() {
        return Optional.ofNullable(hologram.getPermission()).filter(permission -> !permission.isBlank());
    }

    @Override
    public Effect<Boolean> setViewPermission(@Nullable final String permission) {
        return change(() -> {
            if (getViewPermission().equals(Optional.ofNullable(permission))) return false;
            hologram.setPermission(permission);
            hologram.save();
            updateVisibility();
            return true;
        });
    }

    @Override
    public boolean isVisibleByDefault() {
        return hologram.isDefaultVisibleState();
    }

    @Override
    public Effect<Boolean> setVisibleByDefault(final boolean visible) {
        return change(() -> {
            if (visible == isVisibleByDefault()) return false;
            hologram.setDefaultVisibleState(visible);
            updateVisibility();
            return true;
        });
    }

    @Override
    public Set<Player> getViewers() {
        return hologram.getShowPlayers().stream().map(Bukkit::getPlayer).filter(Objects::nonNull).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public Effect<Boolean> addViewer(final Player player) {
        return change(() -> {
            if (!player.isOnline() || hologram.isShowState(player)) return false;
            hologram.setShowPlayer(player);
            updateVisibility();
            return true;
        });
    }

    @Override
    public Effect<Boolean> removeViewer(final Player player) {
        return change(() -> {
            if (!hologram.isShowState(player)) return false;
            hologram.removeShowPlayer(player);
            updateVisibility();
            return true;
        });
    }

    private void updateVisibility() {
        DecentHologramsAPI.get().getHologramManager().updateVisibility(hologram);
    }

    private Effect<Boolean> change(final Supplier<Boolean> change) {
        return Effect.defer(() -> Effect.on(PaperEffects.region(getLocation()), change::get));
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(hologram) ? Optional.of(type.cast(hologram)) : Optional.empty();
    }
}
