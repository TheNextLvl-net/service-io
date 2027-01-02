package net.thenextlvl.service.permission;

import dev.nonswag.effect.Effect;
import net.kyori.adventure.util.TriState;
import net.thenextlvl.service.permission.feature.GroupMember;
import net.thenextlvl.service.permission.feature.Groups;
import net.thenextlvl.service.permission.feature.Prefixes;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PermissionControllerTest {
    // jpm-ignore lint/correctness/SuspiciousInvocationHandlerImplementation: the tests call no method of this plugin
    private final PermissionController permissions = new ExamplePermissions((Plugin) Proxy.newProxyInstance(
            Plugin.class.getClassLoader(), new Class<?>[]{Plugin.class}, (proxy, method, arguments) -> null
    ));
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
    void requiresOnlyFeaturesThatAreSupported() {
        assertFalse(permissions.hasFeature(Groups.class));
        assertEquals(Optional.empty(), user.getFeature(Prefixes.class));
        assertThrows(UnsupportedOperationException.class, () -> permissions.require(Groups.class));
        assertThrows(UnsupportedOperationException.class, () -> user.require(GroupMember.class));
    }

    private static <T> T await(final Effect<T> effect) {
        return effect.await(Duration.ofSeconds(5));
    }
}
