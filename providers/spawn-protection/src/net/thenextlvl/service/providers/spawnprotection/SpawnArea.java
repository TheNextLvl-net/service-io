package net.thenextlvl.service.providers.spawnprotection;

import net.thenextlvl.service.protection.Area;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@NullMarked
record SpawnArea() implements Area {
    @Override
    public String getId() {
        return "spawn";
    }

    @Override
    public @Unmodifiable Set<UUID> getOwners() {
        return Set.of();
    }

    @Override
    public @Unmodifiable Set<UUID> getMembers() {
        return Set.of();
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Optional.empty();
    }
}
