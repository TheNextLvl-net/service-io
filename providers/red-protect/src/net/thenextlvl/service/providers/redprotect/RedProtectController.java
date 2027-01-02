package net.thenextlvl.service.providers.redprotect;

import br.net.fabiozumbi12.RedProtect.Bukkit.RedProtect;
import br.net.fabiozumbi12.RedProtect.Bukkit.Region;
import net.thenextlvl.service.protection.Area;
import net.thenextlvl.service.protection.ProtectionController;
import net.thenextlvl.service.protection.feature.Areas;
import net.thenextlvl.service.protection.feature.Movement;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.entity.Animals;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Golem;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.LeashHitch;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.entity.WaterMob;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.BiPredicate;

/**
 * Uses the same flags as the listeners of RedProtect.
 */
@NullMarked
public final class RedProtectController implements ProtectionController, Areas, Movement {
    private final Plugin plugin;

    public RedProtectController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "RedProtect";
    }

    @Override
    public boolean canPlace(final @Nullable Entity entity, final Location location) {
        final var region = region(location);
        if (region == null) return canBuildInWorld(entity, location);
        final var type = location.getBlock().getType();
        return region.canPlace(type) || isAllowed(entity, region, "build", Region::canBuild);
    }

    @Override
    public boolean canDestroy(final @Nullable Entity entity, final Location location) {
        final var region = region(location);
        if (region == null) return canBuildInWorld(entity, location);
        final var block = location.getBlock();
        return region.canBreak(block.getType()) || region.canTree(block) || region.canMining(block)
                || region.canCrops(block, true) || isAllowed(entity, region, "build", Region::canBuild);
    }

    private static boolean canBuildInWorld(final @Nullable Entity entity, final Location location) {
        if (entity != null && entity.hasPermission("redprotect.bypass.world")) return true;
        // jpm-ignore lint/suspicious/ObsoleteApiUsage: see docs/adr/0001-legacy-world-identification.md
        final var world = RedProtect.get().getConfigManager().globalFlagsRoot()
                .worlds.get(location.getWorld().getName());
        return world == null || world.build;
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Location location) {
        final var region = region(location);
        if (region == null) return true;
        final var block = location.getBlock();
        final var type = block.getType();
        if (Tag.PRESSURE_PLATES.isTagged(type)) return isAllowed(entity, region, "press-plate", Region::canPressPlate);
        if (type == Material.DRAGON_EGG || type == Material.NOTE_BLOCK || type == Material.CAKE)
            return isAllowed(entity, region, "build", Region::canBuild);
        if (Tag.BEDS.isTagged(type)) return isAllowed(entity, region, "allow-home", Region::isHomeAllowed)
                || isAllowed(entity, region, "build", Region::canBuild);
        if (Tag.ALL_SIGNS.isTagged(type)) return isAllowed(entity, region, "sign", Region::canSign);
        if (type == Material.ENDER_CHEST) return isAllowed(entity, region, "ender-chest", Region::canEnderChest);
        if (type == Material.LECTERN) return true;
        if (type == Material.LEVER) return isAllowed(entity, region, "lever", Region::canLever);
        if (Tag.BUTTONS.isTagged(type)) return isAllowed(entity, region, "button", Region::canButton);
        if (Tag.DOORS.isTagged(type) || Tag.TRAPDOORS.isTagged(type) || Tag.FENCE_GATES.isTagged(type))
            return isAllowed(entity, region, "door", Region::canDoor);
        if (type == Material.DAYLIGHT_DETECTOR
                || type == Material.COMPARATOR
                || type == Material.REPEATER
                || type == Material.REDSTONE_WIRE)
            return isAllowed(entity, region, "redstone", Region::canRedstone);
        if (Tag.CAMPFIRES.isTagged(type) || block.getState(false) instanceof InventoryHolder)
            return isAllowed(entity, region, "chest", Region::canChest);
        return true;
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Entity interacted) {
        final var region = region(interacted.getLocation());
        if (region == null)
            return !(interacted instanceof ArmorStand) || canBuildInWorld(entity, interacted.getLocation());
        if (interacted instanceof LeashHitch) return isAllowed(entity, region, "build", Region::canBuild)
                || isAllowed(entity, region, "passives", Region::canInteractPassives);
        if (interacted instanceof Hanging || interacted instanceof ArmorStand)
            return isAllowed(entity, region, "build", Region::canBuild);
        if (interacted instanceof Minecart || interacted instanceof Boat)
            return isAllowed(entity, region, "minecart", Region::canMinecart);
        return !isPassive(interacted) || isAllowed(entity, region, "passives", Region::canInteractPassives);
    }

    private static boolean isPassive(final Entity entity) {
        return entity instanceof Animals
                || entity instanceof Villager
                || entity instanceof Golem
                || entity instanceof WaterMob;
    }

    @Override
    public boolean canInteractPhysical(final @Nullable Entity entity, final Location location) {
        if (location.getBlock().getType() != Material.FARMLAND) return canInteract(entity, location);
        final var region = region(location);
        return region == null || region.canCrops() || isAllowed(entity, region, "build", Region::canBuild);
    }

    @Override
    public boolean canAttack(final Entity attacker, final Entity victim) {
        final var region = region(victim.getLocation());
        if (attacker instanceof final Player player && victim instanceof final Player other)
            return player.equals(other)
                    || canAttack(region, player, other) && canAttack(region(player.getLocation()), player, other);
        if (victim instanceof ArmorStand) return canAttackArmorStand(region, attacker, victim);
        if (region == null || !(attacker instanceof final Player player)) return true;
        if (victim instanceof Hanging) return region.canBuild(player) || region.canBreak(victim.getType());
        if (victim instanceof WaterMob && region.canFish(player)) return true;
        return !isPassive(victim) || region.canInteractPassives(player);
    }

    private static boolean canAttackArmorStand(
            final @Nullable Region region, final Entity attacker, final Entity victim
    ) {
        if (region == null) return !(attacker instanceof Player) || canBuildInWorld(attacker, victim.getLocation());
        return attacker instanceof final Player player
                && (region.canBuild(player) || region.canBreak(victim.getType()));
    }

    private static boolean canAttack(final @Nullable Region region, final Player attacker, final Player victim) {
        return region == null || !region.flagExists("pvp") || region.canPVP(attacker, victim);
    }

    @Override
    public boolean canEnter(final @Nullable Entity entity, final Location location) {
        final var region = region(location);
        return region == null || !(entity instanceof Player) && !region.flagExists("enter")
                || isAllowed(entity, region, "enter", Region::canEnter);
    }

    @Override
    public boolean canLeave(final @Nullable Entity entity, final Location location) {
        final var region = region(location);
        return region == null || !(entity instanceof Player) && !region.flagExists("exit")
                || isAllowed(entity, region, "exit", Region::canExit);
    }

    @Override
    public @Unmodifiable List<Area> getAreas(final Location location) {
        return RedProtect.get().getAPI().getGroupRegions(location).values().stream()
                .sorted((first, second) -> Integer.compare(second.getPrior(), first.getPrior()))
                .<Area>map(RedProtectArea::new).toList();
    }

    private static boolean isAllowed(
            final @Nullable Entity entity, final Region region,
            final String flag, final BiPredicate<Region, Player> check
    ) {
        return entity instanceof final Player player ? check.test(region, player) : region.getFlagBool(flag);
    }

    private static @Nullable Region region(final Location location) {
        return RedProtect.get().getAPI().getRegion(location);
    }
}
