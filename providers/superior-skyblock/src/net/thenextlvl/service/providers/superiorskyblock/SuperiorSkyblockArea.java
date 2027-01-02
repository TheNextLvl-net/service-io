package net.thenextlvl.service.providers.superiorskyblock;

import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.wrappers.SuperiorPlayer;
import net.thenextlvl.service.protection.Area;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@NullMarked
record SuperiorSkyblockArea(Island island) implements Area {
    @Override
    public String getId() {
        return island.isSpawn() ? "spawn" : island.getUniqueId().toString();
    }

    @Override
    public @Unmodifiable Set<UUID> getOwners() {
        return island.isSpawn() ? Set.of() : Set.of(island.getOwner().getUniqueId());
    }

    @Override
    public @Unmodifiable Set<UUID> getMembers() {
        if (island.isSpawn()) return Set.of();
        final var owners = getOwners();
        return Stream.concat(island.getIslandMembers(false).stream(), island.getCoopPlayers().stream())
                .map(SuperiorPlayer::getUniqueId)
                .filter(id -> !owners.contains(id))
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(island) ? Optional.of(type.cast(island)) : Optional.empty();
    }
}
