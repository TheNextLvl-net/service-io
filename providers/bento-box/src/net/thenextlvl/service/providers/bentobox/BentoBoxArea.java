package net.thenextlvl.service.providers.bentobox;

import net.thenextlvl.service.protection.Area;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import world.bentobox.bentobox.database.objects.Island;
import world.bentobox.bentobox.managers.RanksManager;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@NullMarked
record BentoBoxArea(Island island) implements Area {
    @Override
    public String getId() {
        return island.getUniqueId();
    }

    @Override
    public Set<UUID> getOwners() {
        return Optional.ofNullable(island.getOwner()).map(Set::of).orElseGet(Set::of);
    }

    @Override
    public @Unmodifiable Set<UUID> getMembers() {
        final var members = new HashSet<>(island.getMemberSet(RanksManager.COOP_RANK));
        members.removeAll(getOwners());
        return Set.copyOf(members);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(island) ? Optional.of(type.cast(island)) : Optional.empty();
    }
}
