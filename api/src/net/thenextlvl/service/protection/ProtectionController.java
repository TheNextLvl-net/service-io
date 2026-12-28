package net.thenextlvl.service.protection;

import net.thenextlvl.service.Controller;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

/**
 * Tells what a protection plugin allows, such as a plugin for regions, claims or locked blocks.
 * <p>
 * Several protection plugins can be installed, and something is only allowed if none of them forbids it. Use
 * {@link Protection} to ask all of them:
 * <pre>{@code
 * if (!Protection.canDestroy(player, block.getLocation())) return;
 * }</pre>
 * A controller only answers for its own plugin.
 * <p>
 * The entity that wants to do something can be {@code null} if there is none, for example for a machine that breaks
 * blocks. Only what everyone may do is allowed then. Plugins whose rules only know players treat other entities the
 * same way.
 * <p>
 * Whether something is allowed can depend on the block. Plugins look at the block that is at the location when they are
 * asked. It is the placed block during a {@link org.bukkit.event.block.BlockPlaceEvent}.
 * <p>
 * The answers are given immediately and the player is not notified. Call the methods on the thread that owns the
 * location.
 *
 * @since 3.0.0
 */
public interface ProtectionController extends Controller {
    /**
     * Checks whether an entity can place something.
     *
     * @param entity   the entity that wants to place something, or {@code null} if there is none
     * @param location where to place it
     * @return {@code true} if this plugin allows it
     * @since 3.0.0
     */
    @Contract(pure = true)
    boolean canPlace(@Nullable Entity entity, Location location);

    /**
     * Checks whether an entity can destroy something.
     *
     * @param entity   the entity that wants to destroy something, or {@code null} if there is none
     * @param location the location of what is destroyed
     * @return {@code true} if this plugin allows it
     * @since 3.0.0
     */
    @Contract(pure = true)
    boolean canDestroy(@Nullable Entity entity, Location location);

    /**
     * Checks whether an entity can replace something, which is both destroying and placing.
     *
     * @param entity   the entity that wants to edit something, or {@code null} if there is none
     * @param location the location to edit
     * @return {@code true} if this plugin allows it
     * @since 3.0.0
     */
    @Contract(pure = true)
    default boolean canEdit(final @Nullable Entity entity, final Location location) {
        return canPlace(entity, location) && canDestroy(entity, location);
    }

    /**
     * Checks whether an entity can use the block at a location, such as a door, a button or a chest.
     *
     * @param entity   the entity that wants to interact, or {@code null} if there is none
     * @param location the location of the block
     * @return {@code true} if this plugin allows it
     * @since 3.0.0
     */
    @Contract(pure = true)
    boolean canInteract(@Nullable Entity entity, Location location);

    /**
     * Checks whether an entity can use another entity, such as a villager, a minecart or an item frame.
     *
     * @param entity     the entity that wants to interact, or {@code null} if there is none
     * @param interacted the entity to interact with
     * @return {@code true} if this plugin allows it
     * @since 3.0.0
     */
    @Contract(pure = true)
    boolean canInteract(@Nullable Entity entity, Entity interacted);

    /**
     * Checks whether an entity can trigger the block at a location by stepping on it, such as a pressure plate.
     *
     * @param entity   the entity that steps on the block, or {@code null} if there is none
     * @param location the location of the block
     * @return {@code true} if this plugin allows it
     * @since 3.0.0
     */
    @Contract(pure = true)
    boolean canInteractPhysical(@Nullable Entity entity, Location location);

    /**
     * Checks whether an entity can trample the block at a location, such as farmland.
     * <p>
     * The same as {@link #canInteractPhysical(Entity, Location)} for plugins without a rule of their own for it.
     *
     * @param entity   the entity that tramples the block, or {@code null} if there is none
     * @param location the location of the block
     * @return {@code true} if this plugin allows it
     * @since 3.0.0
     */
    @Contract(pure = true)
    default boolean canTrample(final @Nullable Entity entity, final Location location) {
        return canInteractPhysical(entity, location);
    }

    /**
     * Checks whether an entity can shear another entity.
     * <p>
     * The same as {@link #canInteract(Entity, Entity)} for plugins without a rule of their own for it.
     *
     * @param entity  the entity that wants to shear, or {@code null} if there is none
     * @param sheared the entity to shear
     * @return {@code true} if this plugin allows it
     * @since 3.0.0
     */
    @Contract(pure = true)
    default boolean canShear(final @Nullable Entity entity, final Entity sheared) {
        return canInteract(entity, sheared);
    }

    /**
     * Checks whether an entity can attack another entity.
     *
     * @param attacker the entity that attacks. For projectiles, this is the shooter
     * @param victim   the entity that is attacked
     * @return {@code true} if this plugin allows it
     * @since 3.0.0
     */
    @Contract(pure = true)
    boolean canAttack(Entity attacker, Entity victim);

    /**
     * Checks whether an entity can knock back another entity.
     * <p>
     * The same as {@link #canAttack(Entity, Entity)} for plugins without a rule of their own for it.
     *
     * @param source the entity that causes the knockback
     * @param target the entity that is knocked back
     * @return {@code true} if this plugin allows it
     * @since 3.0.0
     */
    @Contract(pure = true)
    default boolean canKnockback(final Entity source, final Entity target) {
        return canAttack(source, target);
    }
}
