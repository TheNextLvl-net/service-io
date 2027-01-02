package net.thenextlvl.service.diagnostics;

import net.thenextlvl.diagnostics.Availability;
import net.thenextlvl.diagnostics.Diagnostics;
import net.thenextlvl.diagnostics.Impact;
import net.thenextlvl.diagnostics.Scenario;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.feature.GroupManagement;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServiceScenariosTest {
    private final List<Player> online = new CopyOnWriteArrayList<>();
    private final Players players = new Players(() -> online);

    @Test
    void registersTheScenariosOfAProviderUnderItsSubject() {
        final var diagnostics = Diagnostics.create();
        final var registry = new ServiceScenarios(diagnostics, players, List::of);
        final var economy = fake(EconomyController.class, "Vault");
        assertEquals(Optional.of("economy: Vault"), registry.register(economy, "Vault"));
        assertEquals(Set.of("economy: Vault"), diagnostics.subjects());
        assertEquals(3, diagnostics.scenarios().size());
        assertEquals(Optional.empty(), registry.register(economy, "Vault"));
        assertEquals(3, diagnostics.scenarios().size());
    }

    @Test
    void numbersTheSubjectsOfProvidersWithTheSameName() {
        final var diagnostics = Diagnostics.create();
        final var registry = new ServiceScenarios(diagnostics, players, List::of);
        registry.register(fake(EconomyController.class, "Vault"), "Vault");
        final var second = fake(EconomyController.class, "Vault");
        assertEquals(Optional.of("economy: Vault #2"), registry.register(second, "Vault"));
        assertEquals(Optional.of("economy: Vault #2"), registry.unregister(second));
        assertEquals(Set.of("economy: Vault"), diagnostics.subjects());
    }

    @Test
    void ignoresObjectsThatAreNoProviders() {
        final var diagnostics = Diagnostics.create();
        final var registry = new ServiceScenarios(diagnostics, players, List::of);
        assertEquals(Optional.empty(), registry.register(new Object(), "nothing"));
        assertEquals(Optional.empty(), registry.unregister(new Object()));
        assertTrue(diagnostics.subjects().isEmpty());
    }

    @Test
    void scenariosThatChangeRealPlayersAreMutating() {
        assertImpacts(ServiceScenarios.scenarios(
                "permission: Fake", fake(PermissionController.class, "Fake"), players, List::of
        ), Impact.READ_ONLY, Impact.MUTATING);
        assertImpacts(ServiceScenarios.scenarios(
                "permission: Fake", fake(GroupedPermissions.class, "Fake"), players, List::of
        ), Impact.READ_ONLY, Impact.MUTATING, Impact.READ_ONLY, Impact.SELF_CLEANING, Impact.MUTATING);
    }

    @Test
    void prefersThePlayerWhoStartedTheRun() {
        final var alice = player("Alice");
        final var bob = player("Bob");
        online.addAll(List.of(bob, alice));
        assertEquals(alice, available(players));
        final var release = players.prefer(bob.getUniqueId());
        assertEquals(bob, available(players));
        release.run();
        assertEquals(alice, available(players));
    }

    @Test
    void isUnavailableWithoutOnlinePlayers() {
        final var availability = players.find().await(Duration.ofSeconds(5));
        assertInstanceOf(Availability.Unavailable.class, availability);
    }

    private static @Nullable Player available(final Players players) {
        return assertInstanceOf(Availability.Available.class, players.find().await(Duration.ofSeconds(5)))
                .value() instanceof final Player player
                ? player
                : null;
    }

    private static void assertImpacts(final List<Scenario> scenarios, final Impact... impacts) {
        assertEquals(List.of(impacts), scenarios.stream().map(Scenario::impact).toList());
    }

    private static Player player(final String name) {
        final var uuid = UUID.randomUUID();
        return (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "getUniqueId" -> uuid;
                    case "getName", "toString" -> name;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == arguments[0];
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    private static <T> T fake(final Class<T> type, final String name) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "getName", "toString" -> name;
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "equals" -> proxy == arguments[0];
                    default -> {
                        if (method.isDefault()) yield InvocationHandler.invokeDefault(proxy, method, arguments);
                        throw new UnsupportedOperationException(method.getName());
                    }
                }));
    }

    private interface GroupedPermissions extends PermissionController, GroupManagement {
    }
}
