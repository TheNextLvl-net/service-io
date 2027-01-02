package net.thenextlvl.service.providers.towny;

import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import net.thenextlvl.service.protection.Area;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@NullMarked
record TownArea(Town town) implements Area {
    @Override
    public String getId() {
        return town.getUUID().toString();
    }

    @Override
    public @Unmodifiable Set<UUID> getOwners() {
        final var mayor = town.getMayor();
        return mayor != null && mayor.getUUID() != null ? Set.of(mayor.getUUID()) : Set.of();
    }

    @Override
    public @Unmodifiable Set<UUID> getMembers() {
        final var owners = getOwners();
        return town.getResidents().stream().map(Resident::getUUID).filter(Objects::nonNull)
                .filter(id -> !owners.contains(id)).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(town) ? Optional.of(type.cast(town)) : Optional.empty();
    }
}
