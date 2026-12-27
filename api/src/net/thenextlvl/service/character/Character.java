package net.thenextlvl.service.character;

import net.kyori.adventure.text.Component;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.FeatureHolder;
import net.thenextlvl.service.NativeAccess;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

/**
 * A character, also known as NPC: a player or another entity that stands somewhere and that players can click.
 * <pre>{@code
 * character.setDisplayName(Component.text("Shop", NamedTextColor.GOLD)).fork();
 * character.lookAt(player.getLocation()).fork();
 * character.require(Glowing.class).setGlowColor(NamedTextColor.RED).fork();
 * }</pre>
 * What not every plugin can do is a {@link net.thenextlvl.service.Feature feature}:
 * {@link net.thenextlvl.service.feature.Persistence}, {@link net.thenextlvl.service.feature.Viewers},
 * {@link net.thenextlvl.service.feature.ViewPermission} and those in
 * the package {@code net.thenextlvl.service.character.feature}. Some depend on the type, only a player has a skin for example.
 * <p>
 * Characters of plugins that use entities have the entity as {@link #unwrap(Class) native object} while they are
 * loaded: {@code character.unwrap(Entity.class)}.
 *
 * @see CharacterController
 * @since 2.2.0
 */
public interface Character extends FeatureHolder, NativeAccess {
    /**
     * Returns what identifies the character. The plugin decides whether that is a name, a number or a random ID, but it
     * never changes, so it can be stored to {@linkplain CharacterController#getCharacter(String) find the character}
     * again.
     *
     * @return the ID
     * @since 3.0.0
     */
    @Contract(pure = true)
    String getId();

    /**
     * Returns the type of entity the character looks like.
     *
     * @return the type
     * @since 2.2.0
     */
    @Contract(pure = true)
    EntityType getType();

    /**
     * Returns the name players see above the character.
     *
     * @return the name, which is empty if there is none
     * @since 2.2.0
     */
    @Contract(pure = true)
    Component getDisplayName();

    /**
     * Sets the name players see above the character. Some plugins do not keep everything, such as fonts.
     *
     * @param name the name, or an empty component to show none
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setDisplayName(Component name);

    /**
     * Returns the location of the character, even if it is not spawned.
     *
     * @return a copy of the location
     * @since 2.2.0
     */
    @Contract(value = "-> new", pure = true)
    Location getLocation();

    /**
     * Moves the character.
     *
     * @param location the new location, which can be in another world
     * @return a lazy effect that produces whether something changed; it fails with an
     * {@link UnsupportedOperationException} if the plugin cannot move characters to another world
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> teleport(Location location);

    /**
     * Turns the character to a location in the same world. It keeps looking there unless it
     * {@linkplain net.thenextlvl.service.character.feature.LookAtPlayers looks at players}.
     *
     * @param target the location to look at, from the feet of the character
     * @return a lazy effect that produces whether something changed; it fails with an {@link IllegalArgumentException}
     * if the location is in another world
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Boolean> lookAt(final Location target) {
        final var direction = target.clone();
        return Effect.defer(() -> {
            final var location = getLocation();
            if (!location.getWorld().equals(direction.getWorld()))
                throw new IllegalArgumentException("The character is in another world");
            final var vector = direction.toVector().subtract(location.toVector());
            return vector.isZero() ? Effect.succeed(false) : teleport(location.setDirection(vector));
        });
    }

    /**
     * Checks whether the character is there. A character that is not spawned keeps its location and everything else.
     *
     * @return {@code true} if the character is spawned
     * @since 2.2.0
     */
    @Contract(pure = true)
    boolean isSpawned();

    /**
     * Spawns or removes the character without deleting it.
     *
     * @param spawned whether the character is there
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setSpawned(boolean spawned);

    /**
     * Checks whether a player may see the character, no matter how far away they are.
     *
     * @param player the player
     * @return {@code true} if the character is shown to the player once they are close enough and it is spawned
     * @since 2.2.0
     */
    @Contract(pure = true)
    boolean canSee(Player player);
}
