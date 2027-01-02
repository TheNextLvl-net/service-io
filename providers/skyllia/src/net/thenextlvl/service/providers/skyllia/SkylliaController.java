package net.thenextlvl.service.providers.skyllia;

import fr.euphyllia.skyllia.api.SkylliaAPI;
import fr.euphyllia.skyllia.api.skyblock.Island;
import fr.euphyllia.skyllia.api.skyblock.model.RoleType;
import net.thenextlvl.service.protection.Area;
import net.thenextlvl.service.protection.ProtectionController;
import net.thenextlvl.service.protection.feature.Areas;
import net.thenextlvl.service.protection.feature.Movement;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Container;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Vehicle;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Uses the same permissions as the listeners of Skyllia.
 */
@NullMarked
public final class SkylliaController implements ProtectionController, Areas, Movement {
    private final Plugin plugin;

    public SkylliaController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "Skyllia";
    }

    @Override
    public boolean canPlace(final @Nullable Entity entity, final Location location) {
        return canBuild(entity, location, "block.place", "place");
    }

    @Override
    public boolean canDestroy(final @Nullable Entity entity, final Location location) {
        final var island = island(location);
        if (island == null) return true;
        if (isSpawn(island, location) && !hasBypass(entity, "skyllia.island.spawn.break.bypass")) return false;
        return canBuild(entity, location, "block.break", "break");
    }

    private static boolean isSpawn(final Island island, final Location location) {
        final var spawn = island.getSpawnLocation(location.getWorld());
        return spawn != null && location.getWorld().equals(spawn.getWorld())
                && location.getBlockX() == spawn.getBlockX() && location.getBlockZ() == spawn.getBlockZ()
                && (location.getBlockY() == spawn.getBlockY() || location.getBlockY() == spawn.getBlockY() - 1);
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Location location) {
        if (!(location.getBlock().getState(false) instanceof Container))
            return canBuild(entity, location, "block.interact", "interact");
        final var island = island(location);
        return island == null || hasPermission(entity, island, "inventory.open", "inventory.open");
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Entity interacted) {
        return canBuild(entity, interacted.getLocation(), "entity.interact", "entity.interact");
    }

    @Override
    public boolean canInteractPhysical(final @Nullable Entity entity, final Location location) {
        return canBuild(entity, location, "block.physical", "physical");
    }

    /**
     * {@inheritDoc}
     * <p>
     * Skyllia only protects from players, and does not protect boats and minecarts.
     */
    @Override
    public boolean canAttack(final Entity attacker, final Entity victim) {
        if (!(actor(attacker) instanceof final Player player)) return true;
        if (victim instanceof Vehicle && !(victim instanceof LivingEntity)) return true;
        final var island = island(victim.getLocation());
        if (island == null) return true;
        if (victim instanceof Hanging && !(victim instanceof final ItemFrame frame && !frame.getItem().isEmpty()))
            return canBuild(player, victim.getLocation(), "decor.hanging.break", "decor.hanging.break");
        return hasPermission(player, island, "entity.damage", "entity.damage");
    }

    @Override
    public @Unmodifiable List<Area> getAreas(final Location location) {
        final var island = island(location);
        return island != null && island.isInside(location) ? List.of(new SkylliaArea(island)) : List.of();
    }

    @Override
    public boolean canEnter(final @Nullable Entity entity, final Location location) {
        final var island = island(location);
        return island == null
                || !island.isPrivateIsland()
                || hasPermission(entity, island, "player.teleport", "teleport");
    }

    @Override
    public boolean canLeave(final @Nullable Entity entity, final Location location) {
        return true;
    }

    private boolean canBuild(
            final @Nullable Entity entity, final Location location, final String permission, final String bypass
    ) {
        final var island = island(location);
        if (island == null || hasBypass(entity, "skyllia.player." + bypass + ".bypass")) return true;
        return hasPermission(entity, island, permission, bypass) && island.isInside(location);
    }

    private boolean hasPermission(
            final @Nullable Entity entity, final Island island, final String key, final String bypass
    ) {
        final var registry = SkylliaAPI.getPermissionRegistry();
        final var permission = registry.getIfPresent(new NamespacedKey(plugin, key));
        if (permission == null) return true;
        if (actor(entity) instanceof final Player player) return SkylliaAPI.getPermissionsManager()
                .hasPermission(player, island, permission, "skyllia.player." + bypass + ".bypass");
        return island.getCompiledPermissions().has(registry, RoleType.VISITOR, permission);
    }

    private static boolean hasBypass(final @Nullable Entity entity, final String permission) {
        return actor(entity) instanceof final Player player && player.hasPermission(permission);
    }

    private static @Nullable Object actor(final @Nullable Entity entity) {
        return entity instanceof final Projectile projectile ? projectile.getShooter() : entity;
    }

    private static @Nullable Island island(final Location location) {
        if (!SkylliaAPI.isWorldSkyblock(location.getWorld())) return null;
        return SkylliaAPI.getIslandByChunk(location.getBlockX() >> 4, location.getBlockZ() >> 4);
    }
}
