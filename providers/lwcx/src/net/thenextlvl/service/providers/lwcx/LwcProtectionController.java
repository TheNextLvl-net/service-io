package net.thenextlvl.service.providers.lwcx;

import com.griefcraft.lwc.LWC;
import com.griefcraft.model.Protection;
import net.thenextlvl.service.protection.ProtectionController;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/**
 * Only knows the blocks and entities that players locked. Everything can be placed.
 */
@NullMarked
public final class LwcProtectionController implements ProtectionController {
    private static final int ENTITY_OFFSET = 50000;

    private final Plugin plugin;

    public LwcProtectionController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "LWC";
    }

    @Override
    public boolean canPlace(final @Nullable Entity entity, final Location location) {
        return true;
    }

    @Override
    public boolean canDestroy(final @Nullable Entity entity, final Location location) {
        final var lwc = LWC.getInstance();
        final var block = location.getBlock();
        if (Boolean.parseBoolean(lwc.resolveProtectionConfiguration(block, "ignoreBlockDestruction"))) return true;
        return canAdmin(entity, lwc.findProtection(block));
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Location location) {
        return canAccess(entity, LWC.getInstance().findProtection(location.getBlock()));
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Entity interacted) {
        return canAccess(entity, protection(interacted));
    }

    @Override
    public boolean canInteractPhysical(final @Nullable Entity entity, final Location location) {
        return canInteract(entity, location);
    }

    @Override
    public boolean canAttack(final Entity attacker, final Entity victim) {
        return canAdmin(attacker, protection(victim));
    }

    private static boolean canAccess(final @Nullable Entity entity, final @Nullable Protection protection) {
        if (protection == null) return true;
        if (entity instanceof final Player player) return LWC.getInstance().canAccessProtection(player, protection);
        return protection.getType() == Protection.Type.PUBLIC;
    }

    private static boolean canAdmin(final @Nullable Entity entity, final @Nullable Protection protection) {
        if (protection == null) return true;
        return entity instanceof final Player player && LWC.getInstance().canAdminProtection(player, protection);
    }

    /**
     * LWC stores the protection of an entity at coordinates that it calculates from the ID of the entity.
     */
    private static @Nullable Protection protection(final Entity entity) {
        final var lwc = LWC.getInstance();
        if (!lwc.isProtectable(entity.getType())) return null;
        final var position = ENTITY_OFFSET + entity.getUniqueId().hashCode();
        // jpm-ignore lint/suspicious/ObsoleteApiUsage: see docs/adr/0001-legacy-world-identification.md
        return lwc.getPhysicalDatabase().loadProtection(entity.getWorld().getName(), position, position, position);
    }
}
