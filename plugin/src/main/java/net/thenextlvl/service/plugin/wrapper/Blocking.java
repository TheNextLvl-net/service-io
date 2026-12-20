package net.thenextlvl.service.plugin.wrapper;

import net.kyori.adventure.text.logger.slf4j.ComponentLogger;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Bounded waiting for asynchronous ServiceIO results inside the synchronous Vault APIs.
 * <p>
 * Every timeout, failure and interruption is logged, and the default value is returned instead.
 * See {@code docs/adr/0007-synchronous-bridge-resolution.md}.
 */
public final class Blocking {
    public static final long TIMEOUT_SECONDS = 5;

    private static final ComponentLogger LOGGER = ComponentLogger.logger("ServiceIO");

    private Blocking() {
    }

    /**
     * Waits for a future, at most {@value #TIMEOUT_SECONDS} seconds.
     *
     * @param future       the future to wait for
     * @param defaultValue the value to return if the future does not complete successfully in time
     * @param provider     the name of the service the result comes from, used for logging
     * @param <T>          the result type
     * @return the result, or the default value
     */
    @Contract("_, !null, _ -> !null")
    public static <T> @Nullable T await(final CompletableFuture<T> future, @Nullable final T defaultValue, final String provider) {
        try {
            return future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (final TimeoutException e) {
            LOGGER.error("Timed out after {} seconds waiting for {}, the Vault caller receives a fallback value",
                    TIMEOUT_SECONDS, provider, e);
        } catch (final ExecutionException e) {
            LOGGER.error("{} failed to answer a Vault request, the Vault caller receives a fallback value",
                    provider, e.getCause());
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            LOGGER.error("Interrupted while waiting for {}, the Vault caller receives a fallback value", provider, e);
        }
        return defaultValue;
    }
}
