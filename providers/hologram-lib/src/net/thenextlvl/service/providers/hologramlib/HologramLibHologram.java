package net.thenextlvl.service.providers.hologramlib;

import com.maximde.hologramlib.hologram.RenderMode;
import com.maximde.hologramlib.hologram.TextHologram;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.hologram.Hologram;
import net.thenextlvl.service.hologram.HologramStyle;
import net.thenextlvl.service.hologram.action.ClickHandlers;
import net.thenextlvl.service.hologram.action.HologramClick;
import net.thenextlvl.service.hologram.feature.Clickable;
import net.thenextlvl.service.hologram.feature.Styling;
import net.thenextlvl.service.hologram.feature.Viewers;
import net.thenextlvl.service.hologram.line.HologramLine;
import net.thenextlvl.service.providers.paged.LineCycles;
import net.thenextlvl.service.providers.paged.PagedHologram;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display.Brightness;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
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

@NullMarked
record HologramLibHologram(
        com.maximde.hologramlib.hologram.Hologram<?> hologram) implements Hologram, Viewers, Styling, Clickable, PagedHologram {
    static final LineCycles CYCLES = new LineCycles("HologramLib", name -> HologramLibController.manager().getHologram(name).map(HologramLibHologram::new));
    static final ClickHandlers<String> CLICKS = new ClickHandlers<>();
    /**
     * How many blocks a view range of 1 is.
     */
    private static final double VIEW_DISTANCE = 64;
    private static final int LINE_WIDTH = 200;

    @Override
    public String getName() {
        return hologram.getId();
    }

    @Override
    public Location getLocation() {
        return hologram.getLocation().clone();
    }

    @Override
    public Effect<Boolean> teleport(final Location location) {
        final var target = location.clone();
        return change(() -> {
            if (target.equals(getLocation())) return false;
            hologram.teleport(target.clone());
            hologram.update();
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
            HologramLibLines.requireDisplayable(hologram, lines);
            CYCLES.write(this, List.of(lines));
            return true;
        });
    }

    @Override
    public List<List<HologramLine>> readLines() {
        return List.of(HologramLibLines.read(hologram));
    }

    @Override
    public void writeLines(final List<List<HologramLine>> lines) {
        HologramLibLines.write(hologram, lines.getFirst());
        if (hologram.getLocation() != null) hologram.update();
    }

    @Override
    public boolean isSaved() {
        return false;
    }

    /**
     * {@inheritDoc}
     * <p>
     * HologramLib reports clicks on a box around the hologram, which it only has after it is told what to do on a click.
     */
    @Override
    public Effect<Boolean> onClick(final Plugin plugin, final Consumer<? super HologramClick> handler) {
        return change(() -> {
            final var changed = CLICKS.set(getName(), plugin, handler);
            if (hologram.getInteractionBox() == null) {
                hologram.onInteract(ignored -> {
                });
                HologramLibController.manager().spawn(hologram.getInteractionBox(), getLocation());
            }
            return changed;
        });
    }

    @Override
    public Effect<Boolean> removeClickHandler(final Plugin plugin) {
        return Effect.of(() -> CLICKS.remove(getName(), plugin));
    }

    @Override
    public boolean canSee(final Player player) {
        if (!isVisibleByDefault()) return hologram.hasViewer(player.getUniqueId());
        return !hologram.getBlacklistedViewers().contains(player) && hologram.getViewCondition().test(player);
    }

    @Override
    public boolean isVisibleByDefault() {
        return hologram.getRenderMode() != RenderMode.VIEWER_LIST && hologram.getRenderMode() != RenderMode.NONE;
    }

    /**
     * {@inheritDoc}
     * <p>
     * HologramLib counts everyone who sees the hologram as a viewer, so it is hidden from them first.
     */
    @Override
    public Effect<Boolean> setVisibleByDefault(final boolean visible) {
        return change(() -> {
            if (visible == isVisibleByDefault()) return false;
            hologram.setRenderMode(visible ? RenderMode.ALL : RenderMode.VIEWER_LIST);
            return true;
        }).flatMap(changed -> !changed ? Effect.succeed(false)
                : HologramLibController.until(() -> visible == isVisibleByDefault()).andThen(change(() -> {
                    if (!visible) hologram.removeAllViewers();
                    return true;
                })));
    }

    @Override
    public Set<Player> getViewers() {
        if (isVisibleByDefault()) return Set.of();
        return hologram.getViewerUUIDs().stream().map(Bukkit::getPlayer).filter(Objects::nonNull).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public Effect<Boolean> addViewer(final Player player) {
        return change(() -> {
            if (isVisibleByDefault() || hologram.hasViewer(player.getUniqueId())) return false;
            hologram.addViewer(player);
            return true;
        });
    }

    @Override
    public Effect<Boolean> removeViewer(final Player player) {
        return change(() -> {
            if (isVisibleByDefault() || !hologram.hasViewer(player.getUniqueId())) return false;
            hologram.removeViewer(player);
            return true;
        });
    }

    @Override
    public HologramStyle getStyle() {
        final var scale = hologram.getScale();
        final var style = HologramStyle.DEFAULT.withBillboard(hologram.getBillboard())
                .withScale(new Vector3f(scale.x, scale.y, scale.z)).withBrightness(brightness(hologram.getBrightness()))
                .withGlowColor(hologram.isGlowing() ? Color.fromRGB(hologram.getGlowColor() & 0xFFFFFF) : null)
                .withViewDistance(hologram.getViewRange() == 1 ? null : (int) Math.round(hologram.getViewRange() * VIEW_DISTANCE));
        if (!(hologram instanceof final TextHologram text)) return style;
        final var background = text.getBackgroundColor();
        return style.withBackground(background == HologramLibLines.DEFAULT_BACKGROUND ? null : Color.fromARGB(background))
                .withShadowed(text.isShadow()).withSeeThrough(text.isSeeThroughBlocks()).withAlignment(text.getAlignment())
                .withTextOpacity(Byte.toUnsignedInt(text.getTextOpacity()))
                .withLineWidth(text.getMaxLineWidth() == LINE_WIDTH ? null : text.getMaxLineWidth());
    }

    @Override
    public Effect<Boolean> editStyle(final UnaryOperator<HologramStyle> change) {
        return change(() -> {
            final var before = getStyle();
            final var style = change.apply(before);
            hologram.setBillboard(style.billboard());
            hologram.setScale(style.scale().x(), style.scale().y(), style.scale().z());
            hologram.setBrightness(brightness(style.brightness()));
            hologram.setGlowing(style.glowColor() != null);
            if (style.glowColor() != null) setGlowColor(style.glowColor());
            hologram.setViewRange(style.viewDistance() != null ? style.viewDistance() / VIEW_DISTANCE : 1);
            if (hologram instanceof final TextHologram text) text.setShadow(style.shadowed())
                    .setBackgroundColor(style.background() != null ? style.background().asARGB() : HologramLibLines.DEFAULT_BACKGROUND)
                    .setSeeThroughBlocks(style.seeThrough()).setAlignment(style.alignment())
                    .setTextOpacity((byte) style.textOpacity()).setMaxLineWidth(style.lineWidth() != null ? style.lineWidth() : LINE_WIDTH);
            hologram.update();
            return !before.equals(getStyle());
        });
    }

    /**
     * HologramLib 2.1.1 swaps red and blue, so the color is checked and swapped before if necessary.
     */
    private void setGlowColor(final Color color) {
        hologram.setGlowColor(new java.awt.Color(color.asRGB()));
        if ((hologram.getGlowColor() & 0xFFFFFF) != color.asRGB())
            hologram.setGlowColor(new java.awt.Color(color.asBGR()));
    }

    private static @Nullable Brightness brightness(final int packed) {
        return packed < 0 ? null : new Brightness(packed >> 4 & 15, packed >> 20 & 15);
    }

    private static int brightness(@Nullable final Brightness brightness) {
        return brightness == null ? -1 : brightness.getBlockLight() << 4 | brightness.getSkyLight() << 20;
    }

    private Effect<Boolean> change(final Supplier<Boolean> change) {
        return Effect.defer(() -> Effect.on(PaperEffects.region(getLocation()), change::get));
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(hologram) ? Optional.of(type.cast(hologram)) : Optional.empty();
    }
}
