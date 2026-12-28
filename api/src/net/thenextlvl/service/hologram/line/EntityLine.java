package net.thenextlvl.service.hologram.line;

import org.bukkit.entity.EntityType;

/**
 * A line that shows an entity.
 *
 * @param type     the type of the entity
 * @param settings what the line has besides its content
 * @since 3.0.0
 */
public record EntityLine(EntityType type, LineSettings settings) implements HologramLine {
    /**
     * Creates a line with the default settings.
     *
     * @param type the type of the entity
     * @since 3.0.0
     */
    public EntityLine(final EntityType type) {
        this(type, LineSettings.DEFAULT);
    }

    @Override
    public EntityLine withSettings(final LineSettings settings) {
        return new EntityLine(type, settings);
    }
}
