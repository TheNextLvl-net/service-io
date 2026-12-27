package net.thenextlvl.service.character;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Controller;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.List;
import java.util.Optional;

/**
 * The characters of a plugin.
 * <pre>{@code
 * final var characters = Services.require(CharacterController.class);
 * characters.createCharacter("shop", location)
 *         .flatMap(character -> character.setDisplayName(Component.text("Shop")))
 *         .fork();
 * }</pre>
 * Effects switch to the thread that owns the character by themselves, so they can be run from any thread. To handle
 * clicks, listen to {@link net.thenextlvl.service.character.event.PlayerInteractCharacterEvent}.
 *
 * @since 2.2.0
 */
public interface CharacterController extends Controller {
    /**
     * Returns a character by its {@linkplain Character#getId() ID}.
     *
     * @param id the ID
     * @return the character, or empty if there is none with the ID
     * @since 3.0.0
     */
    @Contract(pure = true)
    Optional<Character> getCharacter(String id);

    /**
     * Returns the character an entity belongs to. Many plugins only send characters to players, without an entity on the
     * server; none of them is found this way.
     *
     * @param entity the entity
     * @return the character, or empty if the entity is none
     * @since 2.2.0
     */
    @Contract(pure = true)
    default Optional<Character> getCharacter(final Entity entity) {
        return Optional.empty();
    }

    /**
     * Returns all characters, including those of other plugins. Characters that never were anywhere or whose world is
     * not loaded are left out.
     *
     * @return the characters
     * @since 2.2.0
     */
    @Unmodifiable
    @Contract(pure = true)
    List<Character> getCharacters();

    /**
     * Checks whether characters can have a type.
     *
     * @param type the type
     * @return {@code true} if {@link #createCharacter(String, Location, EntityType)} accepts the type
     * @since 3.0.0
     */
    @Contract(pure = true)
    boolean canCreate(EntityType type);

    /**
     * Creates and spawns a character. If it has {@link net.thenextlvl.service.feature.Persistence}, it is gone after a
     * restart unless that is changed; otherwise, the plugin decides whether it is saved.
     *
     * @param name     the name, which some plugins limit to letters, digits, dashes and underscores. It is what players
     *                 see until the {@linkplain Character#setDisplayName display name} is changed, but not always the
     *                 {@linkplain Character#getId() ID}
     * @param location the location
     * @param type     the type
     * @return a lazy effect that produces the character; it fails with an {@link IllegalArgumentException} if the plugin
     * does not accept the name or needs a unique one and it is taken, and with an
     * {@link UnsupportedOperationException} if characters {@linkplain #canCreate(EntityType) cannot have the type}
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Character> createCharacter(String name, Location location, EntityType type);

    /**
     * Creates and spawns a character that looks like a player, like
     * {@link #createCharacter(String, Location, EntityType)}.
     *
     * @param name     the name
     * @param location the location
     * @return a lazy effect that produces the character
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Character> createCharacter(final String name, final Location location) {
        return createCharacter(name, location, EntityType.PLAYER);
    }

    /**
     * Deletes a character, also from disk.
     *
     * @param character the character
     * @return a lazy effect that produces {@code true} if the character was deleted, {@code false} if it did not exist
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> deleteCharacter(Character character);
}
