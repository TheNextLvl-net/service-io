package net.thenextlvl.service.blocklog;

import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LogQueryTest {
    private static final Duration AGE = Duration.ofHours(1);
    private final World world = fake(World.class);
    private final OfflinePlayer player = fake(OfflinePlayer.class);
    private final Location location = new Location(world, 1.5, 64.2, -3.7);

    @Test
    void looksForEveryActionByDefault() {
        final var query = LogQuery.around(location, 5, AGE);
        assertEquals(Set.of(LogAction.values()), query.actions());
        assertEquals(LogQuery.DEFAULT_LIMIT, query.limit());
        assertNull(query.player());
    }

    @Test
    void usesTheBlockOfTheLocation() {
        final var query = LogQuery.at(location, AGE);
        assertEquals(new Location(world, 1, 64, -4), query.center());
        assertEquals(0, query.radius());
    }

    @Test
    void doesNotShareTheLocation() {
        final var query = LogQuery.at(location, AGE);
        final var center = query.center();
        assertNotNull(center);
        center.add(10, 0, 0);
        location.add(10, 0, 0);
        assertEquals(new Location(world, 1, 64, -4), query.center());
    }

    @Test
    void narrowsAQuery() {
        final var query = LogQuery.around(location, 5, AGE)
                .withPlayer(player)
                .withActions(LogAction.DESTROY)
                .withLimit(3);
        assertEquals(player, query.player());
        assertEquals(Set.of(LogAction.DESTROY), query.actions());
        assertEquals(3, query.limit());
        assertEquals(5, query.radius());
    }

    @Test
    void refusesQueriesForEverything() {
        assertThrows(
                IllegalArgumentException.class, () -> new LogQuery(null, 0, AGE, null, Set.of(LogAction.PLACE), 1)
        );
    }

    @Test
    void refusesValuesOutOfRange() {
        final var query = LogQuery.by(player, AGE);
        assertThrows(IllegalArgumentException.class, () -> query.withLimit(0));
        assertThrows(IllegalArgumentException.class, query::withActions);
        assertThrows(IllegalArgumentException.class, () -> LogQuery.by(player, Duration.ZERO));
        assertThrows(IllegalArgumentException.class, () -> LogQuery.around(location, -1, AGE));
        assertThrows(IllegalArgumentException.class, () -> LogQuery.at(new Location(null, 0, 0, 0), AGE));
    }

    private static <T> T fake(final Class<T> type) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "equals" -> proxy == arguments[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "toString" -> type.getSimpleName();
                    default -> throw new UnsupportedOperationException(method.getName());
                }));
    }
}
