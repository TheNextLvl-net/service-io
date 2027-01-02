package net.thenextlvl.service.plugin.listeners;

import dev.nonswag.effect.Effect;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.logger.slf4j.ComponentLogger;
import net.milkbowl.vault.chat.Chat;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault2.chat.ChatUnlocked;
import net.milkbowl.vault2.permission.Permission;
import net.milkbowl.vault2.permission.PermissionUnlocked;
import net.thenextlvl.service.DoNotWrap;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.bank.BankController;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.plugin.Fakes;
import net.thenextlvl.service.plugin.MemoryPermissions;
import net.thenextlvl.service.plugin.wrapper.Wrapper;
import org.bukkit.OfflinePlayer;
import org.bukkit.Server;
import org.bukkit.event.server.ServiceRegisterEvent;
import org.bukkit.event.server.ServiceUnregisterEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicePriority;
import org.jspecify.annotations.NullMarked;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@NullMarked
class WrapperSelectionTest {
    private static final Class<net.milkbowl.vault2.economy.Economy> UNLOCKED =
            net.milkbowl.vault2.economy.Economy.class;

    private boolean enabled = true;
    private final OfflinePlayer alice = Fakes.player("Alice");
    private final Server server = Fakes.server(List.of(), alice);
    private final Plugin plugin = Fakes.fake(Plugin.class, "Coins", Map.of("getServer", arguments -> server,
            "isEnabled", arguments -> enabled, "getComponentLogger", arguments -> ComponentLogger.logger("Coins")));
    private final ServiceListener listener = new ServiceListener(Fakes.plugin("ServiceIO", server));

    private final Service<EconomyController> controller = new Service<>(EconomyController.class, new Coins(plugin));
    private final Service<EconomyController> hidden = new Service<>(EconomyController.class, new HiddenCoins(plugin));
    private final Service<Economy> vault = new Service<>(Economy.class, Fakes.fake(Economy.class, "vault",
            Map.of("getName", arguments -> "Coins", "hasBankSupport", arguments -> true,
                    "hasAccount", arguments -> false, "createPlayerAccount", arguments -> true)));
    private final Service<net.milkbowl.vault2.economy.Economy> unlocked = new Service<>(UNLOCKED,
            Fakes.fake(UNLOCKED, "unlocked", Map.of("getName", arguments -> "Coins")));

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        Fakes.setServer(server);
    }

    @AfterEach
    void tearDown() throws ReflectiveOperationException {
        Fakes.setServer(null);
    }

    @Test
    void offersWhatThePluginDoesNotProvideItself() {
        inAnyOrder(List.of(controller), Set.of(Economy.class, UNLOCKED));
        inAnyOrder(List.of(vault), Set.of(EconomyController.class, BankController.class, UNLOCKED));
        inAnyOrder(List.of(unlocked), Set.of(EconomyController.class, Economy.class));
        inAnyOrder(List.of(controller, vault), Set.of(BankController.class, UNLOCKED));
        inAnyOrder(List.of(controller, unlocked), Set.of(Economy.class));
        inAnyOrder(List.of(controller, vault, unlocked), Set.of(BankController.class));
    }

    @Test
    void doesNotPutAnAnnotatedControllerOnVault() {
        inAnyOrder(List.of(hidden), Set.of());
        inAnyOrder(List.of(hidden, vault), Set.of(BankController.class, UNLOCKED));
        inAnyOrder(List.of(hidden, vault, unlocked), Set.of(BankController.class));
    }

    @Test
    void asksTheControllerInsteadOfVault() {
        for (final var economy : List.of(controller, hidden))
            for (final var order : orders(List.of(economy, vault))) {
                order.forEach(this::add);
                final var wrapper = wrappers(UNLOCKED).getFirst();
                assertEquals(Set.of("coins", "gems"), Set.copyOf(wrapper.currencies()));
                assertTrue(wrapper.hasMultiCurrencySupport());
                // jpm-ignore lint/suspicious/Deprecation: plugins still call the deprecated method
                assertTrue(wrapper.createAccount(alice.getUniqueId(), "Alice"));
                order.forEach(this::remove);
            }
    }

    @Test
    void goesBackToVaultWithoutAController() {
        add(vault);
        add(controller);
        remove(controller);
        assertEquals(Set.of(EconomyController.class, BankController.class, UNLOCKED), wrapped());
        remove(vault);
        assertEquals(Set.of(), wrapped());
    }

    @Test
    void keepsWrappersThatDoNotChange() {
        add(controller);
        final var before = wrappers(UNLOCKED).getFirst();
        add(new Service<>(
                BankController.class, Fakes.fake(BankController.class, "bank", Map.of("getName", arguments -> "Bank"))
        ));
        assertSame(before, wrappers(UNLOCKED).getFirst());
    }

    @Test
    void addsNothingToAPluginThatIsBeingDisabled() {
        add(controller);
        add(vault);
        enabled = false;
        remove(controller);
        assertFalse(wrapped().contains(EconomyController.class));
        remove(vault);
        assertEquals(Set.of(), wrapped());
    }

    @Test
    void offersPermissionsOfAPluginWithAVaultHookOnce() {
        final var memory = new MemoryPermissions(plugin);
        final var ranks = new RanksPermission(memory, alice);
        final var permission = new Service<>(net.milkbowl.vault.permission.Permission.class, ranks);
        final var chat = new Service<>(Chat.class, new PrefixesChat(ranks));
        final var permissions = new Service<>(PermissionController.class, memory);
        final Class<?> unlockedPermission = Permission.class;
        final Class<?> unlockedChat = net.milkbowl.vault2.chat.Chat.class;
        final var current = new Service<>(PermissionUnlocked.class,
                Fakes.fake(PermissionUnlocked.class, "current", Map.of("getName", arguments -> "Ranks")));
        final var currentChat = new Service<>(
                ChatUnlocked.class, Fakes.fake(ChatUnlocked.class, "chat", Map.of("getName", arguments -> "Ranks"))
        );
        inAnyOrder(List.of(permissions), Set.of(permission.type(), chat.type(), unlockedPermission, unlockedChat,
                PermissionUnlocked.class, ChatUnlocked.class));
        inAnyOrder(List.of(permission, chat), Set.of(PermissionController.class, unlockedPermission, unlockedChat,
                PermissionUnlocked.class, ChatUnlocked.class));
        inAnyOrder(List.of(permissions, permission, chat),
                Set.of(unlockedPermission, unlockedChat, PermissionUnlocked.class, ChatUnlocked.class));
        final var legacy = new Service<>(Permission.class, new LegacyUnlockedPermission());
        inAnyOrder(List.of(current, currentChat), Set.of(PermissionController.class, permission.type(), chat.type()));
        inAnyOrder(List.of(legacy), Set.of(PermissionController.class, permission.type(), PermissionUnlocked.class));
        inAnyOrder(List.of(current, currentChat, legacy),
                Set.of(PermissionController.class, permission.type(), chat.type()));
        inAnyOrder(List.of(currentChat), Set.of(PermissionController.class, chat.type()));
        for (final var order : orders(List.of(permission, currentChat))) {
            order.forEach(this::add);
            assertEquals(List.of(), wrappers(permission.type()));
            assertEquals(1, wrappers(chat.type()).size());
            order.forEach(this::remove);
            assertEquals(Set.of(), wrapped());
        }
        inAnyOrder(List.of(current, permission), Set.of(PermissionController.class, unlockedPermission));
        inAnyOrder(List.of(permissions, current, currentChat),
                Set.of(permission.type(), chat.type(), unlockedPermission, unlockedChat));
    }

    @Test
    void neverPutsVaultUnlockedNextToAVaultHook() {
        for (final var order : orders(List.of(vault, unlocked))) {
            order.forEach(this::add);
            assertEquals(List.of(), wrappers(Economy.class));
            order.forEach(this::remove);
            assertEquals(Set.of(), wrapped());
        }
    }

    @Test
    void reachesVaultUnlockedPermissionsThroughVault() {
        final var legacy = new LegacyUnlockedPermission();
        add(new Service<>(Permission.class, legacy));
        final var vaultPermission = wrappers(net.milkbowl.vault.permission.Permission.class).getFirst();
        assertFalse(vaultPermission.playerHas(null, alice, "ranks.fly"));
        assertTrue(vaultPermission.playerAdd(null, alice, "ranks.fly"));
        assertEquals(Set.of("ranks.fly"), legacy.nodes);
        assertTrue(vaultPermission.playerHas(null, alice, "ranks.fly"));
    }

    private void inAnyOrder(final List<? extends Service<?>> services, final Set<Class<?>> expected) {
        orders(services).forEach(order -> {
            order.forEach(this::add);
            assertEquals(expected, wrapped(), order::toString);
            wrapped().forEach(type -> assertEquals(1, wrappers(type).size(), type::toString));
            order.forEach(this::remove);
            assertEquals(Set.of(), wrapped(), order::toString);
        });
    }

    private static List<List<Service<?>>> orders(final List<? extends Service<?>> services) {
        if (services.isEmpty()) return List.of(List.of());
        final var orders = new ArrayList<List<Service<?>>>();
        for (final var first : services) {
            final var others = services.stream().filter(service -> service != first).toList();
            for (final var rest : orders(others)) {
                final var order = new ArrayList<>(rest);
                order.addFirst(first);
                orders.add(order);
            }
        }
        return orders;
    }

    private Set<Class<?>> wrapped() {
        return server.getServicesManager().getKnownServices().stream()
                .filter(type -> !wrappers(type).isEmpty()).collect(Collectors.toUnmodifiableSet());
    }

    private <T> List<T> wrappers(final Class<T> type) {
        return server.getServicesManager().getRegistrations(type).stream().map(RegisteredServiceProvider::getProvider)
                .filter(Wrapper.class::isInstance).toList();
    }

    private <T> void add(final Service<T> service) {
        server.getServicesManager().register(service.type(), service.provider(), plugin, ServicePriority.Normal);
        listener.onServiceRegister(new ServiceRegisterEvent(registration(service)));
    }

    private <T> void remove(final Service<T> service) {
        final var registration = registration(service);
        server.getServicesManager().unregister(service.type(), service.provider());
        listener.onServiceUnregister(new ServiceUnregisterEvent(registration));
    }

    private <T> RegisteredServiceProvider<T> registration(final Service<T> service) {
        return new RegisteredServiceProvider<>(service.type(), service.provider(), ServicePriority.Normal, plugin);
    }

    private record Service<T>(Class<T> type, T provider) {
    }

    private static class Coins implements EconomyController {
        private final Plugin plugin;

        private Coins(final Plugin plugin) {
            this.plugin = plugin;
        }

        @Override
        public Plugin getPlugin() {
            return plugin;
        }

        @Override
        public String getName() {
            return "Coins";
        }

        @Override
        public Currency getDefaultCurrency() {
            return new Named("coins");
        }

        @Override
        public Set<Currency> getCurrencies() {
            return Set.of(new Named("coins"), new Named("gems"));
        }

        @Override
        public PlayerAccount getAccount(final UUID owner) {
            return Fakes.fake(PlayerAccount.class, "account", Map.of("exists", arguments -> Effect.succeed(false)));
        }
    }

    @DoNotWrap
    private static final class HiddenCoins extends Coins {
        private HiddenCoins(final Plugin plugin) {
            super(plugin);
        }
    }

    private record Named(String name) implements Currency {
        @Override
        public String getName() {
            return name;
        }

        @Override
        public Component format(final BigDecimal amount, final Locale locale) {
            return Component.text(amount + " " + name);
        }
    }
}
