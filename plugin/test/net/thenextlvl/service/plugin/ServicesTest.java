package net.thenextlvl.service.plugin;

import net.thenextlvl.service.Controller;
import net.thenextlvl.service.Services;
import org.bukkit.Server;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServicesTest {
    private final Server server = Fakes.server(List.of());
    private final Plugin plugin = Fakes.plugin("Provider", server);

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        Fakes.setServer(server);
    }

    @AfterEach
    void tearDown() throws ReflectiveOperationException {
        Fakes.setServer(null);
    }

    @Test
    void installsEveryServiceOnce() {
        final var both = new Both(plugin);
        Services.install(both, ServicePriority.High);
        assertSame(both, Services.require(First.class));
        assertSame(both, Services.require(Second.class));
        final var registrations = server.getServicesManager().getRegistrations(First.class);
        assertEquals(1, registrations.size());
        final var registration = registrations.iterator().next();
        assertSame(plugin, registration.getPlugin());
        assertEquals(ServicePriority.High, registration.getPriority());
        assertTrue(server.getServicesManager().getRegistrations(Extended.class).isEmpty());
    }

    @Test
    void prefersTheHighestPriority() {
        final var preferred = new Both(plugin);
        Services.install(preferred, ServicePriority.Normal);
        Services.install(new Both(plugin), ServicePriority.Low);
        assertSame(preferred, Services.require(First.class));
    }

    @Test
    void returnsAllProvidersByPriority() {
        assertEquals(List.of(), Services.all(First.class).toList());
        final var low = new Both(plugin);
        final var high = new Both(plugin);
        Services.install(low, ServicePriority.Low);
        Services.install(high, ServicePriority.High);
        assertEquals(List.of(high, low), Services.all(First.class).toList());
    }

    @Test
    void refusesControllersWithoutService() {
        assertThrows(IllegalArgumentException.class, () -> Services.install(new Base(plugin), ServicePriority.Normal));
    }

    private interface First extends Controller {
    }

    private interface Extended extends First {
    }

    private interface Second extends Controller {
    }

    private static class Base implements Controller {
        private final Plugin plugin;

        private Base(final Plugin plugin) {
            this.plugin = plugin;
        }

        @Override
        public Plugin getPlugin() {
            return plugin;
        }

        @Override
        public String getName() {
            return "Test";
        }
    }

    private static class Parent extends Base implements Extended {
        private Parent(final Plugin plugin) {
            super(plugin);
        }
    }

    private static final class Both extends Parent implements First, Second {
        private Both(final Plugin plugin) {
            super(plugin);
        }
    }
}
