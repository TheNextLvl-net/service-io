package net.thenextlvl.service.providers.residence;

import com.bekvon.bukkit.residence.containers.ResidencePlayer;
import com.bekvon.bukkit.residence.protection.ClaimedResidence;
import net.thenextlvl.service.protection.Area;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@NullMarked
record ResidenceArea(ClaimedResidence residence) implements Area {
    @Override
    public String getId() {
        return residence.getName();
    }

    @Override
    public @Unmodifiable Set<UUID> getOwners() {
        return residence.isServerLand() ? Set.of() : Set.of(residence.getOwnerUUID());
    }

    @Override
    public @Unmodifiable Set<UUID> getMembers() {
        final var owners = getOwners();
        return residence.getTrustedPlayers().stream()
                .map(ResidencePlayer::getUniqueId)
                .filter(id -> !owners.contains(id))
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(residence) ? Optional.of(type.cast(residence)) : Optional.empty();
    }
}
