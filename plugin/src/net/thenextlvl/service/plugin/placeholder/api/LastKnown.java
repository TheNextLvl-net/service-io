package net.thenextlvl.service.plugin.placeholder.api;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import net.thenextlvl.effect.Effect;

import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Remembers what effects produced, for callers that cannot wait.
 * <p>
 * A request starts the effect, unless it is still running or was started within the interval, and returns what is known
 * right after. An effect that needs no other thread is finished by then.
 *
 * @param <K> identifies an effect
 * @param <V> the type of the values
 */
public final class LastKnown<K, V> {
    private final Cache<K, V> values = CacheBuilder.newBuilder().expireAfterAccess(Duration.ofMinutes(10)).build();
    private final Set<K> loading = ConcurrentHashMap.newKeySet();

    private final Cache<K, Boolean> recent;

    /**
     * @param interval how long a value is used before it is loaded again
     */
    public LastKnown(final Duration interval) {
        this.recent = CacheBuilder.newBuilder().expireAfterWrite(interval).build();
    }

    public Optional<V> get(final K key, final Effect<? extends V> effect) {
        if (recent.getIfPresent(key) == null && loading.add(key))
            effect.tap(value -> values.put(key, value)).timeout(Duration.ofSeconds(30))
                    .ensuring(() -> {
                        recent.put(key, true);
                        loading.remove(key);
                    }).fork();
        return Optional.ofNullable(values.getIfPresent(key));
    }
}
