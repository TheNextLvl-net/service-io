package net.thenextlvl.service.providers.plotsquared;

import com.plotsquared.bukkit.util.BukkitEntityUtil;
import com.plotsquared.bukkit.util.BukkitUtil;
import com.plotsquared.core.configuration.Settings;
import com.plotsquared.core.database.DBFunc;
import com.plotsquared.core.permissions.Permission;
import com.plotsquared.core.plot.Plot;
import com.plotsquared.core.plot.PlotArea;
import com.plotsquared.core.plot.flag.implementations.AnimalAttackFlag;
import com.plotsquared.core.plot.flag.implementations.AnimalInteractFlag;
import com.plotsquared.core.plot.flag.implementations.BreakFlag;
import com.plotsquared.core.plot.flag.implementations.DenyExitFlag;
import com.plotsquared.core.plot.flag.implementations.DeviceInteractFlag;
import com.plotsquared.core.plot.flag.implementations.DoneFlag;
import com.plotsquared.core.plot.flag.implementations.EditSignFlag;
import com.plotsquared.core.plot.flag.implementations.EntityChangeBlockFlag;
import com.plotsquared.core.plot.flag.implementations.HangingBreakFlag;
import com.plotsquared.core.plot.flag.implementations.HostileAttackFlag;
import com.plotsquared.core.plot.flag.implementations.HostileInteractFlag;
import com.plotsquared.core.plot.flag.implementations.InteractionInteractFlag;
import com.plotsquared.core.plot.flag.implementations.MiscBreakFlag;
import com.plotsquared.core.plot.flag.implementations.MiscInteractFlag;
import com.plotsquared.core.plot.flag.implementations.PlaceFlag;
import com.plotsquared.core.plot.flag.implementations.PlayerInteractFlag;
import com.plotsquared.core.plot.flag.implementations.PveFlag;
import com.plotsquared.core.plot.flag.implementations.PvpFlag;
import com.plotsquared.core.plot.flag.implementations.TamedAttackFlag;
import com.plotsquared.core.plot.flag.implementations.TamedInteractFlag;
import com.plotsquared.core.plot.flag.implementations.UseFlag;
import com.plotsquared.core.plot.flag.implementations.VehicleBreakFlag;
import com.plotsquared.core.plot.flag.implementations.VehicleUseFlag;
import com.plotsquared.core.plot.flag.implementations.VillagerInteractFlag;
import com.plotsquared.core.plot.flag.types.BlockTypeWrapper;
import com.plotsquared.core.plot.flag.types.BooleanFlag;
import com.plotsquared.core.util.PlotFlagUtil;
import com.plotsquared.core.util.entity.EntityCategories;
import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.world.block.BlockCategories;
import com.sk89q.worldedit.world.block.BlockType;
import com.sk89q.worldedit.world.block.BlockTypes;
import net.thenextlvl.service.protection.Area;
import net.thenextlvl.service.protection.ProtectionController;
import net.thenextlvl.service.protection.feature.Areas;
import net.thenextlvl.service.protection.feature.Movement;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Tameable;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * Uses the same flags and permissions as the listeners of PlotSquared, without telling the player.
 */
@NullMarked
public final class PlotSquaredController implements ProtectionController, Areas, Movement {
    private final Plugin plugin;

    public PlotSquaredController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "PlotSquared";
    }

    @Override
    public boolean canPlace(final @Nullable Entity entity, final Location location) {
        final var area = plotArea(location);
        if (area == null) return true;
        if (isOutsideBuildHeight(entity, area, location)) return false;
        final var plot = plot(area, location);
        if (plot == null) return has(entity, Permission.PERMISSION_ADMIN_BUILD_ROAD);
        if (!plot.hasOwner()) return has(entity, Permission.PERMISSION_ADMIN_BUILD_UNOWNED);
        if (isAdded(entity, plot)) return canChangeDone(entity, plot);
        final var type = blockType(location);
        return type != null && plot.getFlag(PlaceFlag.class).contains(BlockTypeWrapper.get(type))
                || has(entity, Permission.PERMISSION_ADMIN_BUILD_OTHER);
    }

    @Override
    public boolean canDestroy(final @Nullable Entity entity, final Location location) {
        final var area = plotArea(location);
        if (area == null) return true;
        final var plot = plot(area, location);
        if (plot == null) return has(entity, Permission.PERMISSION_ADMIN_DESTROY_ROAD);
        if (location.getBlockY() == area.getMinGenHeight()) {
            if (!has(entity, Permission.PERMISSION_ADMIN_DESTROY_GROUNDLEVEL)) return false;
        } else if (isOutsideBuildHeight(entity, area, location)) return false;
        if (!plot.hasOwner()) return has(entity, Permission.PERMISSION_ADMIN_DESTROY_UNOWNED);
        if (isAdded(entity, plot)) return canChangeDone(entity, plot);
        final var type = blockType(location);
        return plot.getFlag(BreakFlag.class).stream().anyMatch(wrapper -> type != null && wrapper.accepts(type))
                || has(entity, Permission.PERMISSION_ADMIN_DESTROY_OTHER);
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Location location) {
        return canUse(entity, location, false);
    }

    /**
     * {@inheritDoc}
     * <p>
     * Farmland is the same as {@link #canTrample(Entity, Location)}.
     */
    @Override
    public boolean canInteractPhysical(final @Nullable Entity entity, final Location location) {
        return location.getBlock().getType() == Material.FARMLAND
                ? canTrample(entity, location)
                : canUse(entity, location, true);
    }

    /**
     * {@inheritDoc}
     * <p>
     * Entities that are not players only need the flag for entities that change blocks.
     */
    @Override
    public boolean canTrample(final @Nullable Entity entity, final Location location) {
        if (entity == null || entity instanceof Player) return canUse(entity, location, true);
        final var area = plotArea(location);
        if (area == null) return true;
        final var plot = plot(area, location);
        return plot != null && plot.hasOwner() ? plot.getFlag(EntityChangeBlockFlag.class)
                : !PlotFlagUtil.isAreaRoadFlagsAndFlagEquals(area, EntityChangeBlockFlag.class, false);
    }

    private static boolean canUse(final @Nullable Entity entity, final Location location, final boolean physical) {
        final var area = plotArea(location);
        if (area == null) return true;
        if (isOutsideBuildHeight(entity, area, location)) return false;
        final var plot = plot(area, location);
        final var type = blockType(location);
        if (plot == null) return accepts(area.getRoadFlag(UseFlag.class), type)
                || has(entity, Permission.PERMISSION_ADMIN_INTERACT_ROAD);
        if (!plot.hasOwner()) return has(entity, Permission.PERMISSION_ADMIN_INTERACT_UNOWNED);
        return isAdded(entity, plot)
                || accepts(plot.getFlag(UseFlag.class), type)
                || (physical ? plot.getFlag(DeviceInteractFlag.class) : isEditableSign(plot, type))
                || has(entity, Permission.PERMISSION_ADMIN_INTERACT_OTHER);
    }

    private static boolean isEditableSign(final Plot plot, final @Nullable BlockType type) {
        return type != null
                && BlockCategories.ALL_SIGNS != null
                && BlockCategories.ALL_SIGNS.contains(type)
                && plot.getFlag(EditSignFlag.class);
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Entity interacted) {
        if (interacted.getType() == EntityType.UNKNOWN) return true;
        final var area = plotArea(interacted.getLocation());
        if (area == null) return true;
        final var plot = plot(area, interacted.getLocation());
        if (plot == null) return area.isRoadFlags() && isUsable(interacted, null, area)
                || has(entity, Permission.PERMISSION_ADMIN_INTERACT_ROAD);
        if ((interacted instanceof ArmorStand || interacted instanceof ItemFrame) && !canChangeDone(entity, plot))
            return false;
        if (!plot.hasOwner()) return has(entity, Permission.PERMISSION_ADMIN_INTERACT_UNOWNED);
        return isAdded(entity, plot) || isUsable(interacted, plot, area)
                || has(entity, Permission.PERMISSION_ADMIN_INTERACT_OTHER);
    }

    private static boolean isUsable(final Entity entity, final @Nullable Plot plot, final PlotArea area) {
        final var type = BukkitAdapter.adapt(entity.getType());
        return EntityCategories.HOSTILE.contains(type) && isSet(HostileInteractFlag.class, plot, area)
                || EntityCategories.ANIMAL.contains(type) && isSet(AnimalInteractFlag.class, plot, area)
                || entity instanceof final Tameable tameable
                        && tameable.isTamed()
                        && isSet(TamedInteractFlag.class, plot, area)
                || EntityCategories.VEHICLE.contains(type) && isSet(VehicleUseFlag.class, plot, area)
                || EntityCategories.PLAYER.contains(type) && isSet(PlayerInteractFlag.class, plot, area)
                || EntityCategories.INTERACTION.contains(type) && isSet(InteractionInteractFlag.class, plot, area)
                || EntityCategories.VILLAGER.contains(type) && isSet(VillagerInteractFlag.class, plot, area)
                || (EntityCategories.HANGING.contains(type) || EntityCategories.OTHER.contains(type))
                        && isSet(MiscInteractFlag.class, plot, area);
    }

    /**
     * {@inheritDoc}
     * <p>
     * Players who fight across the border of a plot follow the rules of the one who has been there for less time.
     */
    @Override
    public boolean canAttack(final Entity attacker, final Entity victim) {
        final var source = attacker instanceof final Projectile projectile
                && projectile.getShooter() instanceof final Player shooter
                ? shooter
                : attacker;
        if (!(source instanceof final Player player)) return BukkitEntityUtil.entityDamage(source, victim);
        final var type = victim.getType() == EntityType.UNKNOWN
                ? BukkitEntityUtil.FAKE_ENTITY_TYPE
                : BukkitAdapter.adapt(victim.getType());
        if (isVehicle(type)) return canDestroyVehicle(player, victim.getLocation());

        final var sourceArea = plotArea(player.getLocation());
        final var victimArea = plotArea(victim.getLocation());
        final var sourcePlot = sourceArea != null ? plot(sourceArea, player.getLocation()) : null;
        final var victimPlot = victimArea != null ? plot(victimArea, victim.getLocation()) : null;
        if (sourceArea == null && victimPlot == null) return true;
        final var area = victimArea != null ? victimArea : sourceArea;
        final var preferSource = victimPlot == null
                || sourcePlot != null && victim instanceof Player
                        && victim.getTicksLived() > attacker.getTicksLived();
        final var plot = preferSource ? sourcePlot : victimPlot;
        final var place = plot == null ? "road" : plot.hasOwner() ? "other" : "unowned";

        if (EntityCategories.HANGING.contains(type)) {
            if (plot != null && (plot.getFlag(HangingBreakFlag.class) || isAdded(player, plot)))
                return canChangeDone(player, plot);
            return has(player, Permission.PERMISSION_ADMIN_DESTROY + "." + place);
        }
        if (victim.getType() == EntityType.ARMOR_STAND)
            return plot != null && (plot.getFlag(MiscBreakFlag.class) || isAdded(player, plot))
                    || has(player, Permission.PERMISSION_ADMIN_DESTROY + "." + place);
        if (EntityCategories.PLAYER.contains(type))
            return isSet(PvpFlag.class, plot, area) || has(player, Permission.PERMISSION_ADMIN_PVP + "." + place);
        return plot != null && isAdded(player, plot) || isAttackable(type, plot, area)
                || has(player, Permission.PERMISSION_ADMIN_PVE + "." + place);
    }

    private static boolean isVehicle(final com.sk89q.worldedit.world.entity.EntityType type) {
        return EntityCategories.VEHICLE.contains(type) && !EntityCategories.HOSTILE.contains(type)
                && !EntityCategories.TAMEABLE.contains(type) && !EntityCategories.ANIMAL.contains(type);
    }

    /**
     * On roads, PlotSquared reads the {@code pve} flag for mobs from the plots of the area instead of the road.
     */
    private static boolean isAttackable(
            final com.sk89q.worldedit.world.entity.EntityType type, final @Nullable Plot plot, final PlotArea area
    ) {
        final Class<? extends BooleanFlag<?>> flag;
        if (EntityCategories.HOSTILE.contains(type)) flag = HostileAttackFlag.class;
        else if (EntityCategories.TAMEABLE.contains(type)) flag = TamedAttackFlag.class;
        else if (EntityCategories.ANIMAL.contains(type)) flag = AnimalAttackFlag.class;
        else return isSet(PveFlag.class, plot, area);
        if (isSet(flag, plot, area)) return true;
        return plot != null ? plot.getFlag(PveFlag.class) : area.isRoadFlags() && area.getFlag(PveFlag.class);
    }

    private static boolean canDestroyVehicle(final Player player, final Location location) {
        final var area = plotArea(location);
        if (area == null) return true;
        final var plot = plot(area, location);
        if (plot == null) return isSet(VehicleBreakFlag.class, null, area)
                || has(player, Permission.PERMISSION_ADMIN_DESTROY_VEHICLE_ROAD);
        if (!plot.hasOwner()) return has(player, Permission.PERMISSION_ADMIN_DESTROY_VEHICLE_UNOWNED);
        return isAdded(player, plot) || plot.getFlag(VehicleBreakFlag.class)
                || has(player, Permission.PERMISSION_ADMIN_DESTROY_VEHICLE_OTHER);
    }

    /**
     * {@inheritDoc}
     * <p>
     * PlotSquared only stops players.
     */
    @Override
    public boolean canEnter(final @Nullable Entity entity, final Location location) {
        final var plot = movementPlot(entity, location);
        return plot == null || !plot.isDenied(uuid(entity)) || has(entity, Permission.PERMISSION_ADMIN_ENTRY_DENIED);
    }

    /**
     * {@inheritDoc}
     * <p>
     * PlotSquared only stops players.
     */
    @Override
    public boolean canLeave(final @Nullable Entity entity, final Location location) {
        final var plot = movementPlot(entity, location);
        return plot == null
                || !plot.getFlag(DenyExitFlag.class)
                || has(entity, Permission.PERMISSION_ADMIN_EXIT_DENIED);
    }

    private static @Nullable Plot movementPlot(final @Nullable Entity entity, final Location location) {
        if (entity != null && !(entity instanceof Player)) return null;
        final var area = plotArea(location);
        return area != null ? plot(area, location) : null;
    }

    @Override
    public @Unmodifiable List<Area> getAreas(final Location location) {
        final var area = plotArea(location);
        final var plot = area != null ? plot(area, location) : null;
        return plot != null && plot.hasOwner() ? List.of(new PlotSquaredArea(plot.getBasePlot(false))) : List.of();
    }

    private static @Nullable PlotArea plotArea(final Location location) {
        return BukkitUtil.adapt(location).getPlotArea();
    }

    private static @Nullable Plot plot(final PlotArea area, final Location location) {
        return area.getPlot(BukkitUtil.adapt(location));
    }

    /**
     * Returns the type of block, or {@code null} if WorldEdit does not know it, such as a block of a newer Minecraft.
     */
    private static @Nullable BlockType blockType(final Location location) {
        return BukkitAdapter.asBlockType(location.getBlock().getType());
    }

    private static boolean accepts(final List<BlockTypeWrapper> types, final @Nullable BlockType type) {
        return types.stream().anyMatch(wrapper -> wrapper.accepts(BlockTypes.AIR)
                || type != null && wrapper.accepts(type));
    }

    private static boolean isSet(
            final Class<? extends BooleanFlag<?>> flag, final @Nullable Plot plot, final PlotArea area
    ) {
        return plot != null ? plot.getFlag(flag) : area.isRoadFlags() && area.getRoadFlag(flag);
    }

    private static boolean isOutsideBuildHeight(
            final @Nullable Entity entity, final PlotArea area, final Location location
    ) {
        return !area.buildRangeContainsY(location.getBlockY())
                && !has(entity, Permission.PERMISSION_ADMIN_BUILD_HEIGHT_LIMIT);
    }

    private static boolean canChangeDone(final @Nullable Entity entity, final Plot plot) {
        return !Settings.Done.RESTRICT_BUILDING
                || !DoneFlag.isDone(plot)
                || has(entity, Permission.PERMISSION_ADMIN_BUILD_OTHER);
    }

    private static boolean isAdded(final @Nullable Entity entity, final Plot plot) {
        return plot.isAdded(uuid(entity));
    }

    /**
     * Everything that is not a player can only do what the plot allows everyone.
     */
    private static UUID uuid(final @Nullable Entity entity) {
        return entity instanceof Player ? entity.getUniqueId() : DBFunc.EVERYONE;
    }

    private static boolean has(final @Nullable Entity entity, final Permission permission) {
        return has(entity, permission.toString());
    }

    private static boolean has(final @Nullable Entity entity, final String permission) {
        return entity instanceof final Player player && BukkitUtil.adapt(player).hasPermission(permission, false);
    }
}
