package net.thenextlvl.service.providers.superiorskyblock;

import com.bgsoftware.superiorskyblock.api.SuperiorSkyblockAPI;
import com.bgsoftware.superiorskyblock.api.enums.HitActionResult;
import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.island.IslandPrivilege;
import com.bgsoftware.superiorskyblock.api.key.Key;
import com.bgsoftware.superiorskyblock.api.key.KeyCategory;
import com.bgsoftware.superiorskyblock.api.service.region.InteractionResult;
import com.bgsoftware.superiorskyblock.api.service.region.RegionManagerService;
import com.bgsoftware.superiorskyblock.api.wrappers.SuperiorPlayer;
import net.thenextlvl.service.Services;
import net.thenextlvl.service.protection.Area;
import net.thenextlvl.service.protection.ProtectionController;
import net.thenextlvl.service.protection.feature.Areas;
import net.thenextlvl.service.protection.feature.Movement;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.block.Action;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;

/**
 * Asks the service that the listeners of SuperiorSkyblock use as well.
 */
@NullMarked
public final class SuperiorSkyblockController implements ProtectionController, Areas, Movement {
    private final Plugin plugin;

    public SuperiorSkyblockController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "SuperiorSkyblock2";
    }

    @Override
    public boolean canPlace(final @Nullable Entity entity, final Location location) {
        return ask(entity, (service, player) -> service.handleBlockPlace(player, location.getBlock()),
                () -> canEveryone(location, KeyCategory.Action.PLACE));
    }

    @Override
    public boolean canDestroy(final @Nullable Entity entity, final Location location) {
        return ask(entity, (service, player) -> service.handleBlockBreak(player, location.getBlock()),
                () -> canEveryone(location, KeyCategory.Action.BREAK));
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Location location) {
        return ask(entity, (service, player) -> service.handleBlockInteract(
                player, location.getBlock(), Action.RIGHT_CLICK_BLOCK, null
        ), () -> isPhysical(location) || canEveryone(location, KeyCategory.Action.INTERACT));
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Entity interacted) {
        return ask(entity, (service, player) -> service.handleEntityInteract(player, interacted, null),
                () -> canEveryone(interacted, KeyCategory.Action.INTERACT));
    }

    @Override
    public boolean canInteractPhysical(final @Nullable Entity entity, final Location location) {
        return ask(entity,
                (service, player) -> service.handleBlockInteract(player, location.getBlock(), Action.PHYSICAL, null),
                () -> canEveryone(location, KeyCategory.Action.INTERACT));
    }

    @Override
    public boolean canShear(final @Nullable Entity entity, final Entity sheared) {
        return ask(entity, (service, player) -> service.handleEntityShear(player, sheared),
                () -> canEveryone(sheared.getLocation(), List.of(IslandPrivilege.getByName("ANIMAL_SHEAR"))));
    }

    /**
     * {@inheritDoc}
     * <p>
     * SuperiorSkyblock only protects other entities than players from players.
     */
    @Override
    public boolean canAttack(final Entity attacker, final Entity victim) {
        final var source = actor(attacker) instanceof final Player player ? player : null;
        if (!(victim instanceof final Player target))
            return source == null || service().handleEntityDamage(source, victim) == InteractionResult.SUCCESS;
        final var player = SuperiorSkyblockAPI.getPlayer(target);
        if (source != null) return SuperiorSkyblockAPI.getPlayer(source).canHit(player) == HitActionResult.SUCCESS;
        final var island = SuperiorSkyblockAPI.getIslandAt(target.getLocation());
        if (island == null) return true;
        final var settings = SuperiorSkyblockAPI.getSettings();
        if (island.isSpawn()) return !settings.getSpawn().isProtected() || settings.getSpawn().isPlayersDamage();
        return (settings.isCoopDamage() || !island.isCoop(player))
                && (settings.isVisitorsDamage() || !island.isVisitor(player, true));
    }

    @Override
    public @Unmodifiable List<Area> getAreas(final Location location) {
        final var island = SuperiorSkyblockAPI.getIslandAt(location);
        return island != null && island.isInsideRange(location) ? List.of(new SuperiorSkyblockArea(island)) : List.of();
    }

    @Override
    public boolean canEnter(final @Nullable Entity entity, final Location location) {
        final var island = SuperiorSkyblockAPI.getIslandAt(location);
        if (island == null) return true;
        final var bypass = IslandPrivilege.getByName("CLOSE_BYPASS");
        if (!(entity instanceof final Player found)) return !island.isLocked() || isGranted(island, bypass);
        final var player = SuperiorSkyblockAPI.getPlayer(found);
        if (island.isBanned(player) && !player.hasBypassModeEnabled()
                && !player.hasPermissionWithoutOP("superior.admin.ban.bypass"))
            return false;
        return !island.isLocked() || island.hasPermission(player, bypass);
    }

    @Override
    public boolean canLeave(final @Nullable Entity entity, final Location location) {
        if (!SuperiorSkyblockAPI.getSettings().isStopLeaving()) return true;
        if (!(entity instanceof final Player player) || SuperiorSkyblockAPI.getPlayer(player).hasBypassModeEnabled())
            return true;
        final var island = SuperiorSkyblockAPI.getIslandAt(location);
        return island == null || island.isSpawn() || !island.isInsideRange(location);
    }

    private static boolean ask(
            final @Nullable Entity entity,
            final BiFunction<RegionManagerService, SuperiorPlayer, InteractionResult> question,
            final BooleanSupplier everyone
    ) {
        if (!(actor(entity) instanceof final Player player)) return everyone.getAsBoolean();
        return question.apply(service(), SuperiorSkyblockAPI.getPlayer(player)) == InteractionResult.SUCCESS;
    }

    private static RegionManagerService service() {
        return Services.find(RegionManagerService.class).orElseThrow(() ->
                new IllegalStateException("SuperiorSkyblock2 is not enabled"));
    }

    /**
     * SuperiorSkyblock only protects these blocks from being stepped on.
     */
    private static boolean isPhysical(final Location location) {
        final var type = location.getBlock().getType();
        return type == Material.FARMLAND || type == Material.TURTLE_EGG;
    }

    private static boolean canEveryone(final Location location, final KeyCategory.Action action) {
        final var categories = SuperiorSkyblockAPI.getSettings().getBlockCategoriesMapping()
                .getCategories(Key.of(location.getBlock()));
        return canEveryone(location, privileges(categories, action));
    }

    private static boolean canEveryone(final Entity entity, final KeyCategory.Action action) {
        final var categories = SuperiorSkyblockAPI.getSettings().getEntityCategoriesMapping()
                .getCategories(Key.of(entity));
        return canEveryone(entity.getLocation(), privileges(categories, action));
    }

    private static List<IslandPrivilege> privileges(
            final Collection<KeyCategory> categories, final KeyCategory.Action action
    ) {
        return categories.stream()
                .map(category -> category.getRequiredPrivilege(action))
                .filter(Objects::nonNull)
                .toList();
    }

    private static boolean canEveryone(final Location location, final List<IslandPrivilege> privileges) {
        final var islands = SuperiorSkyblockAPI.getGrid().isIslandsWorld(location.getWorld());
        if (!islands && !SuperiorSkyblockAPI.getSettings().getSpawn().isProtected()) return true;
        final var island = SuperiorSkyblockAPI.getIslandAt(location);
        if (island == null) return !islands;
        return island.isInsideRange(location)
                && privileges.stream().allMatch(privilege -> isGranted(island, privilege));
    }

    private static boolean isGranted(final Island island, final IslandPrivilege privilege) {
        final var guest = SuperiorSkyblockAPI.getRoles().getGuestRole();
        return island.hasPermission(guest, privilege) || island.hasPermission(guest, IslandPrivilege.getByName("ALL"));
    }

    private static @Nullable Object actor(final @Nullable Entity entity) {
        return entity instanceof final Projectile projectile ? projectile.getShooter() : entity;
    }
}
