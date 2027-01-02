package net.thenextlvl.service.providers.iridiumskyblock;

import com.iridium.iridiumskyblock.IridiumSkyblock;
import com.iridium.iridiumskyblock.database.Island;
import com.iridium.iridiumskyblock.dependencies.iridiumteams.Rank;
import net.thenextlvl.service.protection.Area;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@NullMarked
record IridiumSkyblockArea(Island island) implements Area {
    @Override
    public String getId() {
        return String.valueOf(island.getId());
    }

    @Override
    public @Unmodifiable Set<UUID> getOwners() {
        return IridiumSkyblock.getInstance().getIslandManager().getTeamMembers(island).stream()
                .filter(user -> user.getUserRank() == Rank.OWNER.getId())
                .map(user -> user.getUuid())
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public @Unmodifiable Set<UUID> getMembers() {
        final var manager = IridiumSkyblock.getInstance().getIslandManager();
        final var members = new HashSet<UUID>();
        manager.getTeamMembers(island).forEach(user -> members.add(user.getUuid()));
        manager.getTeamTrusts(island).forEach(trust -> members.add(trust.getUser()));
        members.removeAll(getOwners());
        return Set.copyOf(members);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(island) ? Optional.of(type.cast(island)) : Optional.empty();
    }
}
