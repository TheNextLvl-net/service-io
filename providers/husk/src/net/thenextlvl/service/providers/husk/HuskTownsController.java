package net.thenextlvl.service.providers.husk;

import net.thenextlvl.service.protection.Area;
import net.william278.husktowns.BukkitHuskTowns;
import net.william278.husktowns.api.BukkitHuskTownsAPI;
import net.william278.husktowns.libraries.cloplib.operation.Operation;
import net.william278.husktowns.town.Town;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.List;

@NullMarked
public final class HuskTownsController extends HuskController {
    private final BukkitHuskTowns plugin;

    public HuskTownsController(final Plugin plugin) {
        super(plugin);
        this.plugin = (BukkitHuskTowns) plugin;
    }

    @Override
    boolean isAllowed(final @Nullable Player player, final String operation, final Location location) {
        final var api = BukkitHuskTownsAPI.getInstance();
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
    public boolean canAttack(final Entity attacker, final Entity victim) {
        final var player = player(attacker);
        return (player == null || !(victim instanceof final Player target) || !isFriendlyFire(player, target))
                && super.canAttack(attacker, victim);
    }

    private boolean isFriendlyFire(final Player attacker, final Player victim) {
        if (plugin.getSettings().getGeneral().isAllowFriendlyFire() || attacker.equals(victim)) return false;
        final var api = BukkitHuskTownsAPI.getInstance();
        final var town = api.getUserTown(attacker).orElse(null);
        final var other = api.getUserTown(victim).orElse(null);
        return town != null && other != null && town.town().areRelationsBilateral(other.town(), Town.Relation.ALLY);
    }

    @Override
    public List<Area> getAreas(final Location location) {
        return BukkitHuskTownsAPI.getInstance().getClaimAt(location)
                .<List<Area>>map(claim -> List.of(new HuskTownsArea(claim, claim.isAdminClaim(plugin))))
                .orElseGet(List::of);
    }
}
