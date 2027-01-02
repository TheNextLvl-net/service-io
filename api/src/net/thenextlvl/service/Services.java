package net.thenextlvl.service;

import org.bukkit.Bukkit;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicePriority;
import org.jetbrains.annotations.Unmodifiable;

import java.util.HashSet;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Finds the services that plugins provide, and installs new ones.
 * <pre>{@code
 * Services.find(EconomyController.class).ifPresent(economy -> ...);
 * Services.install(new CoinsController(plugin), ServicePriority.Normal);
 * }</pre>
 * Providers can be registered and unregistered while the server runs. Look a service up when it is needed instead of
 * keeping it in a field.
 *
 * @since 3.0.0
 */
public final class Services {
    private Services() {
    }

    /**
     * Returns the provider of a service with the highest priority.
     *
     * @param type the type the service is registered as, such as a controller interface
     * @param <T>  the type of the service
     * @return the provider, or empty if no plugin provides the service
     * @since 3.0.0
     */
    public static <T> Optional<T> find(final Class<T> type) {
        return Optional.ofNullable(Bukkit.getServicesManager().load(type));
    }

    /**
     * Returns the provider of a service with the highest priority, for plugins that cannot work without it.
     *
     * @param type the type the service is registered as, such as a controller interface
     * @param <T>  the type of the service
     * @return the provider
     * @throws NoSuchElementException if no plugin provides the service
     * @since 3.0.0
     */
    public static <T> T require(final Class<T> type) {
        return find(type).orElseThrow(() -> new NoSuchElementException("No plugin provides " + type.getSimpleName()));
    }

    /**
     * Returns all providers of a service, for services where several plugins count at the same time, such as protection.
     *
     * @param type the type the service is registered as, such as a controller interface
     * @param <T>  the type of the service
     * @return the providers, the one with the highest priority first
     * @since 3.0.0
     */
    public static <T> @Unmodifiable Stream<T> all(final Class<T> type) {
        return Bukkit.getServicesManager().getRegistrations(type).stream().map(RegisteredServiceProvider::getProvider);
    }

    /**
     * Makes a controller available to other plugins until {@link Controller#getPlugin() its plugin} is disabled.
     * <p>
     * It is registered for every service it implements, which are the interfaces that directly extend
     * {@link Controller}. If several plugins provide the same service, the one with the highest priority is used.
     *
     * @param controller the controller to install
     * @param priority   the priority over other providers of the same service
     * @throws IllegalArgumentException if the controller does not implement any service
     * @since 3.0.0
     */
    public static void install(final Controller controller, final ServicePriority priority) {
        final var types = new HashSet<Class<? extends Controller>>();
        collectServices(controller.getClass(), types);
        if (types.isEmpty())
            throw new IllegalArgumentException(controller.getClass().getName() + " does not implement any service");
        types.forEach(type -> install(type, controller, priority));
    }

    private static <T extends Controller> void install(
            final Class<T> type, final Controller controller, final ServicePriority priority
    ) {
        Bukkit.getServicesManager().register(type, type.cast(controller), controller.getPlugin(), priority);
    }

    private static void collectServices(final Class<?> type, final Set<Class<? extends Controller>> types) {
        for (final var parent : type.getInterfaces()) {
            if (parent == Controller.class && type.isInterface()) types.add(type.asSubclass(Controller.class));
            collectServices(parent, types);
        }
        if (type.getSuperclass() != null) collectServices(type.getSuperclass(), types);
    }
}
