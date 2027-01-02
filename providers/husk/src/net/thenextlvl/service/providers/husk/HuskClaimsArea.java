package net.thenextlvl.service.providers.husk;

import net.thenextlvl.service.protection.Area;
import net.william278.huskclaims.claim.Claim;
import org.bukkit.World;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * HuskClaims has no ids for claims, so they are identified by where they are.
 */
@NullMarked
record HuskClaimsArea(Claim claim, World world) implements Area {
    @Override
    public String getId() {
        final var near = claim.getRegion().getNearCorner();
        final var far = claim.getRegion().getFarCorner();
        // jpm-ignore lint/suspicious/ObsoleteApiUsage: another format would change the IDs of existing claims
        return "%s:%s,%s:%s,%s"
                .formatted(world.getName(), near.getBlockX(), near.getBlockZ(), far.getBlockX(), far.getBlockZ());
    }

    @Override
    public @Unmodifiable Set<UUID> getOwners() {
        return claim.getOwner().stream().collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public @Unmodifiable Set<UUID> getMembers() {
        final var members = new HashSet<>(claim.getTrustedUsers().keySet());
        members.removeAll(getOwners());
        return Set.copyOf(members);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(claim) ? Optional.of(type.cast(claim)) : Optional.empty();
    }
}
