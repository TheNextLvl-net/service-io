package net.thenextlvl.service.plugin.placeholder;

import io.github.miniplaceholders.api.MiniPlaceholders;
import io.papermc.paper.plugin.configuration.PluginMeta;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.logger.slf4j.ComponentLogger;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.feature.GroupManagement;
import net.thenextlvl.service.permission.feature.GroupMember;
import net.thenextlvl.service.permission.feature.Prefixes;
import net.thenextlvl.service.placeholder.Expansion;
import net.thenextlvl.service.placeholder.PlaceholderController;
import net.thenextlvl.service.placeholder.Placeholders;
import net.thenextlvl.service.plugin.Fakes;
import net.thenextlvl.service.plugin.MemoryPermissions;
import net.thenextlvl.service.plugin.listeners.ExpansionListener;
import net.thenextlvl.service.providers.miniplaceholders.MiniPlaceholdersController;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.event.server.ServiceRegisterEvent;
import org.bukkit.event.server.ServiceUnregisterEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicePriority;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PlaceholdersTest {
    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final Server server = Fakes.server(List.of());
    private final PluginMeta meta = Fakes.fake(PluginMeta.class, "ServiceIO", Map.of(
            "getAuthors", arguments -> List.of("Tester"), "getVersion", arguments -> "1.0"));
    private final Plugin plugin = Fakes.fake(Plugin.class, "ServiceIO", Map.of("getServer", arguments -> server,
            "getPluginMeta", arguments -> meta, "getLogger", arguments -> Logger.getLogger("ServiceIO"),
            "getComponentLogger", arguments -> ComponentLogger.logger("ServiceIO")));
    private final MemoryPermissions permissions = new MemoryPermissions(plugin);
    private final PlaceholderController controller = new MiniPlaceholdersController(plugin);
    private final ExpansionListener listener = new ExpansionListener(plugin);
    private final Player steve = new Online("Steve").player;
    private final Player alex = new Online("Alex").player;

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        setServer(server);
        server.getServicesManager().register(PermissionController.class, permissions, plugin, ServicePriority.Normal);
    }

    @AfterEach
    void tearDown() throws ReflectiveOperationException {
        server.getServicesManager().getRegistrations(Expansion.class).forEach(this::unregistered);
        setServer(null);
    }

    private static void setServer(final @Nullable Server server) throws ReflectiveOperationException {
        final var field = Bukkit.class.getDeclaredField("server");
        field.setAccessible(true);
        field.set(null, server);
    }

    @Test
    void theOrderOfPluginsDoesNotMatter() {
        offer(Expansion.builder(plugin, "early").global("value", arguments -> Component.text("a")).build());
        connect();
        offer(Expansion.builder(plugin, "late").global("value", arguments -> Component.text("b")).build());
        assertEquals(Component.text("a b"), parse("<early_value> <late_value>"));
    }

    @Test
    void anUnregisteredExpansionIsGone() {
        connect();
        final var registration = offer(Expansion.builder(plugin, "test").global("value", arguments -> Component.text("a")).build());
        assertEquals(1, MiniPlaceholders.expansionCount());
        unregistered(registration);
        assertEquals(0, MiniPlaceholders.expansionCount());
        assertEquals(Component.text("<test_value>"), parse("<test_value>"));
    }

    @Test
    void withoutAPlaceholderPluginOnlyTagsAreApplied() {
        ServicePlaceholders.create(plugin).register();
        assertEquals(Component.text("<serviceio_version>", NamedTextColor.RED), parse("<red><serviceio_version>"));
    }

    @Test
    void passesArgumentsAndPlayers() {
        connect();
        offer(Expansion.builder(plugin, "test")
                .player("echo", (player, arguments) -> Component.text(player.getName() + arguments))
                .relational("echo", (player, other, arguments) -> Component.text(player.getName() + other.getName() + arguments))
                .relational("pair", (player, other, arguments) -> Component.text(player.getName() + other.getName() + arguments))
                .build());
        assertEquals(Component.text("Steve[a, b c]"), parse("<test_echo:a:'b c'>"));
        assertEquals(Component.text("SteveAlex[x]"), Placeholders.parseRelational("<test_rel_pair:x>", steve, alex).compact());
        assertEquals(Component.text("<test_echo>"), Placeholders.parse("<test_echo>", null).compact());
    }

    @Test
    void aPlaceholderThatFailsStaysInTheText() {
        connect();
        offer(Expansion.builder(plugin, "test").global("broken", arguments -> {
            throw new IllegalStateException("broken on purpose");
        }).global("nothing", arguments -> null).build());
        assertEquals(Component.text("<test_broken> <test_nothing>"), parse("<test_broken> <test_nothing>"));
    }

    @Test
    void rejectsInvalidAndTakenNames() {
        assertThrows(IllegalArgumentException.class, () -> Expansion.builder(plugin, "my_plugin"));
        final var builder = Expansion.builder(plugin, "test").global("value", arguments -> null);
        assertThrows(IllegalArgumentException.class, () -> builder.player("value", (player, arguments) -> null));
        assertThrows(IllegalArgumentException.class, () -> builder.global("Value", arguments -> null));
    }

    @Test
    void aResolverIsAboutItsPlayerAndNotAboutTheViewer() {
        connect();
        offer(Expansion.builder(plugin, "test")
                .player("name", (player, arguments) -> Component.text(String.valueOf(player.getName())))
                .relational("pair", (player, other, arguments) -> Component.text(player.getName() + other.getName()))
                .build());
        final var miniMessage = MiniMessage.miniMessage();
        assertEquals(Component.text("Steve"), miniMessage.deserialize("<test_name>", alex, Placeholders.resolver(steve)).compact());
        assertEquals(Component.text("SteveAlex"), miniMessage.deserialize("<test_rel_pair>", alex,
                Placeholders.relationalResolver(steve, alex)).compact());
    }

    @Test
    void ownTagsTakePrecedence() {
        connect();
        offer(ServicePlaceholders.create(plugin));
        assertEquals(Component.text("mine"), Placeholders.parse("<serviceio_version>", null,
                Placeholder.unparsed("serviceio_version", "mine")).compact());
    }

    @Test
    void prefixesKeepTheirColors() {
        connect();
        offer(ServicePlaceholders.create(plugin));
        final var user = permissions.getUser(steve).require(Prefixes.class);
        user.setPrefix("&cAdmin").await(TIMEOUT);
        user.setSuffix("<blue>VIP").await(TIMEOUT);
        assertEquals(Component.text("Admin", NamedTextColor.RED), parse("<serviceio_prefix>"));
        assertEquals(Component.text("VIP", NamedTextColor.BLUE), parse("<serviceio_suffix>"));
        assertEquals(Component.text("Steve", NamedTextColor.GOLD), parse("<serviceio_displayname>"));
    }

    @Test
    void tagsInValuesAreNotParsed() {
        connect();
        offer(ServicePlaceholders.create(plugin));
        final var group = "<click:run_command:'/op Steve'>free</click>";
        final var management = permissions.require(GroupManagement.class);
        management.createGroup(management.getGroup(group)).await(TIMEOUT);
        permissions.getUser(steve).require(GroupMember.class).addGroup(group).await(TIMEOUT);
        assertEquals(Component.text(group), parse("<serviceio_groups>"));
    }

    private Component parse(final String text) {
        return Placeholders.parse(text, steve).compact();
    }

    private void connect() {
        listener.onServiceRegister(new ServiceRegisterEvent(register(PlaceholderController.class, controller)));
    }

    private RegisteredServiceProvider<Expansion> offer(final Expansion expansion) {
        final var registration = register(Expansion.class, expansion);
        listener.onServiceRegister(new ServiceRegisterEvent(registration));
        return registration;
    }

    private void unregistered(final RegisteredServiceProvider<Expansion> registration) {
        server.getServicesManager().unregister(Expansion.class, registration.getProvider());
        listener.onServiceUnregister(new ServiceUnregisterEvent(registration));
    }

    private <T> RegisteredServiceProvider<T> register(final Class<T> type, final T provider) {
        server.getServicesManager().register(type, provider, plugin, ServicePriority.Normal);
        return new RegisteredServiceProvider<>(type, provider, ServicePriority.Normal, plugin);
    }

    private static final class Online {
        private final UUID id = UUID.randomUUID();
        private final Player player;

        private Online(final String name) {
            player = Fakes.fake(Player.class, name, Map.of("getUniqueId", arguments -> id,
                    "getPlayer", arguments -> self(),
                    "displayName", arguments -> Component.text(name, NamedTextColor.GOLD)));
        }

        private Player self() {
            return player;
        }
    }
}
