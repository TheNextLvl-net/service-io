package net.thenextlvl.service.blocklog;

import org.bukkit.entity.EntityType;

import java.util.UUID;

/**
 * An entity that changed something and is not a player.
 *
 * @param uniqueId the ID of the entity, which may no longer exist
 * @param type     the type of the entity
 * @since 3.0.0
 */
public record EntityActor(UUID uniqueId, EntityType type) implements Actor {
}
