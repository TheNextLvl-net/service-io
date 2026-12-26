package net.thenextlvl.service;

import org.jetbrains.annotations.Contract;

import java.util.Optional;

/**
 * Something that may support optional {@link Feature features}.
 * <pre>{@code
 * economy.getFeature(Leaderboard.class).ifPresent(leaderboard -> ...);
 * }</pre>
 *
 * @since 3.0.0
 */
public interface FeatureHolder {
    /**
     * Returns a feature if it is supported.
     * <p>
     * By default, a feature is supported when this object implements it. Override this method if support depends on
     * the configuration of the provider.
     *
     * @param type the interface of the feature
     * @param <T>  the type of the feature
     * @return the feature, or empty if it is not supported
     * @since 3.0.0
     */
    @Contract(pure = true)
    default <T extends Feature> Optional<T> getFeature(final Class<T> type) {
        return type.isInstance(this) ? Optional.of(type.cast(this)) : Optional.empty();
    }

    /**
     * Checks whether a feature is supported.
     *
     * @param type the interface of the feature
     * @return {@code true} if {@link #getFeature(Class)} returns the feature
     * @since 3.0.0
     */
    @Contract(pure = true)
    default boolean hasFeature(final Class<? extends Feature> type) {
        return getFeature(type).isPresent();
    }
}
