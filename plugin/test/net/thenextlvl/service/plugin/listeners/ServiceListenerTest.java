package net.thenextlvl.service.plugin.listeners;

import dev.nonswag.effect.Effect;
import net.milkbowl.vault.chat.Chat;
import net.milkbowl.vault.permission.Permission;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.feature.Metadata;
import net.thenextlvl.service.permission.feature.Prefixes;
import net.thenextlvl.service.plugin.Fakes;
import net.thenextlvl.service.plugin.MemoryPermissions;
import net.thenextlvl.service.plugin.wrapper.vault.VaultChatServiceWrapper;
import net.thenextlvl.service.plugin.wrapper.vault.VaultPermissionServiceWrapper;
import org.bukkit.OfflinePlayer;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServiceListenerTest {
    private final World nether = Fakes.world("nether");
    private final OfflinePlayer alice = Fakes.player("Alice");
    private final Server server = Fakes.server(List.of(nether), alice);
    private final Plugin ranks = Fakes.plugin("Ranks", server);
    private final Plugin prefixes = Fakes.plugin("Prefixes", server);
    private final MemoryPermissions memory = new MemoryPermissions(ranks);

    @Test
    void offersAControllerOnVault() {
        await(memory.createGroup(memory.getGroup("vip")));
        register(PermissionController.class, memory, ranks, ServicePriority.Normal);
        listen();

        final Permission permission = assertInstanceOf(
                VaultPermissionServiceWrapper.class, server.getServicesManager().load(Permission.class)
        );
        final Chat chat = assertInstanceOf(
                VaultChatServiceWrapper.class, server.getServicesManager().load(Chat.class)
        );
        assertEquals(1, server.getServicesManager().getRegistrations(PermissionController.class).size());

        assertTrue(permission.playerAdd("nether", alice, "portal"));
        assertTrue(permission.playerHas("nether", alice, "portal"));
        assertFalse(permission.playerHas(null, alice, "portal"));
        assertTrue(permission.playerAddGroup(null, alice, "vip"));
        assertFalse(permission.playerAddGroup(null, alice, "unknown"));
        assertEquals(List.of("vip"), List.of(permission.getPlayerGroups(null, alice)));
        // jpm-ignore lint/suspicious/Deprecation: plugins still call the deprecated method
        assertFalse(permission.playerHas((String) null, "Nobody", "portal"));

        assertEquals("", chat.getPlayerPrefix(null, alice));
        chat.setGroupPrefix((String) null, "vip", "[VIP] ");
        assertEquals("[VIP] ", chat.getPlayerPrefix(null, alice));
        chat.setPlayerPrefix(null, alice, "");
        assertEquals("[VIP] ", chat.getPlayerPrefix(null, alice));
        chat.setPlayerInfoInteger(null, alice, "homes", 3);
        assertEquals(3, chat.getPlayerInfoInteger(null, alice, "homes", 1));
        assertEquals(1, chat.getPlayerInfoInteger(null, alice, "warps", 1));
    }

    @Test
    void answersForPlayersWithoutAName() {
        final var uuid = UUID.randomUUID();
        final var nameless = Fakes.fake(OfflinePlayer.class, "nameless", Map.of("getName", arguments -> null,
                "getUniqueId", arguments -> uuid));
        register(PermissionController.class, memory, ranks, ServicePriority.Normal);
        listen();
        final Permission permission = assertInstanceOf(
                VaultPermissionServiceWrapper.class, server.getServicesManager().load(Permission.class)
        );
        assertTrue(permission.playerAdd(null, nameless, "fly"));
        assertTrue(permission.playerHas(null, nameless, "fly"));
        assertTrue(await(memory.getUser(uuid).hasPermission("fly")));
    }

    @Test
    void combinesThePermissionsAndTheChatOfAPlugin() {
        final var permission = new RanksPermission(memory, alice);
        register(Permission.class, permission, ranks, ServicePriority.Normal);
        register(Chat.class, new PrefixesChat(permission), ranks, ServicePriority.Normal);
        listen();
        assertCombined();
    }

    @Test
    void combinesThemIfTheChatIsRegisteredFirst() {
        final var permission = new RanksPermission(memory, alice);
        register(Chat.class, new PrefixesChat(permission), ranks, ServicePriority.Normal);
        register(Permission.class, permission, ranks, ServicePriority.Normal);
        listen();
        assertCombined();
    }

    @Test
    void combinesAChatWithThePermissionsOfAnotherPlugin() {
        final var permission = new RanksPermission(memory, alice);
        register(Permission.class, permission, ranks, ServicePriority.Low);
        register(Chat.class, new PrefixesChat(permission), prefixes, ServicePriority.High);
        listen();
        final var registrations = server.getServicesManager()
                .getRegistrations(PermissionController.class).stream()
                .toList();
        assertEquals(List.of("Prefixes (Vault)", "Ranks (Vault)"),
                registrations.stream().map(registration -> registration.getProvider().getName()).toList());
        assertFalse(registrations.getLast().getProvider().getUser(alice).hasFeature(Prefixes.class));
        assertPrefixesAndPermissions(registrations.getFirst().getProvider());
    }

    private void assertCombined() {
        final var registrations = server.getServicesManager()
                .getRegistrations(PermissionController.class).stream()
                .toList();
        assertEquals(
                List.of("Ranks (Vault)"),
                registrations.stream().map(registration -> registration.getProvider().getName()).toList()
        );
        assertPrefixesAndPermissions(registrations.getFirst().getProvider());
        assertEquals(
                1, server.getServicesManager().getRegistrations(net.milkbowl.vault2.permission.Permission.class).size()
        );
        assertEquals(1, server.getServicesManager().getRegistrations(net.milkbowl.vault2.chat.Chat.class).size());
    }

    private void assertPrefixesAndPermissions(final PermissionController controller) {
        final var user = controller.getUser(alice);
        final var prefixes = user.require(Prefixes.class);
        assertTrue(await(user.addPermission("fly")));
        assertTrue(await(memory.getUser(alice).hasPermission("fly")));
        assertEquals(Optional.empty(), await(prefixes.getPrefix()));
        assertTrue(await(prefixes.setPrefix("[A] ")));
        assertFalse(await(prefixes.setPrefix("[A] ")));
        assertEquals(Optional.of("[A] "), await(prefixes.getPrefix()));
        assertTrue(user.hasFeature(Metadata.class));
    }

    private void listen() {
        new ServiceListener(Fakes.plugin("ServiceIO", server));
    }

    private <T> void register(
            final Class<T> type, final T provider, final Plugin plugin, final ServicePriority priority
    ) {
        server.getServicesManager().register(type, provider, plugin, priority);
    }

    private static <T> T await(final Effect<T> effect) {
        return effect.await(Duration.ofSeconds(5));
    }
}
