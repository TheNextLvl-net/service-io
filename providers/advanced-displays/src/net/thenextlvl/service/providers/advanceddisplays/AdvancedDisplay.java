package net.thenextlvl.service.providers.advanceddisplays;

import dev.nonswag.effect.Effect;
import me.lucaaa.advanceddisplays.api.displays.BaseDisplay;
import me.lucaaa.advanceddisplays.api.displays.TextDisplay;
import me.lucaaa.advanceddisplays.api.displays.visibility.Visibility;
import me.lucaaa.advanceddisplays.displays.ADBaseEntity;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.action.ClickType;
import net.thenextlvl.service.feature.Viewers;
import net.thenextlvl.service.hologram.Hologram;
import net.thenextlvl.service.hologram.HologramStyle;
import net.thenextlvl.service.hologram.action.ClickHandlers;
import net.thenextlvl.service.hologram.action.HologramClick;
import net.thenextlvl.service.hologram.feature.Clickable;
import net.thenextlvl.service.hologram.feature.Styling;
import net.thenextlvl.service.hologram.line.HologramLine;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Transformation;
import org.jetbrains.annotations.Unmodifiable;
import org.joml.Vector3f;
import org.jspecify.annotations.NullMarked;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/**
 * A display of AdvancedDisplays. One that is saved is written to its file with every change.
 */
@NullMarked
record AdvancedDisplay(ADBaseEntity display) implements Hologram, Viewers, Styling, Clickable {
    static final ClickHandlers<ADBaseEntity> CLICKS = new ClickHandlers<>();
    private static final int LINE_WIDTH = 250;

    @Override
    public <T extends Feature> Optional<T> getFeature(final Class<T> type) {
        if (type == Styling.class && !(display instanceof BaseDisplay)) return Optional.empty();
        return Hologram.super.getFeature(type);
    }

    @Override
    public String getName() {
        return display.getName();
    }

    @Override
    public Location getLocation() {
        final var location = display.getLocation().clone();
        location.setRotation(display.getYaw(), display.getPitch());
        return location;
    }

    /**
     * {@inheritDoc}
     * <p>
     * AdvancedDisplays fails to delete a display that was moved to another world, so that is refused.
     */
    @Override
    public Effect<Boolean> teleport(final Location location) {
        final var target = location.clone();
        return change(() -> {
            final var before = getLocation();
            if (target.equals(before)) return false;
            if (!target.getWorld().equals(before.getWorld()))
                throw new UnsupportedOperationException("AdvancedDisplays cannot move a display to another world");
            if (!target.toVector().equals(before.toVector())) display.setLocation(target.clone());
            if (target.getYaw() != before.getYaw() || target.getPitch() != before.getPitch())
                display.setRotation(target.getYaw(), target.getPitch());
            return true;
        });
    }

    @Override
    public @Unmodifiable List<HologramLine> getLines() {
        return AdvancedLines.read(display);
    }

    @Override
    public Effect<Boolean> editLines(final Consumer<? super List<HologramLine>> change) {
        return change(() -> {
            final var before = getLines();
            final var lines = new ArrayList<>(before);
            change.accept(lines);
            if (lines.equals(before)) return false;
            AdvancedLines.write(display, lines);
            return true;
        });
    }

    /**
     * {@inheritDoc}
     * <p>
     * AdvancedDisplays has one handler for each display, which replaces the actions from its file. This one runs them too.
     */
    @Override
    public Effect<Boolean> onClick(final Plugin plugin, final Consumer<? super HologramClick> handler) {
        return change(() -> {
            final var changed = CLICKS.set(display, plugin, handler);
            listen();
            return changed;
        });
    }

    @Override
    public Effect<Boolean> removeClickHandler(final Plugin plugin) {
        return change(() -> {
            final var changed = CLICKS.remove(display, plugin);
            if (changed && !CLICKS.has(display)) display.setClickActions(null);
            return changed;
        });
    }

    private void listen() {
        display.setClickActions((player, type, ignored) -> {
            display.setClickActions(null);
            display.runActions(player, type);
            if (!CLICKS.has(display)) return;
            listen();
            final var click = new HologramClick(
                    this, player, ClickType.of(type.isLeftClick(), type.isShiftClick()), 0, null
            );
            Effect.on(PaperEffects.entity(player), () -> {
                CLICKS.call(display, click);
                return true;
            }).fork();
        });
    }

    @Override
    public boolean canSee(final Player player) {
        return display.getVisibilityManager().isVisibleByPlayer(player);
    }

    @Override
    public boolean isVisibleByDefault() {
        return display.getVisibilityManager().getGlobalVisibility() == Visibility.SHOW;
    }

    @Override
    public Effect<Boolean> setVisibleByDefault(final boolean visible) {
        return change(() -> {
            if (visible == isVisibleByDefault()) return false;
            display.getVisibilityManager().clearPlayerVisibilities();
            display.getVisibilityManager().setGlobalVisibility(visible ? Visibility.SHOW : Visibility.HIDE);
            return true;
        });
    }

    /**
     * {@inheritDoc}
     * <p>
     * AdvancedDisplays only tells who sees the hologram, so viewers in another world are missing.
     */
    @Override
    public @Unmodifiable Set<Player> getViewers() {
        if (isVisibleByDefault()) return Set.of();
        return Bukkit.getOnlinePlayers().stream().filter(this::canSee).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public Effect<Boolean> addViewer(final Player player) {
        return change(() -> {
            if (isVisibleByDefault() || canSee(player)) return false;
            display.getVisibilityManager().setVisibility(Visibility.SHOW, player);
            return true;
        });
    }

    @Override
    public Effect<Boolean> removeViewer(final Player player) {
        return change(() -> {
            if (isVisibleByDefault()) return false;
            final var visible = canSee(player);
            display.getVisibilityManager().removeIndividualVisibility(player);
            return visible;
        });
    }

    @Override
    public HologramStyle getStyle() {
        if (!(display instanceof final BaseDisplay base)) return HologramStyle.DEFAULT;
        final var style = HologramStyle.DEFAULT.withBillboard(base.getBillboard())
                .withScale(base.getTransformation().getScale()).withBrightness(base.getBrightness())
                .withGlowColor(display.isGlowing() ? base.getGlowColorOverride() : null)
                .withShadow(base.getShadowRadius(), base.getShadowStrength());
        if (!(display instanceof final TextDisplay text)) return style;
        return style.withBackground(text.getUseDefaultBackground() ? null : text.getBackgroundColor())
                .withShadowed(text.isShadowed()).withSeeThrough(text.isSeeThrough()).withAlignment(text.getAlignment())
                .withTextOpacity(Byte.toUnsignedInt(text.getTextOpacity()))
                .withLineWidth(text.getLineWidth() == LINE_WIDTH ? null : text.getLineWidth());
    }

    @Override
    public Effect<Boolean> editStyle(final UnaryOperator<HologramStyle> change) {
        return change(() -> {
            if (!(display instanceof final BaseDisplay base)) return false;
            final var before = getStyle();
            final var style = change.apply(before);
            if (style.equals(before)) return false;
            apply(base, before, style);
            if (display instanceof final TextDisplay text) apply(text, before, style);
            return !before.equals(getStyle());
        });
    }

    private void apply(final BaseDisplay base, final HologramStyle before, final HologramStyle style) {
        if (style.billboard() != before.billboard()) base.setBillboard(style.billboard());
        if (!style.scale().equals(before.scale())) {
            final var current = base.getTransformation();
            base.setTransformation(new Transformation(current.getTranslation(), current.getLeftRotation(),
                    new Vector3f(style.scale()), current.getRightRotation()));
        }
        if (style.brightness() != null && !style.brightness().equals(before.brightness()))
            base.setBrightness(style.brightness());
        if (style.shadowRadius() != before.shadowRadius() || style.shadowStrength() != before.shadowStrength())
            base.setShadow(style.shadowRadius(), style.shadowStrength());
        if (style.glowColor() != null && !style.glowColor().equals(before.glowColor()))
            base.setGlowColorOverride(style.glowColor());
        if ((style.glowColor() != null) != display.isGlowing()) display.setGlowing(style.glowColor() != null);
    }

    private static void apply(final TextDisplay text, final HologramStyle before, final HologramStyle style) {
        if (style.background() != null && !style.background().equals(before.background()))
            text.setBackgroundColor(style.background());
        if ((style.background() == null) != text.getUseDefaultBackground())
            text.setUseDefaultBackground(style.background() == null);
        if (style.shadowed() != before.shadowed()) text.setShadowed(style.shadowed());
        if (style.seeThrough() != before.seeThrough()) text.setSeeThrough(style.seeThrough());
        if (style.alignment() != before.alignment()) text.setAlignment(style.alignment());
        if (style.textOpacity() != before.textOpacity()) text.setTextOpacity((byte) style.textOpacity());
        final var lineWidth = style.lineWidth() != null ? style.lineWidth() : LINE_WIDTH;
        if (lineWidth != text.getLineWidth()) text.setLineWidth(lineWidth);
    }

    private Effect<Boolean> change(final Supplier<Boolean> change) {
        return Effect.defer(() -> Effect.on(PaperEffects.region(getLocation()), change::get));
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(display) ? Optional.of(type.cast(display)) : Optional.empty();
    }
}
