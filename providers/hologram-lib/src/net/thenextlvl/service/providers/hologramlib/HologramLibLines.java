package net.thenextlvl.service.providers.hologramlib;

import com.github.retrooper.packetevents.protocol.world.states.WrappedBlockState;
import com.maximde.hologramlib.hologram.BlockHologram;
import com.maximde.hologramlib.hologram.HologramManager;
import com.maximde.hologramlib.hologram.ItemHologram;
import com.maximde.hologramlib.hologram.RenderMode;
import com.maximde.hologramlib.hologram.TextHologram;
import io.github.retrooper.packetevents.util.SpigotConversionUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.thenextlvl.service.hologram.line.BlockLine;
import net.thenextlvl.service.hologram.line.HologramLine;
import net.thenextlvl.service.hologram.line.ItemLine;
import net.thenextlvl.service.hologram.line.LineSettings;
import net.thenextlvl.service.hologram.line.TextLine;
import org.bukkit.Location;
import org.jspecify.annotations.NullMarked;

import java.util.List;

/**
 * Translates between lines and the holograms of HologramLib, which show either text or one item or block.
 */
@NullMarked
final class HologramLibLines {
    /**
     * The background of the game, while that of HologramLib is transparent.
     */
    static final int DEFAULT_BACKGROUND = 0x40000000;

    private HologramLibLines() {
    }

    static boolean canDisplay(final List<? extends HologramLine> lines) {
        return lines.stream().allMatch(line -> line.settings().equals(LineSettings.DEFAULT))
                && (lines.stream().allMatch(TextLine.class::isInstance)
                || lines.size() == 1 && (lines.getFirst() instanceof ItemLine || lines.getFirst() instanceof BlockLine));
    }

    static com.maximde.hologramlib.hologram.Hologram<?> spawn(final HologramManager manager, final String name, final Location location, final List<HologramLine> lines) {
        return switch (lines.isEmpty() ? null : lines.getFirst()) {
            case final ItemLine ignored ->
                    manager.spawn(write(new ItemHologram(name, RenderMode.ALL), lines), location);
            case final BlockLine ignored ->
                    manager.spawn(write(new BlockHologram(name, RenderMode.ALL), lines), location);
            case null, default -> manager.spawn(write(new TextHologram(name, RenderMode.ALL)
                    .setBackgroundColor(DEFAULT_BACKGROUND).setShadow(false), lines), location);
        };
    }

    static List<HologramLine> read(final com.maximde.hologramlib.hologram.Hologram<?> hologram) {
        return switch (hologram) {
            case final TextHologram text -> read(text.getTextAsComponent());
            case final ItemHologram item ->
                    List.of(HologramLine.item(SpigotConversionUtil.toBukkitItemStack(item.getItem())));
            case final BlockHologram block -> List.of(HologramLine.block(
                    SpigotConversionUtil.toBukkitBlockData(WrappedBlockState.getByGlobalId(block.getBlock()))));
            default -> List.of();
        };
    }

    private static List<HologramLine> read(final Component text) {
        return Component.empty().equals(text) ? List.of() : List.copyOf(new TextLine(text).split());
    }

    static <H extends com.maximde.hologramlib.hologram.Hologram<?>> H write(final H hologram, final List<HologramLine> lines) {
        if (canDisplay(lines)) switch (hologram) {
            case final TextHologram text when lines.stream().allMatch(TextLine.class::isInstance) -> {
                text.setText(Component.join(JoinConfiguration.newlines(), lines.stream().map(line -> ((TextLine) line).text()).toList()));
                return hologram;
            }
            case final ItemHologram item when !lines.isEmpty() && lines.getFirst() instanceof ItemLine(
                    final var stack, final var ignored
            ) -> {
                item.setItem(SpigotConversionUtil.fromBukkitItemStack(stack));
                return hologram;
            }
            case final BlockHologram block when !lines.isEmpty() && lines.getFirst() instanceof BlockLine(
                    final var state, final var ignored
            ) -> {
                block.setBlock(SpigotConversionUtil.fromBukkitBlockData(state).getGlobalId());
                return hologram;
            }
            default -> {
            }
        }
        throw new UnsupportedOperationException("A HologramLib hologram shows either text or one item or block and cannot"
                + " switch between them; this one is a " + hologram.getClass().getSimpleName());
    }
}
