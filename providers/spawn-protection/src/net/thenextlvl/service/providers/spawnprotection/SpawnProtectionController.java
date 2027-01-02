package net.thenextlvl.service.providers.spawnprotection;

import net.thenextlvl.service.protection.Area;
import net.thenextlvl.service.protection.ProtectionController;
import net.thenextlvl.service.protection.feature.Areas;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * The spawn protection of the server, which is {@code spawn-protection} in the {@code server.properties}.
 * <p>
 * Operators can do everything, and nothing is protected as long as the server has no operators.
 */
@NullMarked
public final class SpawnProtectionController implements ProtectionController, Areas {
    private final Plugin plugin;

    public SpawnProtectionController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "SpawnProtection";
    }

    @Override
    public boolean canPlace(final @Nullable Entity entity, final Location location) {
        return isAllowed(entity, location);
    }

    @Override
    public boolean canDestroy(final @Nullable Entity entity, final Location location) {
        return isAllowed(entity, location);
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Location location) {
        return isAllowed(entity, location);
    }

    /**
     * {@inheritDoc}
     * <p>
     * The server does not protect entities from being used.
     */
    @Override
    public boolean canInteract(final @Nullable Entity entity, final Entity interacted) {
        return true;
    }

    /**
     * {@inheritDoc}
     * <p>
     * The server only protects farmland and turtle eggs. Everyone can step on pressure plates.
     */
    @Override
    public boolean canInteractPhysical(final @Nullable Entity entity, final Location location) {
        return switch (location.getBlock().getType()) {
            case FARMLAND, TURTLE_EGG -> canTrample(entity, location);
            default -> true;
        };
    }

    @Override
    public boolean canTrample(final @Nullable Entity entity, final Location location) {
        return isAllowed(entity, location);
    }

    /**
     * {@inheritDoc}
     * <p>
     * The server only protects paintings, armor stands and other decorations, and only from players who hit them directly.
     */
    @Override
    public boolean canAttack(final Entity attacker, final Entity victim) {
        return !(attacker instanceof Player) || !isDecoration(victim) || isAllowed(attacker, victim.getLocation());
    }

    private static boolean isDecoration(final Entity entity) {
        return entity instanceof Hanging
                || entity instanceof ArmorStand
                || entity.getType().getKey().getKey().equals("cushion");
    }

    @Override
    public @Unmodifiable List<Area> getAreas(final Location location) {
        return isProtected(location) ? List.of(new SpawnArea()) : List.of();
    }

    private boolean isAllowed(final @Nullable Entity entity, final Location location) {
        final var actor = entity instanceof final Projectile projectile ? projectile.getShooter() : entity;
        return actor instanceof final Player player && player.isOp() || !isProtected(location);
    }

    private boolean isProtected(final Location location) {
        final var server = plugin.getServer();
        final var radius = server.getSpawnRadius();
        if (radius <= 0) return false;
        final var world = respawnWorld();
        if (!world.equals(location.getWorld())) return false;
        final var spawn = world.getSpawnLocation();
        final var distance = Math.max(
                Math.abs(location.getBlockX() - spawn.getBlockX()), Math.abs(location.getBlockZ() - spawn.getBlockZ())
        );
        return distance <= radius && !server.getOperators().isEmpty();
    }

    /**
     * Returns the world where players spawn, which is always the first one on versions that cannot change it.
     */
    private World respawnWorld() {
        try {
            return plugin.getServer().getRespawnWorld();
        } catch (final NoSuchMethodError e) {
            return plugin.getServer().getWorlds().getFirst();
        }
    }
}
