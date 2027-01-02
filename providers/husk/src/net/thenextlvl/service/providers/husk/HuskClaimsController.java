package net.thenextlvl.service.providers.husk;

import net.thenextlvl.service.protection.Area;
import net.thenextlvl.service.protection.feature.Movement;
import net.william278.huskclaims.BukkitHuskClaims;
import net.william278.huskclaims.api.BukkitHuskClaimsAPI;
import net.william278.huskclaims.claim.Claim;
import net.william278.huskclaims.libraries.cloplib.operation.Operation;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

@NullMarked
public final class HuskClaimsController extends HuskController implements Movement {
    private final BukkitHuskClaims plugin;

    public HuskClaimsController(final Plugin plugin) {
        super(plugin);
        this.plugin = (BukkitHuskClaims) plugin;
    }

    @Override
    boolean isAllowed(final @Nullable Player player, final String operation, final Location location) {
        final var api = BukkitHuskClaimsAPI.getInstance();
        final var type = api.getOperationTypeRegistry().getOperationType(operation).orElseThrow();
        final var position = api.getPosition(location);
        return api.isOperationAllowed(player != null
                ? Operation.of(api.getOnlineUser(player), type, position, true)
                : Operation.of(type, position, true));
    }

    @Override
    boolean isFarmBlock(final String block) {
        return plugin.getOperationListener().getChecker().isFarmMaterial(block);
    }

    @Override
    boolean isPressureSensitive(final String block) {
        return plugin.getOperationListener().getChecker().isPressureSensitiveMaterial(block);
    }

    @Override
    public boolean canInteract(final @Nullable Entity entity, final Entity interacted) {
        return isPetAllowed(player(entity), interacted) && super.canInteract(entity, interacted);
    }

    @Override
    public boolean canAttack(final Entity attacker, final Entity victim) {
        return isPetAllowed(player(attacker), victim) && super.canAttack(attacker, victim);
    }

    private boolean isPetAllowed(final @Nullable Player player, final Entity entity) {
        if (player == null || !(entity instanceof final Tameable pet) || !plugin.getSettings().getPets().isEnabled())
            return true;
        return plugin.getPetOwner(pet).map(owner -> owner.getUuid().equals(player.getUniqueId())).orElse(true);
    }

    @Override
    public @Unmodifiable List<Area> getAreas(final Location location) {
        return claim(location).stream()
                .flatMap(claim -> Stream.concat(Stream.of(claim), claim.getParent().stream()))
                .<Area>map(claim -> new HuskClaimsArea(claim, location.getWorld()))
                .toList();
    }

    @Override
    public boolean canEnter(final @Nullable Entity entity, final Location location) {
        final var bans = plugin.getSettings().getClaims().getBans();
        final var claim = claim(location).orElse(null);
        if (claim == null) return true;
        final var hidden = bans.isPrivateClaims() && claim.isPrivateClaim();
        if (!(entity instanceof final Player player)) return !hidden;
        final var user = plugin.getOnlineUser(player);
        if (plugin.isIgnoringClaims(user)) return true;
        if (bans.isEnabled() && claim.isUserBanned(user)) return false;
        return !hidden || claim.getOwner().filter(player.getUniqueId()::equals).isPresent()
                || claim.getTrustLevel(user, plugin).isPresent();
    }

    @Override
    public boolean canLeave(final @Nullable Entity entity, final Location location) {
        return true;
    }

    private static Optional<Claim> claim(final Location location) {
        final var api = BukkitHuskClaimsAPI.getInstance();
        return api.getClaimAt(api.getPosition(location));
    }
}
