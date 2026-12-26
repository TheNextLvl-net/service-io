package net.thenextlvl.service.hologram.line;

import org.bukkit.entity.EntityType;

/**
 * A line that shows an entity.
 *
 * @param type the type of the entity
 * @since 3.0.0
 */
public record EntityLine(EntityType type) implements HologramLine {
}
