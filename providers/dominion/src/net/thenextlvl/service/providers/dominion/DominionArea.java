package net.thenextlvl.service.providers.dominion;

import cn.lunadeer.dominion.api.dtos.DominionDTO;
import cn.lunadeer.dominion.api.dtos.MemberDTO;
import net.thenextlvl.service.protection.Area;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@NullMarked
record DominionArea(DominionDTO dominion) implements Area {
    @Override
    public String getId() {
        return dominion.getId().toString();
    }

    @Override
    public @Unmodifiable Set<UUID> getOwners() {
        return Set.of(dominion.getOwner());
    }

    @Override
    public @Unmodifiable Set<UUID> getMembers() {
        return dominion.getMembers().stream()
                .map(MemberDTO::getPlayerUUID)
                .filter(id -> !id.equals(dominion.getOwner()))
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(dominion) ? Optional.of(type.cast(dominion)) : Optional.empty();
    }
}
