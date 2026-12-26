package net.thenextlvl.service.permission;

import net.kyori.adventure.util.TriState;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.effect.EffectException;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PermissionControllerTest {
    private final PermissionController permissions = new ExamplePermissions((Plugin) Proxy.newProxyInstance(
            Plugin.class.getClassLoader(), new Class<?>[]{Plugin.class}, (proxy, method, arguments) -> null));
    private final User user = permissions.getUser(UUID.randomUUID());

    @Test
    void changesNothingUntilTheEffectRuns() {
        final var add = user.addPermission("example.fly");
        assertEquals(TriState.NOT_SET, await(user.checkPermission("example.fly")));
        assertTrue(await(add));
        assertFalse(await(add));
        assertTrue(await(user.hasPermission("example.fly")));
        assertTrue(await(user.setPermission("example.fly", false)));
        assertFalse(await(user.hasPermission("example.fly")));
        assertTrue(await(user.removePermission("example.fly")));
        assertEquals(TriState.NOT_SET, await(user.checkPermission("example.fly")));
    }

    @Test
    void readsNothingFromAProviderWithoutGroupsAndPrefixes() {
        assertFalse(permissions.supportsGroups());
        assertFalse(permissions.supportsPrefixes());
        assertEquals(Set.of(), await(permissions.getGroups()));
        assertEquals(Set.of(), await(user.getGroups()));
        assertFalse(await(user.inGroup("vip")));
        assertEquals(Optional.empty(), await(user.getPrimaryGroup()));
        assertEquals(Optional.empty(), await(user.getPrefix()));
        assertEquals(Optional.empty(), user.getCachedPrefix());
        assertThrows(UnsupportedOperationException.class, () -> permissions.getGroup("vip"));
    }

    @Test
    void failsChangesThatAreNotSupported() {
        assertUnsupported(user.setPrefix("[VIP] "));
        assertUnsupported(user.setSuffix(null));
        assertUnsupported(user.addGroup("vip"));
        assertUnsupported(user.removeGroup("vip"));
        assertUnsupported(user.setPrimaryGroup("vip"));
    }

    private static void assertUnsupported(final Effect<Boolean> change) {
        final var failure = assertThrows(EffectException.class, () -> await(change));
        assertInstanceOf(UnsupportedOperationException.class, failure.reason().error());
    }

    private static <T> T await(final Effect<T> effect) {
        return effect.await(Duration.ofSeconds(5));
    }
}
