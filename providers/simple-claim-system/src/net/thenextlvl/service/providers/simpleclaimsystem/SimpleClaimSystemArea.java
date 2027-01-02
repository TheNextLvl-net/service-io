package net.thenextlvl.service.providers.simpleclaimsystem;

import fr.xyness.SCS.Types.Claim;
import net.thenextlvl.service.protection.Area;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@NullMarked
record SimpleClaimSystemArea(Claim claim) implements Area {
    private static final UUID SERVER = new UUID(0, 0);

    @Override
    public String getId() {
        return claim.getUUID() + ":" + claim.getId();
    }

    @Override
    public @Unmodifiable Set<UUID> getOwners() {
        return claim.getUUID().equals(SERVER) ? Set.of() : Set.of(claim.getUUID());
    }

    @Override
    public @Unmodifiable Set<UUID> getMembers() {
        final var members = new HashSet<>(claim.getMembers());
        members.remove(claim.getUUID());
        return Set.copyOf(members);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(claim) ? Optional.of(type.cast(claim)) : Optional.empty();
    }
}
