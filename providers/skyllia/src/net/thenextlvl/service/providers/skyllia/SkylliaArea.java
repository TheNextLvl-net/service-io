package net.thenextlvl.service.providers.skyllia;

import fr.euphyllia.skyllia.api.skyblock.Island;
import fr.euphyllia.skyllia.api.skyblock.Players;
import fr.euphyllia.skyllia.api.skyblock.model.RoleType;
import net.thenextlvl.service.protection.Area;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

@NullMarked
record SkylliaArea(Island island) implements Area {
    @Override
    public String getId() {
        return island.getId().toString();
    }

    @Override
    public @Unmodifiable Set<UUID> getOwners() {
        return players(role -> role == RoleType.OWNER);
    }

    @Override
    public @Unmodifiable Set<UUID> getMembers() {
        return players(role -> role != RoleType.OWNER && role != RoleType.VISITOR && role != RoleType.BAN);
    }

    private Set<UUID> players(final Predicate<RoleType> filter) {
        return island.getMembers().stream()
                .filter(player -> filter.test(player.getRoleType()))
                .map(Players::getMojangId)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(island) ? Optional.of(type.cast(island)) : Optional.empty();
    }
}
