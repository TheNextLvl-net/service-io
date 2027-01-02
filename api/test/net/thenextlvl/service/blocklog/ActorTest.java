package net.thenextlvl.service.blocklog;

import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ActorTest {
    private final UUID uniqueId = UUID.randomUUID();

    @Test
    void identifiesPlayersByTheirId() {
        final var player = entity(Player.class, EntityType.PLAYER);
        assertEquals(new PlayerActor(uniqueId), Actor.of(player));
        assertEquals(Actor.of(player), Actor.of(entity(Player.class, EntityType.PLAYER)));
    }

    @Test
    void recognizesPlayersAmongEntities() {
        final Entity player = entity(Player.class, EntityType.PLAYER);
        assertEquals(new PlayerActor(uniqueId), Actor.of(player));
    }

    @Test
    void identifiesEntitiesByTheirId() {
        assertEquals(
                new EntityActor(uniqueId, EntityType.CREEPER), Actor.of(entity(Creeper.class, EntityType.CREEPER))
        );
    }

    private <T extends Entity> T entity(final Class<T> type, final EntityType entityType) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "getUniqueId" -> uniqueId;
                    case "getType" -> entityType;
                    default -> throw new UnsupportedOperationException(method.getName());
                }));
    }
}
