package net.thenextlvl.service.blocklog;

/**
 * Something that a block log only knows by a name. This can be a cause such as fire or water, an entity without an ID,
 * a plugin that is no longer installed, or a player whose ID is not known.
 *
 * @param name the name, as the block log calls it
 * @since 3.0.0
 */
public record NamedActor(String name) implements Actor {
}
