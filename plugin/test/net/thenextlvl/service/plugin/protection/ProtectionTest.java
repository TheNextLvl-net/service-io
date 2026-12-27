package net.thenextlvl.service.plugin.protection;

import net.thenextlvl.service.plugin.Fakes;
import net.thenextlvl.service.protection.Protection;
import net.thenextlvl.service.protection.ProtectionController;
import net.thenextlvl.service.protection.feature.Movement;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProtectionTest {
    private final Server server = Fakes.server(List.of());
    private final Location location = new Location(Fakes.world("world"), 0, 0, 0);

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        setServer(server);
    }

    @AfterEach
    void tearDown() throws ReflectiveOperationException {
        setServer(null);
    }

    /**
     * {@link Bukkit#setServer(Server)} works only once and needs a real server.
     */
    private static void setServer(final @Nullable Server server) throws ReflectiveOperationException {
        final var field = Bukkit.class.getDeclaredField("server");
        field.setAccessible(true);
        field.set(null, server);
    }

    @Test
    void allowsEverythingWithoutPlugins() {
        assertTrue(Protection.canDestroy(null, location));
        assertTrue(Protection.canEnter(null, location));
    }

    @Test
    void forbidsWhatOnePluginForbids() {
        register(new Fixed(true), ServicePriority.Highest);
        assertTrue(Protection.canDestroy(null, location));
        register(new Fixed(false), ServicePriority.Lowest);
        assertFalse(Protection.canDestroy(null, location));
        assertFalse(Protection.canEdit(null, location));
        assertFalse(Protection.canTrample(null, location));
    }

    @Test
    void onlyAsksPluginsThatKnowAboutMovement() {
        register(new Fixed(false), ServicePriority.Highest);
        assertTrue(Protection.canEnter(null, location));
        register(new Border(), ServicePriority.Lowest);
        assertFalse(Protection.canEnter(null, location));
        assertTrue(Protection.canLeave(null, location));
    }

    private void register(final ProtectionController controller, final ServicePriority priority) {
        server.getServicesManager().register(ProtectionController.class, controller, controller.getPlugin(), priority);
    }

    private static class Fixed implements ProtectionController {
        private final boolean allowed;

        private Fixed(final boolean allowed) {
            this.allowed = allowed;
        }

        @Override
        public Plugin getPlugin() {
            return Fakes.plugin(getName(), Fakes.server(List.of()));
        }

        @Override
        public String getName() {
            return "Fixed";
        }

        @Override
        public boolean canPlace(final @Nullable Entity entity, final Location location) {
            return allowed;
        }

        @Override
        public boolean canDestroy(final @Nullable Entity entity, final Location location) {
            return allowed;
        }

        @Override
        public boolean canInteract(final @Nullable Entity entity, final Location location) {
            return allowed;
        }

        @Override
        public boolean canInteract(final @Nullable Entity entity, final Entity interacted) {
            return allowed;
        }

        @Override
        public boolean canInteractPhysical(final @Nullable Entity entity, final Location location) {
            return allowed;
        }

        @Override
        public boolean canAttack(final Entity attacker, final Entity victim) {
            return allowed;
        }
    }

    private static final class Border extends Fixed implements Movement {
        private Border() {
            super(true);
        }

        @Override
        public boolean canEnter(final @Nullable Entity entity, final Location location) {
            return false;
        }

        @Override
        public boolean canLeave(final @Nullable Entity entity, final Location location) {
            return true;
        }
    }
}
