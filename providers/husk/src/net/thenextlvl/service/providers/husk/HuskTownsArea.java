package net.thenextlvl.service.providers.husk;

import net.thenextlvl.service.protection.Area;
import net.william278.husktowns.claim.TownClaim;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@NullMarked
record HuskTownsArea(TownClaim claim, boolean admin) implements Area {
    @Override
    public String getId() {
        return String.valueOf(claim.town().getId());
    }

    @Override
    public @Unmodifiable Set<UUID> getOwners() {
        return admin ? Set.of() : Set.of(claim.town().getMayor());
    }

    @Override
    public @Unmodifiable Set<UUID> getMembers() {
        final var members = new HashSet<>(claim.town().getMembers().keySet());
        members.removeAll(getOwners());
        return Set.copyOf(members);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        if (type.isInstance(claim)) return Optional.of(type.cast(claim));
        return type.isInstance(claim.town()) ? Optional.of(type.cast(claim.town())) : Optional.empty();
    }
}
