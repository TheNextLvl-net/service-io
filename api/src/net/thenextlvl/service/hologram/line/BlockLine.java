package net.thenextlvl.service.hologram.line;

import org.bukkit.block.data.BlockData;

/**
 * A line that shows a block. Some plugins only keep the type of the block.
 *
 * @param block the block
 * @since 3.0.0
 */
public record BlockLine(BlockData block) implements HologramLine {
    /**
     * Creates a line that shows a block.
     */
    public BlockLine {
        block = block.clone();
    }

    @Override
    public BlockData block() {
        return block.clone();
    }
}
