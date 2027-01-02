package net.thenextlvl.service.providers.towny;

import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.TownySettings;
import com.palmergames.bukkit.towny.event.executors.TownyActionEventExecutor;
import com.palmergames.bukkit.towny.object.TownyPermission.ActionType;
import com.palmergames.bukkit.towny.utils.CombatUtil;
import com.palmergames.bukkit.towny.utils.EntityTypeUtil;
import com.palmergames.bukkit.util.EntityLists;
import com.palmergames.bukkit.util.ItemLists;
import net.thenextlvl.service.protection.Area;
import net.thenextlvl.service.protection.ProtectionController;
import net.thenextlvl.service.protection.feature.Areas;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Asks Towny in the same way as its listeners do, without telling the player.
 */
@NullMarked
public final class TownyProtectionController implements ProtectionController, Areas {
    private final Plugin plugin;

    public TownyProtectionController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "Towny";
    }

    @Override
    public boolean canPlace(final @Nullable Entity entity, final Location location) {
        return isAllowed(entity, location, location.getBlock().getType(), ActionType.BUILD);
    }

    @Override
    public boolean canDestroy(final @Nullable Entity entity, final Location location) {
        return isAllowed(entity, location, location.getBlock().getType(), ActionType.DESTROY);
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Location location) {
        final var type = location.getBlock().getType();
        if (TownySettings.isSwitchMaterial(type, location)) return isAllowed(entity, location, type, ActionType.SWITCH);
        return !changesWhenUsed(type) || isAllowed(entity, location, type, ActionType.DESTROY);
    }

    private static boolean changesWhenUsed(final Material type) {
        return ItemLists.POTTED_PLANTS.contains(type) || ItemLists.HARVESTABLE_BERRIES.contains(type)
                || ItemLists.REDSTONE_INTERACTABLES.contains(type) || ItemLists.CANDLES.contains(type)
                || switch (type) {
                    case TURTLE_EGG, CHISELED_BOOKSHELF, BEACON, DRAGON_EGG, COMMAND_BLOCK -> true;
                    default -> false;
                };
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Entity interacted) {
        final var location = interacted.getLocation();
        final var type = interacted.getType();
        if (type == EntityType.ARMOR_STAND)
            return isAllowed(entity, location, Material.ARMOR_STAND, ActionType.DESTROY);
        final var material = EntityTypeUtil.parseEntityToMaterial(type);
        if (material == null) return true;
        if (EntityLists.SWITCH_PROTECTED.contains(type))
            return !TownySettings.isSwitchMaterial(material, location)
                    || isAllowed(entity, location, material, ActionType.SWITCH);
        return !EntityLists.RIGHT_CLICK_PROTECTED.contains(type)
                || isAllowed(entity, location, material, ActionType.DESTROY);
    }

    @Override
    public boolean canInteractPhysical(final @Nullable Entity entity, final Location location) {
        return location.getBlock().getType() == Material.FARMLAND
                ? canTrample(entity, location)
                : canInteract(entity, location);
    }

    @Override
    public boolean canTrample(final @Nullable Entity entity, final Location location) {
        final var world = TownyAPI.getInstance().getTownyWorld(location.getWorld());
        if (world == null || !world.isUsingTowny()) return true;
        if (entity != null && !(entity instanceof Player)) return !world.isDisableCreatureTrample();
        return !TownySettings.isPlayerCropTramplePrevented() && canDestroy(entity, location);
    }

    @Override
    public boolean canShear(final @Nullable Entity entity, final Entity sheared) {
        return TownyAPI.getInstance().isWilderness(sheared.getLocation())
                || isAllowed(entity, sheared.getLocation(), Material.SHEARS, ActionType.DESTROY);
    }

    @Override
    public boolean canAttack(final Entity attacker, final Entity victim) {
        return !CombatUtil.preventDamageCall(attacker, victim, DamageCause.ENTITY_ATTACK);
    }

    @Override
    public @Unmodifiable List<Area> getAreas(final Location location) {
        final var town = TownyAPI.getInstance().getTown(location);
        return town != null ? List.of(new TownArea(town)) : List.of();
    }

    private static boolean isAllowed(
            final @Nullable Entity entity, final Location location, final Material type, final ActionType action
    ) {
        final var towny = TownyAPI.getInstance();
        if (!towny.isTownyWorld(location.getWorld())) return true;
        if (entity instanceof final Player player) return switch (action) {
            case BUILD -> TownyActionEventExecutor.canBuild(player, location, type, true);
            case DESTROY -> TownyActionEventExecutor.canDestroy(player, location, type, true);
            case SWITCH -> TownyActionEventExecutor.canSwitch(player, location, type, true);
            case ITEM_USE -> TownyActionEventExecutor.canItemuse(player, location, type, true);
        };
        final var block = towny.getTownBlock(location);
        if (block != null) return block.getPermissions().getOutsiderPerm(action);
        final var world = towny.getTownyWorld(location.getWorld());
        return world == null || world.getUnclaimedZonePerm(action) || world.isUnclaimedZoneIgnoreMaterial(type);
    }
}
