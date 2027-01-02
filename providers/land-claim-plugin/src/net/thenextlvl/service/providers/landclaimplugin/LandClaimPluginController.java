package net.thenextlvl.service.providers.landclaimplugin;

import net.thenextlvl.service.protection.Area;
import net.thenextlvl.service.protection.ProtectionController;
import net.thenextlvl.service.protection.feature.Areas;
import net.thenextlvl.service.protection.feature.Movement;
import org.ayosynk.landClaimPlugin.LandClaimPlugin;
import org.ayosynk.landClaimPlugin.managers.BlockPermissionResolver;
import org.ayosynk.landClaimPlugin.managers.WildernessProtection;
import org.ayosynk.landClaimPlugin.models.ClaimProfile;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.data.Lightable;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Allay;
import org.bukkit.entity.Animals;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Vehicle;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * Uses the same flags as the listeners of LandClaimPlugin.
 */
@NullMarked
public final class LandClaimPluginController implements ProtectionController, Areas, Movement {
    private static final UUID VISITOR = new UUID(0, 0);

    private final LandClaimPlugin plugin;

    public LandClaimPluginController(final Plugin plugin) {
        this.plugin = (LandClaimPlugin) plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "LandClaimPlugin";
    }

    @Override
    public boolean canPlace(final @Nullable Entity entity, final Location location) {
        return isAllowed(entity, location, "BLOCK_PLACE");
    }

    @Override
    public boolean canDestroy(final @Nullable Entity entity, final Location location) {
        return isAllowed(entity, location, "BLOCK_BREAK");
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Location location) {
        final var flag = flag(location.getBlock());
        return flag == null || isAllowed(entity, location, flag);
    }

    private static @Nullable String flag(final Block block) {
        final var type = block.getType();
        if (type == Material.CAKE || Tag.CANDLE_CAKES.isTagged(type)) return "BLOCK_BREAK";
        if (type == Material.SWEET_BERRY_BUSH || Tag.CAVE_VINES.isTagged(type)) return "BLOCK_BREAK";
        if (Tag.CANDLES.isTagged(type) && block.getBlockData() instanceof final Lightable light && light.isLit())
            return "BLOCK_IGNITE";
        if (Tag.ALL_SIGNS.isTagged(type)) return "MODIFY_SIGNS";
        final var permission = BlockPermissionResolver.resolve(block);
        return permission != null ? permission.getFlag() : null;
    }

    /**
     * {@inheritDoc}
     * <p>
     * LandClaimPlugin protects some entities depending on what is held. The answer is the one for an empty hand.
     */
    @Override
    public boolean canInteract(final @Nullable Entity entity, final Entity interacted) {
        final var flag = switch (interacted) {
            case final AbstractVillager ignored -> "TRADE_VILLAGERS";
            case final Hanging ignored -> "MODIFY_ITEM_FRAMES";
            case final Allay ignored -> "USE_CONTAINERS";
            case final ArmorStand ignored -> "MODIFY_ARMOR_STANDS";
            case final Animals animal when animal instanceof Vehicle && !isOwner(entity, animal) -> "MOUNT_ANIMALS";
            default -> interacted.getType().name().equals("COPPER_GOLEM") ? "USE_CONTAINERS" : null;
        };
        return (flag == null || isAllowed(entity, interacted.getLocation(), flag))
                && (!(interacted instanceof Vehicle) || isAllowed(entity, interacted.getLocation(), "RIDE_VEHICLES"));
    }

    private static boolean isOwner(final @Nullable Entity entity, final Entity animal) {
        return entity != null
                && animal instanceof final Tameable tameable
                && entity.getUniqueId().equals(tameable.getOwnerUniqueId());
    }

    @Override
    public boolean canInteractPhysical(final @Nullable Entity entity, final Location location) {
        final var block = location.getBlock();
        if (block.getType() == Material.FARMLAND) return canTrample(entity, location);
        final var permission = BlockPermissionResolver.resolve(block);
        return permission == null || isAllowed(entity, location, permission.getFlag());
    }

    @Override
    public boolean canTrample(final @Nullable Entity entity, final Location location) {
        return isAllowed(entity, location, "TRAMPLE_CROPS");
    }

    @Override
    public boolean canShear(final @Nullable Entity entity, final Entity sheared) {
        return isAllowed(entity, sheared.getLocation(), "SHEAR_ENTITIES");
    }

    /**
     * {@inheritDoc}
     * <p>
     * LandClaimPlugin protects paintings and empty item frames from everything, and other entities only from players.
     */
    @Override
    public boolean canAttack(final Entity attacker, final Entity victim) {
        final var location = victim.getLocation();
        if (!(actor(attacker) instanceof final Player player)) {
            if (!(victim instanceof Hanging) || victim instanceof final ItemFrame frame && !frame.getItem().isEmpty())
                return true;
            return plugin.getClaimAt(location) == null;
        }
        if (victim instanceof final Player target) return player.equals(target) || canAttack(player, target);
        if (victim instanceof Vehicle && !(victim instanceof LivingEntity))
            return attacker instanceof Projectile || isAllowed(player, location, "DESTROY_VEHICLES");
        final var flag = switch (victim) {
            case final ArmorStand ignored -> "MODIFY_ARMOR_STANDS";
            case final Hanging ignored -> "MODIFY_ITEM_FRAMES";
            case final Enemy enemy when !(enemy instanceof Animals) && !(enemy instanceof Tameable) ->
                    "DAMAGE_MONSTERS";
            case final LivingEntity ignored -> "DAMAGE_ANIMALS";
            default -> null;
        };
        return flag == null || isAllowed(player, location, flag);
    }

    private boolean canAttack(final Player attacker, final Player victim) {
        final var combat = plugin.getCombatManager();
        final var bypass = plugin.getConfigManager().getPluginConfig().pvp.combatTagBypass;
        final var fighting = bypass && combat.isInCombat(victim);
        return (fighting || isPvpAllowed(victim.getLocation()))
                && (fighting || bypass && combat.isInCombat(attacker) || isPvpAllowed(attacker.getLocation()));
    }

    private boolean isPvpAllowed(final Location location) {
        final var config = plugin.getConfigManager();
        if (config.getPluginConfig().pvp.forceEnabled) return true;
        final var profile = plugin.getClaimAt(location);
        if (config.isRaidForcePvp() && (profile == null || !profile.isAdminClaim())) return true;
        if (profile == null) return WildernessProtection.isAllowed(location.getWorld(), null, "PVP")
                && WildernessProtection.isAllowed(location.getWorld(), null, "DAMAGE_PLAYERS");
        return profile.isPvpEnabled()
                && (profile.getPvpTimerEnd() == 0 || System.currentTimeMillis() <= profile.getPvpTimerEnd());
    }

    @Override
    public @Unmodifiable List<Area> getAreas(final Location location) {
        final var profile = plugin.getClaimAt(location);
        return profile != null ? List.of(new LandClaimPluginArea(profile)) : List.of();
    }

    @Override
    public boolean canEnter(final @Nullable Entity entity, final Location location) {
        if (!(entity instanceof final Player player) || plugin.getConfigManager().isRaidEnabled()) return true;
        final @Nullable ClaimProfile profile = plugin.getClaimAt(location);
        return profile == null || !profile.isBanned(player.getUniqueId()) || player.hasPermission("landclaim.admin");
    }

    @Override
    public boolean canLeave(final @Nullable Entity entity, final Location location) {
        return true;
    }

    private boolean isAllowed(final @Nullable Entity entity, final Location location, final String flag) {
        final var player = actor(entity) instanceof final Player found ? found : null;
        if (player != null && player.hasPermission("landclaim.admin")) return true;
        final var profile = plugin.getClaimAt(location);
        if (profile == null) return WildernessProtection.isAllowed(location.getWorld(), player, flag);
        return plugin.hasPermission(profile, player != null ? player.getUniqueId() : VISITOR, flag);
    }

    private static @Nullable Object actor(final @Nullable Entity entity) {
        return entity instanceof final Projectile projectile ? projectile.getShooter() : entity;
    }
}
