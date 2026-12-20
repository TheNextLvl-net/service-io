package net.thenextlvl.service.plugin.converter;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.hologram.Hologram;
import net.thenextlvl.service.hologram.HologramCapability;
import net.thenextlvl.service.hologram.HologramController;
import net.thenextlvl.service.hologram.line.BlockHologramLine;
import net.thenextlvl.service.hologram.line.DisplayHologramLine;
import net.thenextlvl.service.hologram.line.EntityHologramLine;
import net.thenextlvl.service.hologram.line.HologramLine;
import net.thenextlvl.service.hologram.line.ItemHologramLine;
import net.thenextlvl.service.hologram.line.PagedHologramLine;
import net.thenextlvl.service.hologram.line.StaticHologramLine;
import net.thenextlvl.service.hologram.line.TextHologramLine;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

import java.util.List;

final class HologramConverter extends Converter<HologramController> {
    public HologramConverter(final Plugin plugin, final HologramController source, final HologramController target) {
        super(plugin, source, target);
    }

    @Override
    public Effect<@Nullable Void> convert() {
        return Effect.sync(this::pending).flatMap(pending -> isolateAll(pending,
                hologram -> "hologram '" + hologram.getName() + "'",
                hologram -> Effect.on(PaperEffects.region(hologram.getLocation()), () -> convert(hologram))));
    }

    private List<Hologram> pending() {
        final var holograms = source.getHolograms().toList();
        holograms.forEach(this::checkCapabilities);
        if (report.isBlocked()) return List.of();

        return holograms.stream().filter(hologram -> {
            if (target.getHologram(hologram.getName()).isEmpty()) return true;
            report.warn("Hologram '" + hologram.getName() + "' already exists in the target and was not converted");
            return false;
        }).toList();
    }

    private void checkCapabilities(final Hologram hologram) {
        final var name = "Hologram '" + hologram.getName() + "'";
        if (hologram.getLineCount() > 1 && !target.hasCapability(HologramCapability.MULTILINE))
            report.block(name + " has " + hologram.getLineCount() + " lines, but the target only supports single line holograms");
        hologram.forEach(line -> {
            if (line instanceof final PagedHologramLine paged) {
                require(HologramCapability.PAGINATION, name + " has a paged line");
                paged.forEachPage(page -> checkLine(page, name));
            } else checkLine(line, name);
        });
    }

    private void checkLine(final HologramLine line, final String name) {
        switch (line) {
            case final TextHologramLine ignored -> require(HologramCapability.TEXT_LINES, name + " has a text line");
            case final ItemHologramLine ignored -> require(HologramCapability.ITEM_LINES, name + " has an item line");
            case final BlockHologramLine ignored -> require(HologramCapability.BLOCK_LINES, name + " has a block line");
            case final EntityHologramLine ignored ->
                    require(HologramCapability.ENTITY_LINES, name + " has an entity line");
            default -> report.block(name + " has an unknown line type " + line.getClass().getName());
        }
    }

    private void require(final HologramCapability capability, final String reason) {
        if (!target.hasCapability(capability))
            report.block(reason + ", but the target lacks the " + capability.name() + " capability");
    }

    private @Nullable Void convert(final Hologram hologram) {
        final var created = target.createHologram(hologram.getName(), hologram.getLocation());
        final var name = "Hologram '" + hologram.getName() + "'";
        var index = 0;
        for (final var line : hologram) {
            final var where = name + " line " + ++index + ": ";
            switch (line) {
                case final TextHologramLine text -> copyFromText(text, created.addTextLine(), where);
                case final ItemHologramLine item -> copyFromItem(item, created.addItemLine(), where);
                case final BlockHologramLine block -> copyFromBlock(block, created.addBlockLine(), where);
                case final EntityHologramLine entity ->
                        copyFromEntity(entity, created.addEntityLine(entity.getEntityType()), where);
                case final PagedHologramLine paged -> copyFromPaged(paged, created.addPagedLine(), where);
                default -> throw new UnsupportedOperationException("Unknown hologram line type: " + line.getClass());
            }
        }
        created.addViewers(hologram.getViewers());
        report.expect(created.getViewers().containsAll(hologram.getViewers()), name + ": not all viewers were copied");
        copy(name + ": persistence", hologram.isPersistent(), created::setPersistent, created::isPersistent);
        copy(name + ": default visibility", hologram.isVisibleByDefault(), created::setVisibleByDefault, created::isVisibleByDefault);
        copy(name + ": view permission", hologram.getViewPermission(),
                permission -> created.setViewPermission(permission.orElse(null)), created::getViewPermission);
        created.persist();
        return null;
    }

    private void copyFromPaged(final PagedHologramLine paged, final PagedHologramLine newLine, final String where) {
        copy(where + "interval", paged.getInterval(), newLine::setInterval, newLine::getInterval);
        copy(where + "paused", paged.isPaused(), newLine::setPaused, newLine::isPaused);
        copy(where + "random order", paged.isRandomOrder(), newLine::setRandomOrder, newLine::isRandomOrder);
        copyFrom(paged, newLine, where);

        final var page = new int[]{0};
        paged.forEachPage(line -> {
            final var at = where + "page " + ++page[0] + ": ";
            switch (line) {
                case final TextHologramLine text -> copyFromText(text, newLine.addTextPage(), at);
                case final ItemHologramLine item -> copyFromItem(item, newLine.addItemPage(), at);
                case final BlockHologramLine block -> copyFromBlock(block, newLine.addBlockPage(), at);
                case final EntityHologramLine entity ->
                        copyFromEntity(entity, newLine.addEntityPage(entity.getEntityType()), at);
                default -> throw new UnsupportedOperationException("Unknown hologram line type: " + line.getClass());
            }
        });
    }

    private void copyFrom(final HologramLine old, final HologramLine newLine, final String where) {
        copy(where + "view permission", old.getViewPermission(),
                permission -> newLine.setViewPermission(permission.orElse(null)), newLine::getViewPermission);
    }

    private void copyFromText(final TextHologramLine text, final TextHologramLine newLine, final String where) {
        copy(where + "alignment", text.getAlignment(), newLine::setAlignment, newLine::getAlignment);
        copy(where + "text", text.getUnparsedText(), value -> newLine.setUnparsedText(value.orElse(null)), newLine::getUnparsedText);
        copy(where + "line width", text.getLineWidth(), newLine::setLineWidth, newLine::getLineWidth);
        copy(where + "shadow", text.isShadowed(), newLine::setShadowed, newLine::isShadowed);
        copy(where + "see-through", text.isSeeThrough(), newLine::setSeeThrough, newLine::isSeeThrough);
        copy(where + "background color", text.getBackgroundColor(), value -> newLine.setBackgroundColor(value.orElse(null)), newLine::getBackgroundColor);
        copy(where + "text opacity", text.getTextOpacity(), newLine::setTextOpacity, newLine::getTextOpacity);
        copyFromStatic(text, newLine, where);
    }

    private void copyFromBlock(final BlockHologramLine block, final BlockHologramLine newLine, final String where) {
        copy(where + "block", block.getBlock(), newLine::setBlock, newLine::getBlock);
        copyFromStatic(block, newLine, where);
    }

    private void copyFromItem(final ItemHologramLine item, final ItemHologramLine newLine, final String where) {
        copy(where + "item", item.getItemStack(), newLine::setItemStack, newLine::getItemStack);
        copy(where + "player head", item.isPlayerHead(), newLine::setPlayerHead, newLine::isPlayerHead);
        copy(where + "display transform", item.getItemDisplayTransform(), newLine::setItemDisplayTransform, newLine::getItemDisplayTransform);
        copyFromStatic(item, newLine, where);
    }

    private void copyFromEntity(final EntityHologramLine entity, final EntityHologramLine newLine, final String where) {
        copy(where + "scale", entity.getScale(), newLine::setScale, newLine::getScale);
        copyFromStatic(entity, newLine, where);
    }

    private void copyFromStatic(final StaticHologramLine old, final StaticHologramLine newLine, final String where) {
        copyFrom(old, newLine, where);
        copy(where + "glowing", old.isGlowing(), newLine::setGlowing, newLine::isGlowing);
        copy(where + "glow color", old.getGlowColor(), value -> newLine.setGlowColor(value.orElse(null)), newLine::getGlowColor);
        copy(where + "billboard", old.getBillboard(), newLine::setBillboard, newLine::getBillboard);
        copy(where + "offset", old.getOffset(), newLine::setOffset, newLine::getOffset);

        if (!(old instanceof final DisplayHologramLine oldDisplay)) return;
        if (!(newLine instanceof final DisplayHologramLine newDisplay)) {
            report.warn(where + "display properties were not copied, the target line is not display-backed");
            return;
        }
        copyFromDisplay(oldDisplay, newDisplay, where);
    }

    private void copyFromDisplay(final DisplayHologramLine old, final DisplayHologramLine newLine, final String where) {
        copy(where + "transformation", old.getTransformation(), newLine::setTransformation, newLine::getTransformation);
        copy(where + "interpolation duration", old.getInterpolationDuration(), newLine::setInterpolationDuration, newLine::getInterpolationDuration);
        copy(where + "teleport duration", old.getTeleportDuration(), newLine::setTeleportDuration, newLine::getTeleportDuration);
        copy(where + "view range", old.getViewRange(), newLine::setViewRange, newLine::getViewRange);
        copy(where + "shadow radius", old.getShadowRadius(), newLine::setShadowRadius, newLine::getShadowRadius);
        copy(where + "shadow strength", old.getShadowStrength(), newLine::setShadowStrength, newLine::getShadowStrength);
        copy(where + "display width", old.getDisplayWidth(), newLine::setDisplayWidth, newLine::getDisplayWidth);
        copy(where + "display height", old.getDisplayHeight(), newLine::setDisplayHeight, newLine::getDisplayHeight);
        copy(where + "interpolation delay", old.getInterpolationDelay(), newLine::setInterpolationDelay, newLine::getInterpolationDelay);
        copy(where + "brightness", old.getBrightness(), value -> newLine.setBrightness(value.orElse(null)), newLine::getBrightness);
    }
}
