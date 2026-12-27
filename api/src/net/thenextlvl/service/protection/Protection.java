package net.thenextlvl.service.protection;

import net.thenextlvl.service.protection.feature.Movement;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.util.function.Predicate;

/**
 * Asks all installed protection plugins at once. Something is allowed if none of them forbids it, and everything is
 * allowed without a protection plugin.
 * <pre>{@code
 * if (!Protection.canDestroy(player, block.getLocation())) return;
 * }</pre>
 * Everything that {@link ProtectionController} says about entities, blocks and threads applies here as well.
 *
 * @see ProtectionController
 * @since 3.0.0
 */
public final class Protection {
    private Protection() {
    }

    /**
     * Checks whether all protection plugins allow an entity to place something.
     *
     * @param entity   the entity that wants to do it, or {@code null} if there is none
     * @param location the location
     * @return {@code true} if no plugin forbids it
     * @see ProtectionController#canPlace(Entity, Location)
     * @since 3.0.0
     */
    @Contract(pure = true)
    public static boolean canPlace(final @Nullable Entity entity, final Location location) {
        return all(controller -> controller.canPlace(entity, location));
    }

    /**
     * Checks whether all protection plugins allow an entity to destroy something.
     *
     * @param entity   the entity that wants to do it, or {@code null} if there is none
     * @param location the location
     * @return {@code true} if no plugin forbids it
     * @see ProtectionController#canDestroy(Entity, Location)
     * @since 3.0.0
     */
    @Contract(pure = true)
    public static boolean canDestroy(final @Nullable Entity entity, final Location location) {
        return all(controller -> controller.canDestroy(entity, location));
    }

    /**
     * Checks whether all protection plugins allow an entity to replace something.
     *
     * @param entity   the entity that wants to do it, or {@code null} if there is none
     * @param location the location
     * @return {@code true} if no plugin forbids it
     * @see ProtectionController#canEdit(Entity, Location)
     * @since 3.0.0
     */
    @Contract(pure = true)
    public static boolean canEdit(final @Nullable Entity entity, final Location location) {
        return all(controller -> controller.canEdit(entity, location));
    }

    /**
     * Checks whether all protection plugins allow an entity to use the block at a location.
     *
     * @param entity   the entity that wants to do it, or {@code null} if there is none
     * @param location the location
     * @return {@code true} if no plugin forbids it
     * @see ProtectionController#canInteract(Entity, Location)
     * @since 3.0.0
     */
    @Contract(pure = true)
    public static boolean canInteract(final @Nullable Entity entity, final Location location) {
        return all(controller -> controller.canInteract(entity, location));
    }

    /**
     * Checks whether all protection plugins allow an entity to use another entity.
     *
     * @param entity     the entity that wants to do it, or {@code null} if there is none
     * @param interacted the other entity
     * @return {@code true} if no plugin forbids it
     * @see ProtectionController#canInteract(Entity, Entity)
     * @since 3.0.0
     */
    @Contract(pure = true)
    public static boolean canInteract(final @Nullable Entity entity, final Entity interacted) {
        return all(controller -> controller.canInteract(entity, interacted));
    }

    /**
     * Checks whether all protection plugins allow an entity to trigger the block at a location by stepping on it.
     *
     * @param entity   the entity that wants to do it, or {@code null} if there is none
     * @param location the location
     * @return {@code true} if no plugin forbids it
     * @see ProtectionController#canInteractPhysical(Entity, Location)
     * @since 3.0.0
     */
    @Contract(pure = true)
    public static boolean canInteractPhysical(final @Nullable Entity entity, final Location location) {
        return all(controller -> controller.canInteractPhysical(entity, location));
    }

    /**
     * Checks whether all protection plugins allow an entity to trample the block at a location.
     *
     * @param entity   the entity that wants to do it, or {@code null} if there is none
     * @param location the location
     * @return {@code true} if no plugin forbids it
     * @see ProtectionController#canTrample(Entity, Location)
     * @since 3.0.0
     */
    @Contract(pure = true)
    public static boolean canTrample(final @Nullable Entity entity, final Location location) {
        return all(controller -> controller.canTrample(entity, location));
    }

    /**
     * Checks whether all protection plugins allow an entity to shear another entity.
     *
     * @param entity  the entity that wants to do it, or {@code null} if there is none
     * @param sheared the other entity
     * @return {@code true} if no plugin forbids it
     * @see ProtectionController#canShear(Entity, Entity)
     * @since 3.0.0
     */
    @Contract(pure = true)
    public static boolean canShear(final @Nullable Entity entity, final Entity sheared) {
        return all(controller -> controller.canShear(entity, sheared));
    }

    /**
     * Checks whether all protection plugins allow an entity to attack another entity.
     *
     * @param attacker the entity that wants to do it
     * @param victim   the other entity
     * @return {@code true} if no plugin forbids it
     * @see ProtectionController#canAttack(Entity, Entity)
     * @since 3.0.0
     */
    @Contract(pure = true)
    public static boolean canAttack(final Entity attacker, final Entity victim) {
        return all(controller -> controller.canAttack(attacker, victim));
    }

    /**
     * Checks whether all protection plugins allow an entity to knock back another entity.
     *
     * @param source the entity that wants to do it
     * @param target the other entity
     * @return {@code true} if no plugin forbids it
     * @see ProtectionController#canKnockback(Entity, Entity)
     * @since 3.0.0
     */
    @Contract(pure = true)
    public static boolean canKnockback(final Entity source, final Entity target) {
        return all(controller -> controller.canKnockback(source, target));
    }

    /**
     * Checks whether all protection plugins allow an entity to enter the area at a location.
     *
     * @param entity   the entity that wants to do it, or {@code null} if there is none
     * @param location the location
     * @return {@code true} if no plugin forbids it
     * @see Movement#canEnter(Entity, Location)
     * @since 3.0.0
     */
    @Contract(pure = true)
    public static boolean canEnter(final @Nullable Entity entity, final Location location) {
        return all(controller -> controller.getFeature(Movement.class)
                .map(movement -> movement.canEnter(entity, location)).orElse(true));
    }

    /**
     * Checks whether all protection plugins allow an entity to leave the area at a location.
     *
     * @param entity   the entity that wants to do it, or {@code null} if there is none
     * @param location the location
     * @return {@code true} if no plugin forbids it
     * @see Movement#canLeave(Entity, Location)
     * @since 3.0.0
     */
    @Contract(pure = true)
    public static boolean canLeave(final @Nullable Entity entity, final Location location) {
        return all(controller -> controller.getFeature(Movement.class)
                .map(movement -> movement.canLeave(entity, location)).orElse(true));
    }

    private static boolean all(final Predicate<ProtectionController> allows) {
        for (final var registration : Bukkit.getServicesManager().getRegistrations(ProtectionController.class))
            if (!allows.test(registration.getProvider())) return false;
        return true;
    }
}
