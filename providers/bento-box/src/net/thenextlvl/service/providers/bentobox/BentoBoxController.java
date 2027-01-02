package net.thenextlvl.service.providers.bentobox;

import net.thenextlvl.service.protection.Area;
import net.thenextlvl.service.protection.ProtectionController;
import net.thenextlvl.service.protection.feature.Areas;
import net.thenextlvl.service.protection.feature.Movement;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Sign;
import org.bukkit.entity.AbstractVillager;
import org.bukkit.entity.Allay;
import org.bukkit.entity.Animals;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Boat;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Vehicle;
import org.bukkit.entity.Villager;
import org.bukkit.entity.minecart.HopperMinecart;
import org.bukkit.entity.minecart.PoweredMinecart;
import org.bukkit.entity.minecart.RideableMinecart;
import org.bukkit.entity.minecart.StorageMinecart;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import world.bentobox.bentobox.BentoBox;
import world.bentobox.bentobox.api.commands.admin.AdminSwitchCommand;
import world.bentobox.bentobox.api.flags.Flag;
import world.bentobox.bentobox.api.metadata.MetaDataValue;
import world.bentobox.bentobox.api.user.User;
import world.bentobox.bentobox.database.objects.Island;
import world.bentobox.bentobox.lists.Flags;
import world.bentobox.bentobox.managers.RanksManager;
import world.bentobox.bentobox.util.Util;

import java.util.List;
import java.util.Optional;

/**
 * Uses the same flags as the listeners of BentoBox, for the islands of all its game modes, such as BSkyBlock and
 * AOneBlock.
 */
@NullMarked
public final class BentoBoxController implements ProtectionController, Areas, Movement {
    private final Plugin plugin;

    public BentoBoxController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "BentoBox";
    }

    @Override
    public boolean canPlace(final @Nullable Entity entity, final Location location) {
        return isAllowed(entity, location, Flags.PLACE_BLOCKS);
    }

    @Override
    public boolean canDestroy(final @Nullable Entity entity, final Location location) {
        final var block = location.getBlock();
        final var own = breakFlag(location);
        if (own.isPresent()) return isAllowed(entity, location, own.get());
        final var used = interactFlag(block);
        return isAllowed(entity, location, isHarvest(block.getType()) ? Flags.HARVEST : Flags.BREAK_BLOCKS)
                && (used == null || isAllowed(entity, location, used));
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Location location) {
        final var type = location.getBlock().getType();
        final var candle = Tag.CANDLES.isTagged(type) || Tag.CANDLE_CAKES.isTagged(type);
        final var flag = candle
                ? Flags.CANDLES
                : type == Material.ROOTED_DIRT ? Flags.BREAK_BLOCKS : interactFlag(location.getBlock());
        return flag == null || isAllowed(entity, location, flag);
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Entity interacted) {
        final var location = interacted.getLocation();
        if (interacted instanceof ItemFrame)
            return isAllowed(entity, location, Flags.PLACE_BLOCKS) && isAllowed(entity, location, Flags.ITEM_FRAME);
        final var flag = switch (interacted) {
            case final ArmorStand ignored -> Flags.ARMOR_STAND;
            case final Vehicle vehicle -> vehicleFlag(vehicle);
            case final Villager ignored -> Flags.TRADING;
            case final Allay ignored -> Flags.ALLAY;
            default -> interacted.getType().name().equals("COPPER_GOLEM") ? Flags.ALLAY : null;
        };
        return flag == null || isAllowed(entity, location, flag);
    }

    @Override
    public boolean canInteractPhysical(final @Nullable Entity entity, final Location location) {
        final var type = location.getBlock().getType();
        if (Tag.PRESSURE_PLATES.isTagged(type)) return isAllowed(entity, location, Flags.PRESSURE_PLATE);
        return switch (type) {
            case FARMLAND -> isAllowed(entity, location, Flags.CROP_TRAMPLE);
            case TURTLE_EGG -> isAllowed(entity, location, Flags.TURTLE_EGGS);
            default -> true;
        };
    }

    @Override
    public boolean canTrample(final @Nullable Entity entity, final Location location) {
        return isAllowed(entity, location, Flags.CROP_TRAMPLE);
    }

    @Override
    public boolean canShear(final @Nullable Entity entity, final Entity sheared) {
        return isAllowed(entity, sheared.getLocation(), Flags.SHEARING);
    }

    /**
     * {@inheritDoc}
     * <p>
     * BentoBox only protects from players, and visitors of an island from everything if it is configured to.
     */
    @Override
    public boolean canAttack(final Entity attacker, final Entity victim) {
        if (victim instanceof final Player player) return canAttackPlayer(attacker, player);
        if (!(actor(attacker) instanceof final Player player)) return !(victim instanceof ItemFrame)
                || !BentoBox.getInstance().getIWM().inWorld(victim.getLocation())
                || Flags.ITEM_FRAME_DAMAGE.isSetForWorld(victim.getWorld());
        if (victim instanceof Vehicle && !(victim instanceof LivingEntity) && attacker instanceof Projectile)
            return true;
        final var location = victim.getLocation();
        if (victim instanceof Hanging || victim instanceof ArmorStand || victim instanceof EnderCrystal) {
            if (!isAllowed(player, location, Flags.BREAK_BLOCKS)) return false;
            if (victim instanceof ItemFrame) return isAllowed(player, location, Flags.ITEM_FRAME);
            return !(victim instanceof ArmorStand) || isAllowed(player, location, Flags.ARMOR_STAND);
        }
        final var flag = hurtFlag(victim);
        return flag == null || isAllowed(player, location, flag);
    }

    private static boolean canAttackPlayer(final Entity attacker, final Player victim) {
        final var worlds = BentoBox.getInstance().getIWM();
        final var world = victim.getWorld();
        if (!worlds.inWorld(world) || attacker.equals(victim)) return true;
        if (victim.hasMetadata("NPC") || attacker.hasMetadata("NPC")) return true;
        final var pvp = pvpFlag(world);
        if (isPvpAllowed(victim.getLocation(), pvp)) return true;
        final var cause = attacker instanceof Projectile ? DamageCause.PROJECTILE : DamageCause.ENTITY_ATTACK;
        if (worlds.getIvSettings(world).contains(cause.name())
                && !BentoBox.getInstance().getIslands().userIsOnIsland(world, User.getInstance(victim)))
            return false;
        final var actor = actor(attacker);
        return !(actor instanceof Player) || actor.equals(victim) || isSet(attacker.getLocation(), pvp);
    }

    private static boolean isPvpAllowed(final Location location, final Flag pvp) {
        return BentoBox.getInstance().getIslands().getIslandAt(location).map(island -> island.isAllowed(pvp))
                .orElseGet(() -> Flags.PVP_OUTSIDE_ISLANDS.isSetForWorld(location.getWorld()));
    }

    private static boolean isSet(final Location location, final Flag setting) {
        if (!BentoBox.getInstance().getIWM().inWorld(location)) return true;
        return island(location).map(island -> island.isAllowed(setting))
                .orElseGet(() -> setting.isSetForWorld(location.getWorld()));
    }

    private static Flag pvpFlag(final World world) {
        return switch (world.getEnvironment()) {
            case NETHER -> Flags.PVP_NETHER;
            case THE_END -> Flags.PVP_END;
            default -> Flags.PVP_OVERWORLD;
        };
    }

    @Override
    public @Unmodifiable List<Area> getAreas(final Location location) {
        if (!BentoBox.getInstance().getIWM().inWorld(location)) return List.of();
        return island(location).<Area>map(BentoBoxArea::new).stream().toList();
    }

    @Override
    public boolean canEnter(final @Nullable Entity entity, final Location location) {
        if (entity != null && (entity.isOp() || entity.hasMetadata("NPC"))) return true;
        return island(location).map(island -> {
            if (!(entity instanceof final Player player)) return isAllowed(island, null, Flags.LOCK);
            final var prefix = BentoBox.getInstance().getIWM().getPermissionPrefix(player.getWorld());
            if (island.isBanned(player.getUniqueId())) return player.hasPermission(prefix + "mod.bypassban");
            return isAllowed(island, player, Flags.LOCK) || player.hasPermission(prefix + "mod.bypasslock");
        }).orElse(true);
    }

    @Override
    public boolean canLeave(final @Nullable Entity entity, final Location location) {
        return true;
    }

    private static boolean isAllowed(final @Nullable Entity entity, final Location location, final Flag flag) {
        final var bentoBox = BentoBox.getInstance();
        if (!bentoBox.getIWM().inWorld(location)) return true;
        final var player = actor(entity) instanceof final Player found ? found : null;
        final var island = island(location);
        if (island.isEmpty())
            return flag.isSetForWorld(location.getWorld())
                    || player != null && canBypass(player, location, flag, false);
        if (island.get().isDeleted() || island.get().isDeletable())
            return player != null && canBypass(player, location, flag, false);
        return isAllowed(island.get(), player, flag) || player != null && canBypass(player, location, flag, true);
    }

    private static boolean isAllowed(final Island island, final @Nullable Player player, final Flag flag) {
        if (flag.getType() == Flag.Type.WORLD_SETTING) return flag.isSetForWorld(island.getWorld());
        if (player != null) return island.isAllowed(User.getInstance(player), flag);
        return RanksManager.VISITOR_RANK >= island.getFlag(flag);
    }

    private static boolean canBypass(
            final Player player, final Location location, final Flag flag, final boolean island
    ) {
        final var user = User.getInstance(player);
        if (user.getMetaData(AdminSwitchCommand.META_TAG).map(MetaDataValue::asBoolean).orElse(false)) return false;
        final var prefix = BentoBox.getInstance().getIWM().getPermissionPrefix(location.getWorld()) + "mod.bypass";
        return user.hasPermission(prefix + "protect")
                || user.hasPermission(prefix + "." + flag.getID() + ".everywhere")
                || island && user.hasPermission(prefix + "." + flag.getID() + ".island");
    }

    private static Optional<Island> island(final Location location) {
        return BentoBox.getInstance().getIslands().getProtectedIslandAt(location);
    }

    private static @Nullable Object actor(final @Nullable Entity entity) {
        return entity instanceof final Projectile projectile ? projectile.getShooter() : entity;
    }

    /**
     * Returns the flag that a game mode uses instead of the usual ones, which exists since BentoBox 3.27.
     */
    private static Optional<Flag> breakFlag(final Location location) {
        try {
            return BentoBox.getInstance()
                    .getIWM()
                    .getAddon(location.getWorld())
                    .flatMap(addon -> addon.getBreakFlag(location));
        } catch (final NoSuchMethodError e) {
            return Optional.empty();
        }
    }

    private static boolean isHarvest(final Material type) {
        return switch (type) {
            case MELON, PUMPKIN, COCOA, SWEET_BERRY_BUSH, BAMBOO, NETHER_WART, CACTUS, SUGAR_CANE -> true;
            case MELON_STEM, PUMPKIN_STEM, ATTACHED_MELON_STEM, ATTACHED_PUMPKIN_STEM -> false;
            default -> Tag.CROPS.isTagged(type);
        };
    }

    private static @Nullable Flag hurtFlag(final Entity victim) {
        if (Util.isTamableEntity(victim)) return Flags.HURT_TAMED_ANIMALS;
        if (Util.isPassiveEntity(victim)) return Flags.HURT_ANIMALS;
        if (victim instanceof AbstractVillager) return Flags.HURT_VILLAGERS;
        if (Util.isHostileEntity(victim)) return Flags.HURT_MONSTERS;
        if (victim instanceof Boat) return Flags.BOAT;
        return victim instanceof Minecart ? Flags.MINECART : null;
    }

    private static @Nullable Flag vehicleFlag(final Vehicle vehicle) {
        return switch (vehicle) {
            case final Animals ignored -> Flags.RIDING;
            case final RideableMinecart ignored -> Flags.MINECART;
            case final StorageMinecart ignored -> Flags.CHEST;
            case final HopperMinecart ignored -> Flags.HOPPER;
            case final PoweredMinecart ignored -> Flags.FURNACE;
            case final Boat ignored -> Flags.BOAT;
            default -> null;
        };
    }

    private static @Nullable Flag interactFlag(final Block block) {
        final var type = block.getType();
        if (Tag.FLOWER_POTS.isTagged(type)) return Flags.FLOWER_POT;
        if (Tag.ANVIL.isTagged(type)) return Flags.ANVIL;
        if (Tag.BUTTONS.isTagged(type)) return Flags.BUTTON;
        if (Tag.BEDS.isTagged(type)) return Flags.BED;
        if (Tag.DOORS.isTagged(type)) return Flags.DOOR;
        if (Tag.SHULKER_BOXES.isTagged(type)) return Flags.SHULKER_BOX;
        if (Tag.TRAPDOORS.isTagged(type)) return Flags.TRAPDOOR;
        if (Tag.FENCE_GATES.isTagged(type)) return Flags.GATE;
        if (Tag.ALL_SIGNS.isTagged(type))
            return block.getState() instanceof final Sign sign && !sign.isWaxed() ? Flags.SIGN_EDITING : null;
        return switch (type.name()) {
            case "BEACON" -> Flags.BEACON;
            case "BELL" -> Flags.BELL_RINGING;
            case "BREWING_STAND" -> Flags.BREWING;
            case "BEEHIVE", "BEE_NEST" -> Flags.HIVE;
            case "BARREL" -> Flags.BARREL;
            case "CANDLE" -> Flags.CANDLES;
            case "CRAFTER" -> Flags.CRAFTER;
            case "CHEST" -> Flags.CHEST;
            case "TRAPPED_CHEST" -> Flags.TRAPPED_CHEST;
            case "COMPOSTER" -> Flags.COMPOSTER;
            case "DISPENSER" -> Flags.DISPENSER;
            case "DROPPER" -> Flags.DROPPER;
            case "HOPPER" -> Flags.HOPPER;
            case "BLAST_FURNACE", "CAMPFIRE", "FURNACE", "SMOKER" -> Flags.FURNACE;
            case "ENCHANTING_TABLE" -> Flags.ENCHANTING;
            case "ENDER_CHEST" -> Flags.ENDER_CHEST;
            case "JUKEBOX" -> Flags.JUKEBOX;
            case "NOTE_BLOCK" -> Flags.NOTE_BLOCK;
            case "CRAFTING_TABLE", "CARTOGRAPHY_TABLE", "GRINDSTONE", "STONECUTTER", "LOOM" -> Flags.CRAFTING;
            case "STRAW_BED" -> Flags.BED;
            case "LEVER" -> Flags.LEVER;
            case "REDSTONE_WIRE", "REPEATER", "COMPARATOR", "DAYLIGHT_DETECTOR" -> Flags.REDSTONE;
            case "DRAGON_EGG" -> Flags.DRAGON_EGG;
            case "END_PORTAL_FRAME", "RESPAWN_ANCHOR" -> Flags.PLACE_BLOCKS;
            case "SWEET_BERRY_BUSH" -> Flags.HARVEST;
            case "CAVE_VINES" -> Flags.BREAK_BLOCKS;
            case "CAKE" -> Flags.CAKE;
            case "CHISELED_BOOKSHELF" -> Flags.BOOKSHELF;
            default -> {
                if (type.name().endsWith("_SHELF")) yield Flags.BOOKSHELF;
                if (type.name().endsWith("COPPER_CHEST")) yield Flags.CHEST;
                yield type.name().endsWith("COPPER_GOLEM_STATUE") ? Flags.BREAK_BLOCKS : null;
            }
        };
    }
}
