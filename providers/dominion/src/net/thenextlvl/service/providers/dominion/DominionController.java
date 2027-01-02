package net.thenextlvl.service.providers.dominion;

import cn.lunadeer.dominion.api.DominionAPI;
import cn.lunadeer.dominion.api.dtos.flag.EnvFlag;
import cn.lunadeer.dominion.api.dtos.flag.Flags;
import cn.lunadeer.dominion.api.dtos.flag.PriFlag;
import net.thenextlvl.service.protection.Area;
import net.thenextlvl.service.protection.ProtectionController;
import net.thenextlvl.service.protection.feature.Areas;
import net.thenextlvl.service.protection.feature.Movement;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.entity.Animals;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Vehicle;
import org.bukkit.entity.Villager;
import org.bukkit.entity.WanderingTrader;
import org.bukkit.entity.minecart.RideableMinecart;
import org.bukkit.material.Colorable;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Uses the same flags as the listeners of Dominion.
 */
@NullMarked
public final class DominionController implements ProtectionController, Areas, Movement {
    private final Plugin plugin;

    public DominionController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "Dominion";
    }

    @Override
    public boolean canPlace(final @Nullable Entity entity, final Location location) {
        final var type = location.getBlock().getType();
        if (Tag.CROPS.isTagged(type)) return isAllowed(entity, location, Flags.SOWING);
        return isAllowed(entity, location, Tag.SAPLINGS.isTagged(type) ? Flags.PLANT_TREE : Flags.PLACE);
    }

    @Override
    public boolean canDestroy(final @Nullable Entity entity, final Location location) {
        return isAllowed(
                entity, location, Tag.CROPS.isTagged(location.getBlock().getType()) ? Flags.HARVEST : Flags.BREAK_BLOCK
        );
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Location location) {
        final var type = location.getBlock().getType();
        if (type == Material.FLOWER_POT)
            return isAllowed(entity, location, Flags.FLOWER_POT)
                    && isAllowed(entity, location, Flags.PLACE_FLOWER_POT_CONTENT);
        final var flag = flag(type);
        return flag == null || isAllowed(entity, location, flag);
    }

    private static @Nullable PriFlag flag(final Material type) {
        if (Tag.DOORS.isTagged(type)) return Flags.DOOR;
        if (Tag.TRAPDOORS.isTagged(type)) return Flags.TRAPDOOR;
        if (Tag.FENCE_GATES.isTagged(type)) return Flags.FENCE_GATE;
        if (Tag.BUTTONS.isTagged(type)) return Flags.BUTTON;
        if (Tag.BEDS.isTagged(type)) return Flags.BED;
        if (Tag.SIGNS.isTagged(type)) return Flags.EDIT_SIGN;
        if (Tag.SHULKER_BOXES.isTagged(type)) return Flags.SHULKER_BOX;
        if (Tag.FLOWER_POTS.isTagged(type)) return Flags.BREAK_FLOWER_POT_CONTENT;
        if (Tag.CAVE_VINES.isTagged(type)) return Flags.HARVEST;
        return switch (type.name()) {
            case "STRAW_BED" -> Flags.BED;
            case "SWEET_BERRY_BUSH" -> Flags.HARVEST;
            case "LEVER" -> Flags.LEVER;
            case "REDSTONE_WIRE" -> Flags.RED_STONE_POWDER;
            case "REPEATER" -> Flags.REPEATER;
            case "COMPARATOR" -> Flags.COMPARER;
            case "NOTE_BLOCK" -> Flags.NOTE_BLOCK;
            case "CHEST" -> Flags.CHEST;
            case "BARREL" -> Flags.BARREL;
            case "HOPPER" -> Flags.HOPPER;
            case "DROPPER" -> Flags.DROPPER;
            case "DISPENSER" -> Flags.DISPENSER;
            case "FURNACE" -> Flags.FURNACE;
            case "BLAST_FURNACE" -> Flags.BLAST_FURNACE;
            case "SMOKER" -> Flags.SMOKER;
            case "CRAFTING_TABLE" -> Flags.CRAFT;
            case "ANVIL" -> Flags.ANVIL;
            case "CRAFTER" -> Flags.CRAFTER;
            case "ENCHANTING_TABLE" -> Flags.ENCHANT;
            case "BREWING_STAND" -> Flags.BREW;
            case "BEACON" -> Flags.BEACON;
            case "JUKEBOX" -> Flags.JUKEBOX;
            case "LECTERN" -> Flags.LECTERN;
            case "CHISELED_BOOKSHELF" -> Flags.BOOKSHELF;
            case "DRAGON_EGG" -> Flags.DRAGON_EGG;
            case "RESPAWN_ANCHOR" -> Flags.ANCHOR;
            case "CAKE" -> Flags.CAKE;
            case "BEEHIVE", "BEE_NEST" -> Flags.HONEY;
            default -> {
                if (type.name().endsWith("_SHELF")) yield Flags.SHELF;
                yield type.name().endsWith("COPPER_CHEST") ? Flags.COPPER_CHEST : null;
            }
        };
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Entity interacted) {
        final var location = interacted.getLocation();
        final var flag = switch (interacted) {
            case final ItemFrame frame ->
                    frame.getItem().isEmpty() ? Flags.ITEM_FRAME_CONTENT : Flags.ITEM_FRAME_INTERACTIVE;
            case final ArmorStand ignored -> Flags.ARMOR_STAND_INTERACTIVE;
            case final Villager ignored -> Flags.TRADE;
            case final WanderingTrader ignored -> Flags.TRADE;
            case final Animals ignored -> Flags.FEED;
            default -> null;
        };
        return (flag == null || isAllowed(entity, location, flag))
                && (!(interacted instanceof Colorable) || isAllowed(entity, location, Flags.DYE))
                && (!isRideable(interacted) || isAllowed(entity, location, Flags.RIDING));
    }

    private static boolean isRideable(final Entity entity) {
        return entity instanceof Vehicle && (!(entity instanceof Minecart) || entity instanceof RideableMinecart);
    }

    @Override
    public boolean canInteractPhysical(final @Nullable Entity entity, final Location location) {
        final var type = location.getBlock().getType();
        if (type == Material.FARMLAND) return canTrample(entity, location);
        if (!Tag.PRESSURE_PLATES.isTagged(type)) return true;
        if (entity == null || entity instanceof Player) return isAllowed(entity, location, Flags.PRESSURE);
        return isAllowed(location, entity instanceof Projectile ? Flags.TRIG_PRESSURE_PROJ : Flags.TRIG_PRESSURE_MOB);
    }

    @Override
    public boolean canTrample(final @Nullable Entity entity, final Location location) {
        return isAllowed(location, entity == null || entity instanceof Player ? Flags.TRAMPLE : Flags.MOB_TRAMPLE);
    }

    @Override
    public boolean canShear(final @Nullable Entity entity, final Entity sheared) {
        return isAllowed(entity, sheared.getLocation(), Flags.SHEAR)
                && (!(sheared instanceof Colorable) || isAllowed(entity, sheared.getLocation(), Flags.DYE));
    }

    @Override
    public boolean canAttack(final Entity attacker, final Entity victim) {
        final var location = victim.getLocation();
        if (!(actor(attacker) instanceof final Player player)) return canMobAttack(attacker, victim);
        if (attacker instanceof Arrow && !isAllowed(player, location, Flags.ARROW_HIT)) return false;
        if (attacker instanceof Arrow && !isObject(victim)
                && !isAllowed(player, location, Flags.ARROW_DAMAGE))
            return false;
        if (victim instanceof final Player target) return player.equals(target)
                || isAllowed(player, location, Flags.PVP) && isAllowed(target, location, Flags.PVP);
        final var direct = attacker instanceof Player;
        final var flag = switch (victim) {
            case final ArmorStand ignored ->
                    direct ? Flags.ARMOR_STAND_DIRECT_BREAK : Flags.ARMOR_STAND_PROJECTILE_BREAK;
            case final ItemFrame frame when direct && isHoldingItem(frame) -> Flags.ITEM_FRAME_CONTENT;
            case final Hanging ignored ->
                    direct ? Flags.HANGING_ENTITY_DIRECT_BREAK : Flags.HANGING_ENTITY_PROJECTILE_BREAK;
            case final Animals ignored when direct -> Flags.ANIMAL_KILLING;
            case final Monster ignored when direct -> Flags.MONSTER_KILLING;
            case final Villager ignored when direct -> Flags.VILLAGER_KILLING;
            case final Vehicle ignored when direct && !(victim instanceof LivingEntity) -> Flags.VEHICLE_DESTROY;
            default -> null;
        };
        return flag == null || isAllowed(player, location, flag);
    }

    /**
     * Hits on these are not reported as damage by an arrow.
     */
    private static boolean isObject(final Entity entity) {
        return entity instanceof Hanging
                ? !isHoldingItem(entity)
                : entity instanceof Vehicle && !(entity instanceof LivingEntity);
    }

    private static boolean isHoldingItem(final Entity entity) {
        return entity instanceof final ItemFrame frame && !frame.getItem().isEmpty();
    }

    private static boolean canMobAttack(final Entity attacker, final Entity victim) {
        if (victim instanceof ArmorStand) return isAllowed(victim.getLocation(), Flags.ARMOR_STAND_MOB_DAMAGE);
        if (isHoldingItem(victim)) return true;
        if (victim instanceof Hanging) return isAllowed(victim.getLocation(), Flags.HANGING_ENTITY_MOB_DAMAGE);
        if (!(victim instanceof Player) || !(actor(attacker) instanceof Enemy)) return true;
        return isAllowed(
                attacker instanceof Projectile ? victim.getLocation() : attacker.getLocation(), Flags.MONSTER_DAMAGE
        );
    }

    @Override
    public @Unmodifiable List<Area> getAreas(final Location location) {
        final var dominion = DominionAPI.getInstance().getDominion(location);
        return dominion != null ? List.of(new DominionArea(dominion)) : List.of();
    }

    @Override
    public boolean canEnter(final @Nullable Entity entity, final Location location) {
        return isAllowed(entity, location, Flags.MOVE);
    }

    @Override
    public boolean canLeave(final @Nullable Entity entity, final Location location) {
        return true;
    }

    private static boolean isAllowed(final @Nullable Entity entity, final Location location, final PriFlag flag) {
        if (actor(entity) instanceof final Player player)
            return DominionAPI.getInstance().checkPrivilegeFlagSilence(location, flag, player);
        final var read = Flags.resolveReadFlag(flag);
        final var dominion = DominionAPI.getInstance().getDominion(location);
        return !read.getEnable() || dominion == null || dominion.getGuestFlagValue(read);
    }

    private static boolean isAllowed(final Location location, final EnvFlag flag) {
        return DominionAPI.getInstance().checkEnvironmentFlag(location, flag);
    }

    private static @Nullable Object actor(final @Nullable Entity entity) {
        return entity instanceof final Projectile projectile ? projectile.getShooter() : entity;
    }
}
