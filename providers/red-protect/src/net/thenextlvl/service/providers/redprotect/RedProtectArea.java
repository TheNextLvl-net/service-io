package net.thenextlvl.service.providers.redprotect;

import br.net.fabiozumbi12.RedProtect.Bukkit.Region;
import br.net.fabiozumbi12.RedProtect.Core.region.PlayerRegion;
import net.thenextlvl.service.protection.Area;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

@NullMarked
record RedProtectArea(Region region) implements Area {
    @Override
    public String getId() {
        return region.getName();
    }

    @Override
    public @Unmodifiable Set<UUID> getOwners() {
        return Set.copyOf(ids(region.getLeaders()));
    }

    @Override
    public @Unmodifiable Set<UUID> getMembers() {
        final var members = ids(region.getMembers());
        members.addAll(ids(region.getAdmins()));
        members.removeAll(getOwners());
        return Set.copyOf(members);
    }

    /**
     * RedProtect stores names in offline mode, and the name of the server for its own regions.
     */
    private static Set<UUID> ids(final Set<PlayerRegion> players) {
        final var ids = new HashSet<UUID>();
        players.stream().map(PlayerRegion::getUUID).flatMap(RedProtectArea::parse).forEach(ids::add);
        return ids;
    }

    private static Stream<UUID> parse(final String id) {
        try {
            return Stream.of(UUID.fromString(id));
        } catch (final IllegalArgumentException e) {
            return Stream.empty();
        }
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(region) ? Optional.of(type.cast(region)) : Optional.empty();
    }
}
