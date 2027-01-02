package net.thenextlvl.effect.paper;

import java.io.Serial;

/**
 * The failure of a step that was meant to run on an entity's scheduler after the entity was removed.
 *
 * @since 3.0.0
 */
public final class EntityRemovedException extends IllegalStateException {
    @Serial
    private static final long serialVersionUID = 1L;

    /**
     * Creates the exception.
     *
     * @param entity a description of the removed entity
     * @since 3.0.0
     */
    public EntityRemovedException(final String entity) {
        super("The entity " + entity + " was removed before the effect could run on it");
    }
}
