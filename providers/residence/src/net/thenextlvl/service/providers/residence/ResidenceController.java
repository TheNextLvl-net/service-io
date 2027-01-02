package net.thenextlvl.service.providers.residence;

import com.bekvon.bukkit.residence.ConfigManager;
import com.bekvon.bukkit.residence.Residence;
import com.bekvon.bukkit.residence.containers.Flags;
import com.bekvon.bukkit.residence.containers.ResAdmin;
import com.bekvon.bukkit.residence.listeners.ResidenceBlockListener;
import com.bekvon.bukkit.residence.permissions.PermissionManager.ResPerm;
import com.bekvon.bukkit.residence.protection.ClaimedResidence;
import com.bekvon.bukkit.residence.protection.FlagPermissions;
import com.bekvon.bukkit.residence.protection.FlagPermissions.FlagCombo;
import com.bekvon.bukkit.residence.utils.Utils;
import net.thenextlvl.service.protection.Area;
import net.thenextlvl.service.protection.ProtectionController;
import net.thenextlvl.service.protection.feature.Areas;
import net.thenextlvl.service.protection.feature.Movement;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Allay;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.LeashHitch;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Vehicle;
import org.bukkit.entity.Wither;
import org.bukkit.entity.WitherSkull;
import org.bukkit.entity.minecart.CommandMinecart;
import org.bukkit.entity.minecart.ExplosiveMinecart;
import org.bukkit.entity.minecart.PoweredMinecart;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Uses the same flags as the listeners of Residence.
 */
@NullMarked
public final class ResidenceController implements ProtectionController, Areas, Movement {
    private final Residence plugin;

    public ResidenceController(final Plugin plugin) {
        this.plugin = (Residence) plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "Residence";
    }

    @Override
    public boolean canPlace(final @Nullable Entity entity, final Location location) {
        if (!Flags.place.isGlobalyEnabled()) return true;
        final var player = Utils.getPlayerSource(entity);
        return player != null ? ResidenceBlockListener.canPlaceBlock(player, location.getBlock(), false)
                : isAllowed(null, location, Flags.place, Flags.build);
    }

    @Override
    public boolean canDestroy(final @Nullable Entity entity, final Location location) {
        if (!Flags.destroy.isGlobalyEnabled()) return true;
        final var player = Utils.getPlayerSource(entity);
        return player != null ? ResidenceBlockListener.canBreakBlock(player, location.getBlock(), false)
                : isAllowed(null, location, Flags.destroy, Flags.build);
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Location location) {
        final var type = location.getBlock().getType();
        if (type == Material.REDSTONE_WIRE)
            return isAllowed(Utils.getPlayerSource(entity), location, Flags.place, Flags.build);
        final var flag = flag(type);
        if (flag == null) return true;
        final var player = Utils.getPlayerSource(entity);
        final var residence = ClaimedResidence.getByLoc(location);
        if (player != null && ConfigManager.RaidEnabled && residence != null && residence.getRaid().isUnderRaid()) {
            if (residence.getRaid().isAttacker(player)) return true;
            if (!ConfigManager.RaidDefenderContainerUsage
                    && flag == Flags.container
                    && residence.getRaid().isDefender(player))
                return ResAdmin.isResAdmin(player);
        }
        if (isAllowed(player, location, flag, flag == Flags.use ? null : Flags.use)) return true;
        return player != null && switch (flag) {
            case button -> ResPerm.bypass_button.hasPermission(player, 10000L);
            case container -> ResPerm.bypass_container.hasPermission(player, 10000L);
            case door -> ResPerm.bypass_door.hasPermission(player, 10000L);
            default -> false;
        };
    }

    private @Nullable Flags flag(final Material type) {
        final var flag = FlagPermissions.getMaterialUseFlagList().get(type);
        if (flag != null) return flag;
        final var config = plugin.getConfigManager();
        if (config.getCustomRightClick().contains(type) || config.getCustomBothClick().contains(type)) return Flags.use;
        return config.getCustomContainers().contains(type) ? Flags.container : null;
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Entity interacted) {
        final var player = Utils.getPlayerSource(entity);
        final var location = interacted.getLocation();
        return switch (interacted) {
            case final ArmorStand ignored -> isAllowed(player, location, Flags.container, Flags.use);
            case final ItemFrame ignored -> isAllowed(player, location, Flags.container, Flags.use);
            case final PoweredMinecart ignored -> isAllowed(player, location, Flags.container, Flags.use);
            case final Allay ignored -> isAllowed(player, location, Flags.container, Flags.use);
            case final CommandMinecart ignored -> isAllowed(player, location, Flags.commandblock, null);
            case final LeashHitch ignored -> isAllowed(player, location, Flags.leash, null);
            case final AbstractVillager ignored -> isAllowed(player, location, Flags.trade, null);
            case final Vehicle vehicle when vehicle instanceof InventoryHolder && !(vehicle instanceof LivingEntity) ->
                    isAllowed(player, location, Flags.container, null);
            case final Vehicle ignored -> isAllowed(player, location, Flags.riding, null);
            default -> !Utils.isCopperGolem(interacted) || !isHolding((LivingEntity) interacted)
                    || isAllowed(player, location, Flags.container, null);
        };
    }

    private static boolean isHolding(final LivingEntity entity) {
        return entity.getEquipment() != null && !entity.getEquipment().getItemInMainHand().isEmpty();
    }

    @Override
    public boolean canInteractPhysical(final @Nullable Entity entity, final Location location) {
        final var type = location.getBlock().getType();
        final var player = entity instanceof final Player found ? found : null;
        if (type == Material.FARMLAND) return canTrample(entity, location);
        if (type == Material.TURTLE_EGG) {
            if (player == null && Utils.isAnimal(entity))
                return isAllowed(null, location, Flags.animalgriefing, Flags.destroy);
            if (player == null && Utils.isMonster(entity))
                return isAllowed(null, location, Flags.mobgriefing, Flags.destroy);
            return isAllowed(player, location, Flags.destroy, null);
        }
        if (!Tag.PRESSURE_PLATES.isTagged(type)) return true;
        return entity != null && player == null && !(entity instanceof Projectile) && !(entity instanceof Item)
                || isAllowed(Utils.getPlayerSource(entity), location, Flags.pressure, Flags.use);
    }

    @Override
    public boolean canTrample(final @Nullable Entity entity, final Location location) {
        if (!(entity instanceof final Player player)) return isAllowed(null, location, Flags.trample, Flags.build);
        if (!Flags.trample.isGlobalyEnabled() || isIgnored(player, location)) return true;
        final var permissions = FlagPermissions.getPerms(location, player);
        return permissions.playerHas(player, Flags.trample, permissions.playerHas(player, Flags.build, true));
    }

    @Override
    public boolean canShear(final @Nullable Entity entity, final Entity sheared) {
        return isAllowed(Utils.getPlayerSource(entity), sheared.getLocation(), Flags.shear, null);
    }

    @Override
    public boolean canAttack(final Entity attacker, final Entity victim) {
        final var location = victim.getLocation();
        if (plugin.isDisabledWorldListener(location.getWorld())) return true;
        final var player = Utils.getPlayerSource(attacker);
        if (victim instanceof EnderCrystal || victim instanceof ItemFrame || victim instanceof ArmorStand)
            return canAttackDecoration(player, attacker, victim);
        if (victim instanceof Hanging) return isAllowed(player, location, Flags.destroy, Flags.build);
        if (!canExplode(attacker, location)) return false;
        if (victim instanceof final Player target)
            return player == null || player.equals(target) || target.hasMetadata("NPC") || canAttack(player, target);
        if (victim instanceof Vehicle && !(victim instanceof LivingEntity))
            return isAllowed(player, location, Flags.vehicledestroy, null);
        if (Utils.isAnimal(victim)) return isAllowed(player, location, Flags.animalkilling, null);
        return player == null || !Utils.isMonster(victim) || isAllowed(player, location, Flags.mobkilling, null);
    }

    /**
     * Residence uses the flags of the world for mobs that attack decorations directly.
     */
    private boolean canAttackDecoration(final @Nullable Player player, final Entity attacker, final Entity victim) {
        final var location = victim.getLocation();
        if (player == null && !(attacker instanceof Projectile)) {
            final var permissions = plugin.getWorldFlags().getPerms(victim.getWorld());
            return !Flags.destroy.isGlobalyEnabled()
                    || permissions.has(Flags.destroy, permissions.has(Flags.build, true));
        }
        if (player == null
                || !Flags.container.isGlobalyEnabled()
                || !(victim instanceof final ItemFrame frame)
                || frame.getItem().isEmpty())
            return isAllowed(player, location, Flags.destroy, Flags.build);
        return ResPerm.bypass_container.hasPermission(player, 10000L)
                || isAllowed(player, location, Flags.container, Flags.use);
    }

    private boolean canExplode(final Entity attacker, final Location location) {
        return switch (attacker) {
            case final Creeper ignored -> isAllowed(null, location, Flags.creeper, Flags.explode);
            case final EnderCrystal ignored -> isAllowed(null, location, Flags.explode, Flags.destroy);
            case final Snowball ignored -> isAllowed(null, location, Flags.snowball, null);
            case final TNTPrimed ignored -> isAllowed(null, location, Flags.tnt, Flags.explode);
            case final ExplosiveMinecart ignored -> isAllowed(null, location, Flags.tnt, Flags.explode);
            case final Wither ignored -> isAllowed(null, location, Flags.witherdamage, null);
            case final WitherSkull ignored -> isAllowed(null, location, Flags.witherdamage, null);
            default -> true;
        };
    }

    private boolean canAttack(final Player attacker, final Player victim) {
        final var from = ClaimedResidence.getByLoc(attacker.getLocation());
        final var to = ClaimedResidence.getByLoc(victim.getLocation());
        if (from == null && to == null)
            return !plugin.getWorldFlags().getPerms(attacker.getWorld()).has(Flags.pvp, FlagCombo.OnlyFalse);
        if (from != to) return isPvpAllowed(from) && isPvpAllowed(to);
        if (ConfigManager.RaidEnabled && to.getRaid().isUnderRaid()) {
            final var team = to.getRaid().onSameTeam(attacker, victim);
            if (!team || !ConfigManager.RaidFriendlyFire) return !team;
        }
        return isPvpAllowed(to)
                && !(to.getPermissions().playerHas(victim, Flags.friendlyfire, FlagCombo.OnlyFalse)
                        && to.getPermissions().playerHas(attacker, Flags.friendlyfire, FlagCombo.OnlyFalse));
    }

    private static boolean isPvpAllowed(final @Nullable ClaimedResidence residence) {
        return residence == null || !residence.getPermissions().has(Flags.pvp, FlagCombo.OnlyFalse);
    }

    @Override
    public @Unmodifiable List<Area> getAreas(final Location location) {
        final var residence = ClaimedResidence.getByLoc(location);
        return residence != null ? List.of(new ResidenceArea(residence)) : List.of();
    }

    @Override
    public boolean canEnter(final @Nullable Entity entity, final Location location) {
        final var residence = ClaimedResidence.getByLoc(location);
        if (residence == null) return true;
        if (!(entity instanceof final Player player)) return isAllowed(null, location, Flags.move, null);
        final var raid = residence.getRaid();
        return isAllowed(player, location, Flags.move, null) || residence.isOwner(player)
                || ResPerm.admin_move.hasPermission(player, 10000L)
                || raid.isUnderRaid()
                        && (raid.isAttacker(player.getUniqueId()) || raid.isDefender(player.getUniqueId()));
    }

    @Override
    public boolean canLeave(final @Nullable Entity entity, final Location location) {
        return true;
    }

    private boolean isAllowed(
            final @Nullable Player player, final Location location, final Flags flag, final @Nullable Flags fallback
    ) {
        if (!flag.isGlobalyEnabled() || isIgnored(player, location)) return true;
        if (player != null) return !FlagPermissions.shouldDenyAndNotify(player, location, flag, fallback, false);
        final var permissions = FlagPermissions.getPerms(location);
        return permissions.has(flag, fallback == null || permissions.has(fallback, true));
    }

    private boolean isIgnored(final @Nullable Player player, final Location location) {
        return plugin.isDisabledWorldListener(location.getWorld()) || player != null && player.hasMetadata("NPC");
    }
}
