package net.thenextlvl.service.providers.husk;

import net.thenextlvl.service.protection.ProtectionController;
import net.thenextlvl.service.protection.feature.Areas;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.Lectern;
import org.bukkit.block.Sign;
import org.bukkit.block.data.type.Switch;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Explosive;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Phantom;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Slime;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.Vehicle;
import org.bukkit.entity.minecart.ExplosiveMinecart;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * HuskClaims and HuskTowns share the listeners that decide which operation an event is.
 */
@NullMarked
abstract class HuskController implements ProtectionController, Areas {
    private final Plugin plugin;

    HuskController(final Plugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Checks an operation without a message.
     *
     * @param player    the player, or {@code null} for an operation without a player
     * @param operation the name of the operation type
     * @param location  the location of the operation
     * @return whether the operation is allowed
     */
    abstract boolean isAllowed(@Nullable Player player, String operation, Location location);

    abstract boolean isFarmBlock(String block);

    abstract boolean isPressureSensitive(String block);

    @Override
    public final Plugin getPlugin() {
        return plugin;
    }

    @Override
    public final String getName() {
        return plugin.getName();
    }

    @Override
    public final boolean canPlace(final @Nullable Entity entity, final Location location) {
        return canChange(entity, location, "place");
    }

    @Override
    public final boolean canDestroy(final @Nullable Entity entity, final Location location) {
        return canChange(entity, location, "break");
    }

    private boolean canChange(final @Nullable Entity entity, final Location location, final String change) {
        final var player = player(entity);
        if (player == null && (entity instanceof TNTPrimed || entity instanceof ExplosiveMinecart))
            return isAllowed(null, "explosion_damage_terrain", location);
        if (player == null && entity != null) return isAllowed(null, "monster_damage_terrain", location);
        return isAllowed(player, (isFarmBlock(key(location.getBlock())) ? "farm_block_" : "block_") + change, location);
    }

    @Override
    public final boolean canInteract(final @Nullable Entity entity, final Location location) {
        return isAllowed(player(entity), interaction(location.getBlock()), location);
    }

    private String interaction(final Block block) {
        final var state = block.getState(false);
        if (state instanceof Lectern) return "block_interact";
        if (isFarmBlock(key(block))) return "farm_block_interact";
        if (state instanceof InventoryHolder) return "container_open";
        if (block.getBlockData() instanceof Switch) return "redstone_interact";
        return state instanceof Sign ? "block_place" : "block_interact";
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Entity interacted) {
        if (interacted instanceof Player) return true;
        final var container = interacted instanceof ArmorStand
                || interacted instanceof Vehicle && interacted instanceof InventoryHolder;
        return isAllowed(player(entity), "entity_interact", interacted.getLocation())
                && (!container || isAllowed(player(entity), "container_open", interacted.getLocation()));
    }

    @Override
    public final boolean canInteractPhysical(final @Nullable Entity entity, final Location location) {
        final var sensitive = isPressureSensitive(key(location.getBlock()));
        return isAllowed(player(entity), sensitive ? "redstone_interact" : "block_interact", location);
    }

    @Override
    public boolean canAttack(final Entity attacker, final Entity victim) {
        final var location = victim.getLocation();
        final var player = player(attacker);
        if (player != null) return isAllowed(player, operation(victim), location);
        if (attacker instanceof final Projectile projectile)
            return victim instanceof Player || isMonster(victim) || !isMonster(projectile.getShooter())
                    || isAllowed(null, "monster_damage_terrain", location);
        if (isObject(victim)) return isAllowed(null, "break_vehicle", location);
        if (!(attacker instanceof Explosive || attacker instanceof Creeper || attacker instanceof EnderCrystal))
            return true;
        return isMonster(victim) || isAllowed(null, "explosion_damage_entity", location);
    }

    private static String operation(final Entity victim) {
        if (victim instanceof Player) return "player_damage_player";
        if (isMonster(victim)) return "player_damage_monster";
        if (isObject(victim)) return victim instanceof InventoryHolder ? "block_break" : "break_vehicle";
        if (victim instanceof Hanging && !(victim instanceof final ItemFrame frame && !frame.getItem().isEmpty()))
            return "break_hanging_entity";
        // jpm-ignore lint/suspicious/Deprecation: the replacement does not exist before Paper 26.3
        final var persistent = victim instanceof final LivingEntity living && !living.getRemoveWhenFarAway();
        return persistent || victim.customName() != null ? "player_damage_persistent_entity" : "player_damage_entity";
    }

    private static boolean isObject(final Entity entity) {
        return entity instanceof Vehicle && !(entity instanceof Mob);
    }

    private static boolean isMonster(final @Nullable Object entity) {
        return entity instanceof Monster || entity instanceof Phantom || entity instanceof Slime;
    }

    private static String key(final Block block) {
        return block.getType().getKey().toString();
    }

    static @Nullable Player player(final @Nullable Entity entity) {
        if (entity instanceof final Projectile projectile)
            return projectile.getShooter() instanceof final Player player ? player : null;
        return entity instanceof final Player player ? player : null;
    }
}
