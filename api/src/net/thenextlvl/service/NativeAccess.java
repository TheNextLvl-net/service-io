package net.thenextlvl.service;

import org.jetbrains.annotations.Contract;

import java.util.Optional;

/**
 * Something that may be backed by an object of the providing plugin's own API.
 * <p>
 * ServiceIO only standardizes what many plugins have in common. For everything else, use the plugin's own API through
 * the object returned by {@link #unwrap(Class)}.
 *
 * @since 3.0.0
 */
public interface NativeAccess {
    /**
     * Returns the backing object of the providing plugin.
     *
     * @param type the class of the object in the plugin's own API
     * @param <T>  the type of the object
     * @return the object, or empty if this is not backed by an object of that type
     * @since 3.0.0
     */
    @Contract(pure = true)
    default <T> Optional<T> unwrap(final Class<T> type) {
        return Optional.empty();
    }
}
