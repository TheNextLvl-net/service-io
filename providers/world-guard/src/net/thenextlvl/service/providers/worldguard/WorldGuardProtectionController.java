package net.thenextlvl.service.providers.worldguard;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.bukkit.BukkitWorldConfiguration;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.bukkit.util.Entities;
import com.sk89q.worldguard.bukkit.util.Materials;
import com.sk89q.worldguard.domains.Association;
import com.sk89q.worldguard.protection.association.Associables;
import com.sk89q.worldguard.protection.association.DelayedRegionOverlapAssociation;
import com.sk89q.worldguard.protection.association.RegionAssociable;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import com.sk89q.worldguard.protection.regions.RegionQuery;
import net.thenextlvl.service.protection.Area;
import net.thenextlvl.service.protection.ProtectionController;
import net.thenextlvl.service.protection.feature.Areas;
import net.thenextlvl.service.protection.feature.Movement;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.stream.StreamSupport;

/**
 * Uses the same flags as the listeners of WorldGuard.
 */
@NullMarked
public final class WorldGuardProtectionController implements ProtectionController, Areas, Movement {
    private final Plugin plugin;

    public WorldGuardProtectionController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "WorldGuard";
    }

    @Override
    public boolean canPlace(final @Nullable Entity entity, final Location location) {
        return Materials.isFire(location.getBlock().getType())
                ? canBuild(entity, location, Flags.BLOCK_PLACE, Flags.LIGHTER)
                : canBuild(entity, location, Flags.BLOCK_PLACE);
    }

    @Override
    public boolean canDestroy(final @Nullable Entity entity, final Location location) {
        return canBuild(entity, location, Flags.BLOCK_BREAK);
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Location location) {
        return canBuild(entity, location, useFlags(location.getBlock().getType()));
    }

    private static StateFlag[] useFlags(final Material type) {
        if (Materials.isConsideredBuildingIfUsed(type)) return new StateFlag[0];
        if (Materials.isInventoryBlock(type)) return new StateFlag[]{Flags.CHEST_ACCESS};
        if (Materials.isAnvil(type)) return new StateFlag[]{Flags.USE_ANVIL};
        if (Materials.isBed(type)) return new StateFlag[]{Flags.INTERACT, Flags.SLEEP};
        if (type == Material.RESPAWN_ANCHOR) return new StateFlag[]{Flags.INTERACT, Flags.RESPAWN_ANCHORS};
        if (type == Material.TNT) return new StateFlag[]{Flags.INTERACT, Flags.TNT};
        if (Materials.isUseFlagApplicable(type)) return new StateFlag[]{Flags.INTERACT, Flags.USE};
        return new StateFlag[]{Flags.INTERACT};
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Entity interacted) {
        final var location = interacted.getLocation();
        if (isAlwaysUsable(interacted)) return true;
        if (interacted instanceof final ItemFrame frame && !frame.getItem().isEmpty())
            return canBuild(entity, location, Flags.ITEM_FRAME_ROTATE);
        if (Entities.isConsideredBuildingIfUsed(interacted)) return canBuild(entity, location);
        if (Entities.isRiddenOnUse(interacted)) return canBuild(entity, location, Flags.RIDE, Flags.INTERACT);
        if (interacted instanceof InventoryHolder && Entities.isVehicle(interacted.getType()))
            return canBuild(entity, location, Flags.CHEST_ACCESS);
        return canBuild(entity, location, Flags.INTERACT);
    }

    private static boolean isAlwaysUsable(final Entity entity) {
        return Entities.isHostile(entity)
                || Entities.isAmbient(entity)
                || entity instanceof Player
                || Entities.isNPC(entity);
    }

    @Override
    public boolean canInteractPhysical(final @Nullable Entity entity, final Location location) {
        final var type = location.getBlock().getType();
        if (type == Material.FARMLAND || type == Material.TURTLE_EGG || type == Material.SNIFFER_EGG)
            return canTrample(entity, location);
        if (type == Material.BIG_DRIPLEAF) return canBuild(entity, location, Flags.INTERACT, Flags.USE_DRIPLEAF);
        return canInteract(entity, location);
    }

    @Override
    public boolean canTrample(final @Nullable Entity entity, final Location location) {
        return canBuild(entity, location, Flags.BLOCK_BREAK, Flags.TRAMPLE_BLOCKS)
                && canBuild(entity, location, Flags.BLOCK_PLACE, Flags.TRAMPLE_BLOCKS);
    }

    @Override
    public boolean canShear(final @Nullable Entity entity, final Entity sheared) {
        if (Entities.isRiddenOnUse(sheared)) return canBuild(entity, sheared.getLocation());
        return canInteract(entity, sheared);
    }

    @Override
    public boolean canAttack(final Entity attacker, final Entity victim) {
        final var location = victim.getLocation();
        if (Entities.isHostile(victim) || Entities.isAmbient(victim) || Entities.isNPC(victim)) return true;
        if (Entities.isVehicle(victim.getType())) return canBuild(attacker, location, Flags.DESTROY_VEHICLE);
        if (Entities.isConsideredBuildingIfUsed(victim)) return canBuild(attacker, location);
        if (victim instanceof Player) return canAttackPlayer(attacker, victim);
        if (Entities.isNonHostile(victim)) return canBuild(attacker, location, Flags.DAMAGE_ANIMALS);
        return canBuild(attacker, location, Flags.INTERACT);
    }

    private boolean canAttackPlayer(final Entity attacker, final Entity victim) {
        final var at = BukkitAdapter.adapt(victim.getLocation());
        if (!isEnabled(victim.getWorld())) return true;
        if (!isPlayer(attacker))
            return query().queryState(at, associable(attacker), Flags.MOB_DAMAGE) != StateFlag.State.DENY;
        if (attacker.equals(victim)) return true;
        final var player = WorldGuardPlugin.inst().wrapPlayer((Player) attacker);
        return query().testBuild(at, player, Flags.PVP)
                && query().queryState(player.getLocation(), player, Flags.PVP) != StateFlag.State.DENY
                && query().queryState(at, player, Flags.PVP) != StateFlag.State.DENY;
    }

    @Override
    public boolean canEnter(final @Nullable Entity entity, final Location location) {
        return isExempt(entity, location)
                || query().testState(BukkitAdapter.adapt(location), associable(entity), Flags.ENTRY);
    }

    @Override
    public boolean canLeave(final @Nullable Entity entity, final Location location) {
        return isExempt(entity, location)
                || query().testState(BukkitAdapter.adapt(location), associable(entity), Flags.EXIT);
    }

    @Override
    public @Unmodifiable List<Area> getAreas(final Location location) {
        return StreamSupport.stream(query().getApplicableRegions(BukkitAdapter.adapt(location)).spliterator(), false)
                .filter(region -> !region.getId().equals(ProtectedRegion.GLOBAL_REGION))
                .<Area>map(WorldGuardArea::new).toList();
    }

    private boolean canBuild(final @Nullable Entity entity, final Location location, final StateFlag... flags) {
        return isExempt(entity, location)
                || query().testBuild(BukkitAdapter.adapt(location), associable(entity), flags);
    }

    private static boolean isExempt(final @Nullable Entity entity, final Location location) {
        if (!isEnabled(location.getWorld())) return true;
        if (entity == null || !isPlayer(entity)) return false;
        return WorldGuard.getInstance().getPlatform().getSessionManager()
                .hasBypass(
                        WorldGuardPlugin.inst().wrapPlayer((Player) entity), BukkitAdapter.adapt(location.getWorld())
                );
    }

    private static RegionAssociable associable(final @Nullable Entity entity) {
        if (entity == null) return Associables.constant(Association.NON_MEMBER);
        if (isPlayer(entity)) return WorldGuardPlugin.inst().wrapPlayer((Player) entity);
        return new DelayedRegionOverlapAssociation(query(), BukkitAdapter.adapt(entity.getLocation()),
                configuration(entity.getWorld()).useMaxPriorityAssociation);
    }

    private static boolean isPlayer(final Entity entity) {
        return entity.getType() == EntityType.PLAYER && !Entities.isNPC(entity);
    }

    private static boolean isEnabled(final World world) {
        return configuration(world).useRegions;
    }

    private static BukkitWorldConfiguration configuration(final World world) {
        return (BukkitWorldConfiguration) WorldGuard.getInstance().getPlatform().getGlobalStateManager()
                .get(BukkitAdapter.adapt(world));
    }

    private static RegionQuery query() {
        return WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
    }
}
