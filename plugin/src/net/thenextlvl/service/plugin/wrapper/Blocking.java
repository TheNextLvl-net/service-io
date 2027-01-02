package net.thenextlvl.service.plugin.wrapper;

import dev.nonswag.effect.Effect;
import dev.nonswag.effect.EffectException;
import net.kyori.adventure.text.logger.slf4j.ComponentLogger;
import net.thenextlvl.service.economy.Account;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.currency.Currency;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Bounded waiting for ServiceIO effects inside the synchronous Vault APIs.
 * <p>
 * Every timeout, failure and interruption is logged with the service involved, and the fallback value is returned
 * instead. See {@code docs/adr/0005-synchronous-bridge-resolution.md}.
 */
public final class Blocking {
    /**
     * How long a Vault bridge waits for a ServiceIO effect.
     */
    public static final Duration TIMEOUT = Duration.ofSeconds(3);

    private static final ComponentLogger LOGGER = ComponentLogger.logger("ServiceIO");

    private Blocking() {
    }

    /**
     * Returns a balance. A balance in memory is returned right away: plugins ask for the balance of online players on
     * the server thread all the time, and some economies would load it on another thread.
     *
     * @param account  the account
     * @param currency the currency
     * @param service  the name of the service, for the log
     * @return the balance, or zero if the economy did not answer
     */
    public static BigDecimal balance(final Account account, final Currency currency, final String service) {
        final var cached = await(Effect.of(() -> account.getCachedBalance(currency)), null, service);
        if (cached == null) return BigDecimal.ZERO;
        return cached.orElseGet(() -> await(account.getBalance(currency), BigDecimal.ZERO, service));
    }

    /**
     * Runs an effect and waits for it, at most {@link #TIMEOUT}.
     *
     * @param effect   the effect to run
     * @param fallback the value to return if the effect does not succeed in time
     * @param service  the name of the service the result comes from, used for logging
     * @param <T>      the result type
     * @return the result, or the fallback value
     */
    @Contract("_, !null, _ -> !null")
    public static <T> @Nullable T await(final Effect<T> effect, @Nullable final T fallback, final String service) {
        return await(effect, fallback, service, TIMEOUT, LOGGER::error);
    }

    /**
     * Runs a transaction like {@link #await(Effect, Object, String)}. The Vault caller believes that a transaction
     * without an answer has failed, so it is logged if one succeeds afterwards.
     *
     * @param transaction the transaction to run
     * @param service     the name of the service the result comes from, used for logging
     * @return the result, or {@code null} if there was none in time
     */
    public static @Nullable TransactionResult transact(
            final Effect<TransactionResult> transaction, final String service
    ) {
        final var abandoned = new AtomicBoolean();
        final var result = await(transaction.tap(late -> {
            if (abandoned.get() && late.successful()) LOGGER.error(
                    "A transaction of {} {} in {} was completed after "
                            + "the Vault caller was told that it failed",
                    late.amount().toPlainString(), late.currency().getName(), service
            );
        }), null, service);
        if (result == null) abandoned.set(true);
        return result;
    }

    /**
     * Runs an effect and waits for it, at most {@code timeout}, reporting problems to {@code log}.
     *
     * @param effect   the effect to run
     * @param fallback the value to return if the effect does not succeed in time
     * @param service  the name of the service the result comes from, used for logging
     * @param timeout  how long to wait at most
     * @param log      receives a message and the problem for every timeout, failure and interruption
     * @param <T>      the result type
     * @return the result, or the fallback value
     */
    @Contract("_, !null, _, _, _ -> !null")
    static <T> @Nullable T await(
            final Effect<T> effect, @Nullable final T fallback, final String service,
            final Duration timeout, final Log log
    ) {
        try {
            return effect.await(timeout);
        } catch (final EffectException e) {
            final var reason = e.reason();
            final var message = switch (reason.kind()) {
                case TIMEOUT -> "Timed out after " + timeout.toSeconds() + " seconds waiting for " + service
                        + ", the Vault caller receives a fallback value";
                case INTERRUPTION -> "Interrupted while waiting for " + service
                        + ", the Vault caller receives a fallback value";
                case FAILURE, DEFECT ->
                        service + " failed to answer a Vault request, the Vault caller receives a fallback value";
            };
            log.log(message, reason.error());
            return fallback;
        }
    }

    /**
     * Receives the problems of {@link #await(Effect, Object, String, Duration, Log)}.
     */
    @FunctionalInterface
    interface Log {
        /**
         * Logs a problem.
         *
         * @param message what happened
         * @param error   the problem
         */
        void log(String message, Throwable error);
    }
}
