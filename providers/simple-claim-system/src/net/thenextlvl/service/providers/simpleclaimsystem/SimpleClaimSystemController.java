package net.thenextlvl.service.providers.simpleclaimsystem;

import fr.xyness.SCS.SimpleClaimSystem;
import fr.xyness.SCS.Types.Claim;
import fr.xyness.SCS.Types.WorldMode;
import net.thenextlvl.service.protection.Area;
import net.thenextlvl.service.protection.ProtectionController;
import net.thenextlvl.service.protection.feature.Areas;
import net.thenextlvl.service.protection.feature.Movement;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Vehicle;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Uses the same permissions as the listeners of SimpleClaimSystem.
 */
@NullMarked
public final class SimpleClaimSystemController implements ProtectionController, Areas, Movement {
    private final SimpleClaimSystem plugin;

    public SimpleClaimSystemController(final Plugin plugin) {
        this.plugin = (SimpleClaimSystem) plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "SimpleClaimSystem";
    }

    @Override
    public boolean canPlace(final @Nullable Entity entity, final Location location) {
        return claim(location) != null && plugin.getSettings().isPlaceBlockIgnore(location.getBlock().getType())
                || isAllowed(entity, location, "Build");
    }

    @Override
    public boolean canDestroy(final @Nullable Entity entity, final Location location) {
        final var type = location.getBlock().getType();
        final var ignored = claim(location) != null && plugin.getSettings().isBreakBlockIgnore(type);
        return (ignored || isAllowed(entity, location, "Destroy"))
                && (!plugin.getSettings().isSpecialBlock(type) || isAllowed(entity, location, "SpecialBlocks"));
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Location location) {
        final var block = location.getBlock();
        final var permission = permission(block.getType());
        return (permission == null || isAllowed(entity, location, permission))
                && (!"Trapdoors".equals(permission) || isAllowed(entity, location, "Doors"))
                && (!plugin.getSettings().isRestrictedContainer(block)
                        || isAllowed(entity, location, "InteractBlocks"));
    }

    private static @Nullable String permission(final Material type) {
        final var name = type.name();
        if (name.contains("BUTTON")) return "Buttons";
        if (name.contains("TRAPDOOR")) return "Trapdoors";
        if (name.contains("DOOR")) return "Doors";
        if (name.contains("FENCE_GATE")) return "Fencegates";
        return switch (type) {
            case LEVER -> "Levers";
            case REPEATER, COMPARATOR -> "RepeatersComparators";
            case BELL -> "Bells";
            default -> null;
        };
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Entity interacted) {
        return !plugin.getSettings().isRestrictedEntity(interacted)
                || isAllowed(entity, interacted.getLocation(), "Entities");
    }

    @Override
    public boolean canInteractPhysical(final @Nullable Entity entity, final Location location) {
        final var type = location.getBlock().getType();
        if (type.name().contains("PRESSURE_PLATE")) return isAllowed(entity, location, "Plates");
        if (type == Material.TRIPWIRE) return isAllowed(entity, location, "Tripwires");
        return type != Material.TURTLE_EGG || isAllowed(entity, location, "Destroy");
    }

    /**
     * {@inheritDoc}
     * <p>
     * SimpleClaimSystem protects decorations and vehicles from everything, and other entities only from players.
     */
    @Override
    public boolean canAttack(final Entity attacker, final Entity victim) {
        final var location = victim.getLocation();
        if (victim instanceof ArmorStand
                || victim instanceof Hanging
                || victim instanceof Vehicle && !(victim instanceof LivingEntity))
            return isAllowed(attacker instanceof Player ? attacker : null, location, "Destroy");
        if (!(actor(attacker) instanceof final Player player)) return true;
        if (!(victim instanceof Player)) return victim instanceof Monster || isAllowed(player, location, "Damages");
        if (player.equals(victim)) return true;
        final var claim = claim(location);
        if (claim == null) return isAllowedOutside(location, "Pvp");
        return player.hasPermission("scs.bypass") || claim.getPermission("Pvp", "Natural");
    }

    @Override
    public @Unmodifiable List<Area> getAreas(final Location location) {
        final var claim = claim(location);
        return claim != null ? List.of(new SimpleClaimSystemArea(claim)) : List.of();
    }

    @Override
    public boolean canEnter(final @Nullable Entity entity, final Location location) {
        final var claim = claim(location);
        if (claim == null) return true;
        if (!(entity instanceof final Player player)) return claim.getPermission("Enter", "Visitors");
        return (!plugin.getMain().checkBan(claim, player) || hasPermission(player, "scs.bypass.ban"))
                && (claim.getPermissionForPlayer("Enter", player) || hasPermission(player, "scs.bypass.enter"));
    }

    @Override
    public boolean canLeave(final @Nullable Entity entity, final Location location) {
        return true;
    }

    private boolean isAllowed(final @Nullable Entity entity, final Location location, final String permission) {
        final var player = actor(entity) instanceof final Player found ? found : null;
        if (player != null && hasPermission(player, "scs.bypass")) return true;
        final var claim = claim(location);
        if (claim == null) return isAllowedOutside(location, permission);
        return player != null
                ? claim.getPermissionForPlayer(permission, player)
                : claim.getPermission(permission, "Visitors");
    }

    private boolean isAllowedOutside(final Location location, final String permission) {
        final var settings = plugin.getSettings();
        // jpm-ignore lint/suspicious/ObsoleteApiUsage: see docs/adr/0001-legacy-world-identification.md
        return settings.getWorldMode(location.getWorld().getName()) != WorldMode.SURVIVAL_REQUIRING_CLAIMS
                || settings.getSettingSRC(permission);
    }

    private boolean hasPermission(final Player player, final String permission) {
        return plugin.getPlayerMain().checkPermPlayer(player, permission);
    }

    private @Nullable Claim claim(final Location location) {
        return plugin.getMain().getClaim(location.getChunk());
    }

    private static @Nullable Object actor(final @Nullable Entity entity) {
        return entity instanceof final Projectile projectile ? projectile.getShooter() : entity;
    }
}
