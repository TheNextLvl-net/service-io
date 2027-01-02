package net.thenextlvl.service.providers.worldguard;

import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import net.thenextlvl.service.protection.Area;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@NullMarked
record WorldGuardArea(ProtectedRegion region) implements Area {
    @Override
    public String getId() {
        return region.getId();
    }

    @Override
    public @Unmodifiable Set<UUID> getOwners() {
        return Set.copyOf(region.getOwners().getUniqueIds());
    }

    @Override
    public @Unmodifiable Set<UUID> getMembers() {
        final var members = new HashSet<>(region.getMembers().getUniqueIds());
        members.removeAll(region.getOwners().getUniqueIds());
        return Set.copyOf(members);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(region) ? Optional.of(type.cast(region)) : Optional.empty();
    }
}
