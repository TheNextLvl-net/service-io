package net.thenextlvl.service.providers.plotsquared;

import com.plotsquared.core.database.DBFunc;
import com.plotsquared.core.plot.Plot;
import net.thenextlvl.service.protection.Area;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * A claimed plot, which can be several merged ones.
 */
@NullMarked
record PlotSquaredArea(Plot plot) implements Area {
    @Override
    public String getId() {
        final var id = plot.getId().toString();
        final var area = plot.getArea() != null ? plot.getArea().getId() : null;
        return area != null ? area + ";" + id : id;
    }

    @Override
    public @Unmodifiable Set<UUID> getOwners() {
        return players(plot.getOwners());
    }

    @Override
    public @Unmodifiable Set<UUID> getMembers() {
        final var members = new HashSet<>(plot.getTrusted());
        members.addAll(plot.getMembers());
        members.removeAll(plot.getOwners());
        return players(members);
    }

    /**
     * PlotSquared uses special IDs for everyone and for the server.
     */
    private static Set<UUID> players(final Set<UUID> ids) {
        final var players = new HashSet<>(ids);
        players.remove(DBFunc.EVERYONE);
        players.remove(DBFunc.SERVER);
        return Set.copyOf(players);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(plot) ? Optional.of(type.cast(plot)) : Optional.empty();
    }
}
