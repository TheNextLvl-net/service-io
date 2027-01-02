package net.thenextlvl.service.hologram.line;

import org.bukkit.block.data.BlockData;

/**
 * A line that shows a block. Some plugins only keep the type of the block.
 *
 * @param block    the block
 * @param settings what the line has besides its content
 * @since 3.0.0
 */
public record BlockLine(BlockData block, LineSettings settings) implements HologramLine {
    /**
     * Creates a line that shows a block.
     *
     * @since 3.0.0
     */
    public BlockLine {
        block = block.clone();
    }

    /**
     * Creates a line with the default settings.
     *
     * @param block the block
     * @since 3.0.0
     */
    public BlockLine(final BlockData block) {
        this(block, LineSettings.DEFAULT);
    }

    @Override
    public BlockLine withSettings(final LineSettings settings) {
        return new BlockLine(block, settings);
    }

    @Override
    public BlockData block() {
        return block.clone();
    }
}
