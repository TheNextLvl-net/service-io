package net.thenextlvl.service.providers.griefprevention;

import me.ryanhamshire.GriefPrevention.Claim;
import me.ryanhamshire.GriefPrevention.ClaimPermission;
import me.ryanhamshire.GriefPrevention.ClaimsMode;
import me.ryanhamshire.GriefPrevention.GriefPrevention;
import net.thenextlvl.service.protection.Area;
import net.thenextlvl.service.protection.ProtectionController;
import net.thenextlvl.service.protection.feature.Areas;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.entity.AbstractHorse;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Creature;
import org.bukkit.entity.Donkey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Fish;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Llama;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Mule;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Vehicle;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Requires the same trust as the listeners of GriefPrevention.
 */
@NullMarked
public final class GriefPreventionController implements ProtectionController, Areas {
    private static final UUID NOBODY = new UUID(0, 0);

    private final Plugin plugin;

    public GriefPreventionController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "GriefPrevention";
    }

    @Override
    public boolean canPlace(final @Nullable Entity entity, final Location location) {
        return isTrusted(entity, location, ClaimPermission.Build);
    }

    @Override
    public boolean canDestroy(final @Nullable Entity entity, final Location location) {
        return isTrusted(entity, location, ClaimPermission.Build);
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Location location) {
        final var required = requiredTrust(location.getBlock());
        return required == null || isTrustedInClaim(entity, location, required);
    }

    private static @Nullable ClaimPermission requiredTrust(final Block block) {
        final var config = GriefPrevention.instance;
        final var type = block.getType();
        if (type == Material.LECTERN)
            return config.config_claims_lecternReadingRequiresAccessTrust ? ClaimPermission.Access : null;
        if (isContainer(block)) return config.config_claims_preventTheft ? ClaimPermission.Container : null;
        if (Tag.CANDLE_CAKES.isTagged(type)) return config.config_claims_preventTheft ? ClaimPermission.Access : null;
        if (Tag.DOORS.isTagged(type)) return config.config_claims_lockWoodenDoors ? ClaimPermission.Access : null;
        if (Tag.TRAPDOORS.isTagged(type)) return config.config_claims_lockTrapDoors ? ClaimPermission.Access : null;
        if (Tag.FENCE_GATES.isTagged(type)) return config.config_claims_lockFenceGates ? ClaimPermission.Access : null;
        if (Tag.BEDS.isTagged(type) || Tag.BUTTONS.isTagged(type) || type == Material.LEVER)
            return config.config_claims_preventButtonsSwitches ? ClaimPermission.Access : null;
        return isDecoration(type) ? ClaimPermission.Build : null;
    }

    private static boolean isContainer(final Block block) {
        return switch (block.getType()) {
            case ANVIL, CHIPPED_ANVIL, DAMAGED_ANVIL, BEACON, BEE_NEST, BEEHIVE, BELL, CAKE, CARTOGRAPHY_TABLE,
                    CAULDRON, WATER_CAULDRON, LAVA_CAULDRON, CAVE_VINES, CAVE_VINES_PLANT, GRINDSTONE, JUKEBOX, LOOM,
                    PUMPKIN, RESPAWN_ANCHOR, STONECUTTER, SWEET_BERRY_BUSH, DECORATED_POT -> true;
            default -> block.getState(false) instanceof InventoryHolder;
        };
    }

    private static boolean isDecoration(final Material type) {
        return switch (type) {
            case NOTE_BLOCK, REPEATER, DRAGON_EGG, DAYLIGHT_DETECTOR, COMPARATOR, REDSTONE_WIRE -> true;
            default -> Tag.FLOWER_POTS.isTagged(type) || Tag.CANDLES.isTagged(type);
        };
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Entity interacted) {
        final var config = GriefPrevention.instance;
        final var location = interacted.getLocation();
        if (isUnprotectedMount(interacted)) return true;
        if (interacted instanceof final Tameable tameable && isPetOfAnother(entity, tameable)
                && (!config.pvpRulesApply(interacted.getWorld()) || config.config_pvp_protectPets))
            return false;
        if (interacted.getType() == EntityType.ARMOR_STAND || interacted instanceof Hanging)
            return isTrusted(entity, location, ClaimPermission.Build);
        final var container = interacted instanceof Vehicle && interacted instanceof InventoryHolder;
        if (config.config_claims_preventTheft
                && (container || interacted instanceof Animals || interacted instanceof Fish)
                || config.config_claims_villagerTradingRequiresTrust && interacted.getType() == EntityType.VILLAGER)
            return isTrustedInClaim(entity, location, ClaimPermission.Container);
        return true;
    }

    private static boolean isUnprotectedMount(final Entity entity) {
        final var config = GriefPrevention.instance;
        return !config.config_claims_protectHorses && entity instanceof AbstractHorse
                || !config.config_claims_protectDonkeys && (entity instanceof Donkey || entity instanceof Mule)
                || !config.config_claims_protectLlamas && entity instanceof Llama;
    }

    private static boolean isPetOfAnother(final @Nullable Entity entity, final Tameable tameable) {
        final var owner = tameable.isTamed() ? tameable.getOwnerUniqueId() : null;
        if (owner == null || entity != null && owner.equals(entity.getUniqueId())) return false;
        return !(entity instanceof final Player player) || !ignoresClaims(player);
    }

    @Override
    public boolean canInteractPhysical(final @Nullable Entity entity, final Location location) {
        return switch (location.getBlock().getType()) {
            case FARMLAND -> canTrample(entity, location);
            case TURTLE_EGG -> isTrustedInClaim(entity, location, ClaimPermission.Build);
            default -> true;
        };
    }

    /**
     * Only players can trample something, GriefPrevention never lets other entities do it.
     */
    @Override
    public boolean canTrample(final @Nullable Entity entity, final Location location) {
        return (entity == null || entity instanceof Player) && isTrusted(entity, location, ClaimPermission.Build);
    }

    @Override
    public boolean canAttack(final Entity attacker, final Entity victim) {
        if (attacker instanceof final Player player && victim instanceof final Player other)
            return canAttackPlayer(player, other);
        final var location = victim.getLocation();
        final var config = GriefPrevention.instance;
        switch (victim.getType()) {
            case ITEM_FRAME, GLOW_ITEM_FRAME, ARMOR_STAND, END_CRYSTAL, PAINTING -> {
                return isTrustedInClaim(attacker, location, ClaimPermission.Build);
            }
            case VILLAGER -> {
                return !config.config_claims_protectCreatures || !(attacker instanceof Player)
                        || isTrustedInClaim(attacker, location, ClaimPermission.Build);
            }
            default -> {
                if (!(victim instanceof Creature) || victim instanceof Monster) return true;
                if (!config.config_claims_protectCreatures) return true;
                if (victim instanceof final Tameable pet
                        && attacker instanceof Player
                        && pet.getOwnerUniqueId() != null)
                    return !isPetOfAnother(attacker, pet) || attacker.equals(pet.getTarget());
                if (victim.getType() == EntityType.WOLF) return true;
                if (!(attacker instanceof Player || attacker instanceof Projectile)) return true;
                return isTrustedInClaim(attacker, location, ClaimPermission.Container);
            }
        }
    }

    private static boolean canAttackPlayer(final Player attacker, final Player victim) {
        if (attacker.equals(victim)) return true;
        final var config = GriefPrevention.instance;
        if (!config.pvpRulesApply(victim.getWorld())) return true;
        if (config.config_pvp_protectFreshSpawns
                && (config.dataStore.getPlayerData(attacker.getUniqueId()).pvpImmune
                        || config.dataStore.getPlayerData(victim.getUniqueId()).pvpImmune))
            return false;
        return ignoresClaims(attacker) || !isSafeZone(attacker.getLocation()) && !isSafeZone(victim.getLocation());
    }

    private static boolean isSafeZone(final Location location) {
        final var claim = claim(location);
        return claim != null && GriefPrevention.instance.claimIsPvPSafeZone(claim);
    }

    @Override
    public @Unmodifiable List<Area> getAreas(final Location location) {
        final var areas = new ArrayList<Area>();
        for (var claim = claim(location); claim != null; claim = claim.parent) areas.add(new ClaimArea(claim));
        return List.copyOf(areas);
    }

    private static boolean isTrusted(
            final @Nullable Entity entity, final Location location, final ClaimPermission trust
    ) {
        final var config = GriefPrevention.instance;
        if (!config.claimsEnabledForWorld(location.getWorld())) return true;
        if (entity instanceof final Player player && ignoresClaims(player)) return true;
        final var claim = claim(location);
        if (claim != null) return (entity instanceof final Player player
                ? claim.checkPermission(player, trust, null)
                : claim.checkPermission(NOBODY, trust, null)) == null;
        final var mode = config.config_claims_worldModes.get(location.getWorld());
        return mode != ClaimsMode.Creative && mode != ClaimsMode.SurvivalRequiringClaims;
    }

    private static boolean isTrustedInClaim(
            final @Nullable Entity entity, final Location location, final ClaimPermission trust
    ) {
        return claim(location) == null || isTrusted(entity, location, trust);
    }

    private static boolean ignoresClaims(final Player player) {
        return GriefPrevention.instance.dataStore.getPlayerData(player.getUniqueId()).ignoreClaims;
    }

    private static @Nullable Claim claim(final Location location) {
        return GriefPrevention.instance.dataStore.getClaimAt(location, false, null);
    }
}
