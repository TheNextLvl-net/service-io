package net.thenextlvl.service.providers.griefprevention;

import me.ryanhamshire.GriefPrevention.Claim;
import net.thenextlvl.service.protection.Area;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@NullMarked
record ClaimArea(Claim claim) implements Area {
    @Override
    public String getId() {
        return String.valueOf(claim.getID());
    }

    @Override
    public @Unmodifiable Set<UUID> getOwners() {
        final var owner = claim.getOwnerID();
        return owner != null ? Set.of(owner) : Set.of();
    }

    @Override
    public @Unmodifiable Set<UUID> getMembers() {
        final var builders = new ArrayList<String>();
        final var containers = new ArrayList<String>();
        final var accessors = new ArrayList<String>();
        final var managers = new ArrayList<String>();
        claim.getPermissions(builders, containers, accessors, managers);
        final var members = new HashSet<UUID>();
        for (final var trusted : List.of(builders, containers, accessors, managers))
            for (final var id : trusted) parse(id).ifPresent(members::add);
        members.removeAll(getOwners());
        return Set.copyOf(members);
    }

    /**
     * Claims also trust everyone with {@code public} and permissions with {@code [permission]}.
     */
    private static Optional<UUID> parse(final String id) {
        try {
            return Optional.of(UUID.fromString(id));
        } catch (final IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(claim) ? Optional.of(type.cast(claim)) : Optional.empty();
    }
}
