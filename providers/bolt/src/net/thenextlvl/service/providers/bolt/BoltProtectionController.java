package net.thenextlvl.service.providers.bolt;

import net.thenextlvl.service.protection.ProtectionController;
import org.bukkit.Location;
import org.bukkit.Tag;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.popcraft.bolt.BoltPlugin;
import org.popcraft.bolt.protection.Protection;
import org.popcraft.bolt.source.Source;
import org.popcraft.bolt.source.SourceTypes;
import org.popcraft.bolt.util.Permission;

/**
 * Only knows blocks and entities that are locked. Everything else is allowed.
 */
@NullMarked
public final class BoltProtectionController implements ProtectionController {
    private final BoltPlugin plugin;

    public BoltProtectionController(final Plugin plugin) {
        this.plugin = (BoltPlugin) plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "Bolt";
    }

    @Override
    public boolean canPlace(final @Nullable Entity entity, final Location location) {
        final var block = location.getBlock();
        return block.isEmpty()
                || canAccess(entity, plugin.findProtection(block),
                        block.isReplaceable() ? Permission.DESTROY : Permission.INTERACT);
    }

    @Override
    public boolean canDestroy(final @Nullable Entity entity, final Location location) {
        return canAccess(entity, plugin.findProtection(location.getBlock()), Permission.DESTROY);
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Location location) {
        final var protection = plugin.findProtection(location.getBlock());
        return canAccess(entity, protection, Permission.INTERACT)
                && (!(location.getBlock().getState(false) instanceof InventoryHolder)
                        || canAccess(entity, protection, Permission.OPEN));
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Entity interacted) {
        return canAccess(entity, plugin.findProtection(interacted), Permission.INTERACT);
    }

    @Override
    public boolean canInteractPhysical(final @Nullable Entity entity, final Location location) {
        final var plate = Tag.PRESSURE_PLATES.isTagged(location.getBlock().getType());
        return canAccess(
                entity, plugin.findProtection(location.getBlock()), plate ? Permission.INTERACT : Permission.DESTROY
        );
    }

    @Override
    public boolean canAttack(final Entity attacker, final Entity victim) {
        final var protection = plugin.findProtection(victim);
        if (protection == null) return true;
        final var living = victim instanceof LivingEntity && !(victim instanceof ArmorStand);
        if (!(actor(attacker) instanceof final Player player)) return living
                ? plugin.getEntitiesAllowLivingEnvironmentDamage()
                : plugin.getEntitiesAllowNonlivingEnvironmentDamage();
        if (victim instanceof final ItemFrame frame && !frame.getItem().isEmpty())
            return canAccess(player, protection, Permission.WITHDRAW);
        return canAccess(player, protection, Permission.DESTROY)
                || (living
                        ? plugin.getEntitiesAllowLivingPlayerDamage()
                        : plugin.getEntitiesAllowNonlivingPlayerDamage());
    }

    private boolean canAccess(
            final @Nullable Entity entity, final @Nullable Protection protection, final String permission
    ) {
        if (protection == null) return true;
        final var actor = actor(entity);
        if (actor instanceof final Player player) return plugin.canAccess(protection, player, permission);
        return plugin.canAccess(
                protection, actor == null ? source -> false : Source.of(SourceTypes.ENTITY)::equals, permission
        );
    }

    private static @Nullable Object actor(final @Nullable Entity entity) {
        return entity instanceof final Projectile projectile ? projectile.getShooter() : entity;
    }
}
