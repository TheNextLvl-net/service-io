package net.thenextlvl.service.providers.iridiumskyblock;

import com.iridium.iridiumskyblock.IridiumSkyblock;
import com.iridium.iridiumskyblock.database.Island;
import com.iridium.iridiumskyblock.dependencies.iridiumteams.PermissionType;
import com.iridium.iridiumskyblock.dependencies.iridiumteams.Rank;
import com.iridium.iridiumskyblock.dependencies.iridiumteams.SettingType;
import net.thenextlvl.service.protection.Area;
import net.thenextlvl.service.protection.ProtectionController;
import net.thenextlvl.service.protection.feature.Areas;
import net.thenextlvl.service.protection.feature.Movement;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Vehicle;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * Uses the same permissions and settings as the listeners of IridiumSkyblock.
 */
@NullMarked
public final class IridiumSkyblockController implements ProtectionController, Areas, Movement {
    private final IridiumSkyblock plugin;

    public IridiumSkyblockController(final Plugin plugin) {
        this.plugin = (IridiumSkyblock) plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "IridiumSkyblock";
    }

    @Override
    public boolean canPlace(final @Nullable Entity entity, final Location location) {
        return isMob(entity) ? canGrief(entity, location) : isAllowed(entity, location, PermissionType.BLOCK_PLACE);
    }

    @Override
    public boolean canDestroy(final @Nullable Entity entity, final Location location) {
        if (isMob(entity)) return canGrief(entity, location);
        final var spawner = location.getBlock().getState(false) instanceof CreatureSpawner;
        return isAllowed(entity, location, spawner ? PermissionType.SPAWNERS : PermissionType.BLOCK_BREAK);
    }

    private boolean canGrief(final @Nullable Entity entity, final Location location) {
        return entity instanceof FallingBlock || !isDisabled(location, SettingType.ENTITY_GRIEF);
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Location location) {
        final var permission = permission(location.getBlock());
        return isAllowed(entity, location, PermissionType.BLOCK_BREAK)
                && (permission == null || isAllowed(entity, location, permission));
    }

    private static @Nullable PermissionType permission(final Block block) {
        if (block.getState(false) instanceof InventoryHolder) return PermissionType.OPEN_CONTAINERS;
        final var name = block.getType().name();
        if (name.contains("_DOOR") || name.contains("FENCE_GATE") || name.contains("TRAPDOOR"))
            return PermissionType.DOORS;
        if (name.contains("_BUTTON") || name.contains("_PRESSURE_PLATE")) return PermissionType.REDSTONE;
        return switch (block.getType()) {
            case LEVER, TRIPWIRE, TRIPWIRE_HOOK, SCULK_SENSOR, CALIBRATED_SCULK_SENSOR -> PermissionType.REDSTONE;
            default -> null;
        };
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Entity interacted) {
        return island(interacted.getLocation())
                .map(island -> isAllowed(entity, island, PermissionType.INTERACT))
                .orElse(true);
    }

    @Override
    public boolean canInteractPhysical(final @Nullable Entity entity, final Location location) {
        final var trampled = location.getBlock().getType() == Material.FARMLAND
                && isDisabled(location, SettingType.CROP_TRAMPLE);
        return !trampled && (isMob(entity) || canInteract(entity, location));
    }

    /**
     * {@inheritDoc}
     * <p>
     * IridiumSkyblock only protects entities other than players from direct attacks by players.
     */
    @Override
    public boolean canAttack(final Entity attacker, final Entity victim) {
        final var island = island(victim.getLocation()).orElse(null);
        if (island == null) return true;
        if (victim instanceof final Player target && !plugin.getConfiguration().allowPvPOnIslands) {
            if (plugin.getUserManager().getUser(target).getTeamID() != island.getId()) return false;
            if (actor(attacker) instanceof Player && !attacker.equals(victim)) return false;
        }
        return !(attacker instanceof Player)
                || isObject(victim)
                || isAllowed(attacker, island, PermissionType.KILL_MOBS);
    }

    /**
     * Hits on these are not reported as damage by an entity.
     */
    private static boolean isObject(final Entity entity) {
        if (entity instanceof final ItemFrame frame) return frame.getItem().isEmpty();
        return entity instanceof Hanging || entity instanceof Vehicle && !(entity instanceof LivingEntity);
    }

    @Override
    public List<Area> getAreas(final Location location) {
        return island(location).<List<Area>>map(island -> List.of(new IridiumSkyblockArea(island))).orElseGet(List::of);
    }

    @Override
    public boolean canEnter(final @Nullable Entity entity, final Location location) {
        final var island = island(location).orElse(null);
        if (island == null) return true;
        if (entity instanceof final Player player) return plugin.getIslandManager().canVisit(player, island);
        final var setting = plugin.getIslandManager().getTeamSetting(island, SettingType.TEAM_VISITING.getSettingKey());
        return setting == null || setting.getValue().equalsIgnoreCase("Enabled");
    }

    @Override
    public boolean canLeave(final @Nullable Entity entity, final Location location) {
        return true;
    }

    private boolean isAllowed(final @Nullable Entity entity, final Location location, final PermissionType permission) {
        return island(location).map(island -> isAllowed(entity, island, permission))
                .orElseGet(() -> !plugin.getIslandManager().isInSkyblockWorld(location.getWorld()));
    }

    private boolean isAllowed(final @Nullable Entity entity, final Island island, final PermissionType permission) {
        final var manager = plugin.getIslandManager();
        return actor(entity) instanceof final Player player
                ? manager.getTeamPermission(island, plugin.getUserManager().getUser(player), permission)
                : manager.getTeamPermission(island, Rank.VISITOR.getId(), permission.getPermissionKey());
    }

    private boolean isDisabled(final Location location, final SettingType type) {
        return island(location)
                .map(island -> plugin.getIslandManager().getTeamSetting(island, type.getSettingKey()))
                .filter(setting -> setting.getValue().equalsIgnoreCase("Disabled"))
                .isPresent();
    }

    private Optional<Island> island(final Location location) {
        return plugin.getIslandManager().getTeamViaLocation(location);
    }

    private static boolean isMob(final @Nullable Entity entity) {
        return entity != null && !(actor(entity) instanceof Player);
    }

    private static @Nullable Object actor(final @Nullable Entity entity) {
        return entity instanceof final Projectile projectile ? projectile.getShooter() : entity;
    }
}
