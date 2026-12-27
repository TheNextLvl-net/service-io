package net.thenextlvl.service.blocklog;

import java.util.UUID;

/**
 * A player who changed something.
 *
 * @param uniqueId the ID of the player
 * @since 3.0.0
 */
public record PlayerActor(UUID uniqueId) implements Actor {
}
