package net.thenextlvl.service;

import org.bukkit.Bukkit;

import java.util.NoSuchElementException;
import java.util.Optional;

/**
 * Finds the services that plugins provide.
 * <pre>{@code
 * Services.find(EconomyController.class).ifPresent(economy -> ...);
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
     * @param type the controller interface of the service
     * @param <T>  the type of the controller
     * @return the provider, or empty if no plugin provides the service
     * @since 3.0.0
     */
    public static <T extends Controller> Optional<T> find(final Class<T> type) {
        return Optional.ofNullable(Bukkit.getServicesManager().load(type));
    }

    /**
     * Returns the provider of a service with the highest priority, for plugins that cannot work without it.
     *
     * @param type the controller interface of the service
     * @param <T>  the type of the controller
     * @return the provider
     * @throws NoSuchElementException if no plugin provides the service
     * @since 3.0.0
     */
    public static <T extends Controller> T require(final Class<T> type) {
        return find(type).orElseThrow(() -> new NoSuchElementException("No plugin provides " + type.getSimpleName()));
    }
}
