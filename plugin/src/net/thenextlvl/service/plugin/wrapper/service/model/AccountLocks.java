package net.thenextlvl.service.plugin.wrapper.service.model;

import net.kyori.adventure.text.logger.slf4j.ComponentLogger;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.currency.Currency;

import java.math.BigDecimal;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/**
 * One lock per underlying account, shared by every wrapper instance of that account.
 * <p>
 * Locks are created on first use and discarded once no thread holds or waits for them.
 * Waiting is bounded, a timeout fails the transaction instead of stalling the caller.
 * This only serializes operations that go through ServiceIO, see {@code docs/adr/0003-account-locking.md}.
 */
final class AccountLocks {
    private static final long TIMEOUT_MILLIS = 1000;

    private static final ComponentLogger LOGGER = ComponentLogger.logger("ServiceIO");
    private static final ConcurrentHashMap<Key, Entry> LOCKS = new ConcurrentHashMap<>();

    private AccountLocks() {
    }

    /**
     * Runs a balance operation while holding the lock of the given account.
     *
     * @param economy  the wrapped economy, compared by identity
     * @param account  the account identifier within that economy
     * @param currency the currency of the transaction, used for the failure result
     * @param amount   the amount of the transaction, used for the failure result
     * @param action   the operation to run
     * @return the result of the operation, or a failure if the lock could not be acquired in time
     */
    static TransactionResult withLock(
            final Object economy, final Object account,
            final Currency currency, final BigDecimal amount,
            final Supplier<TransactionResult> action
    ) {
        final var key = new Key(economy, account);
        final var entry = LOCKS.compute(key, (ignored, existing) -> {
            final var value = existing != null ? existing : new Entry();
            value.users++;
            return value;
        });
        try {
            if (!entry.lock.tryLock(TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)) {
                LOGGER.warn("Timed out after {}ms waiting for the balance lock of account {}, transaction rejected",
                        TIMEOUT_MILLIS, account);
                return TransactionResult.refused(TransactionResult.Status.FAILURE, currency, amount)
                        .withMessage("The account is busy");
            }
            try {
                return action.get();
            } finally {
                entry.lock.unlock();
            }
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            LOGGER.warn("Interrupted while waiting for the balance lock of account {}, transaction rejected", account);
            return TransactionResult.refused(TransactionResult.Status.FAILURE, currency, amount)
                    .withMessage("The account is busy");
        } finally {
            LOCKS.computeIfPresent(key, (ignored, existing) -> --existing.users == 0 ? null : existing);
        }
    }

    private record Key(Object economy, Object account) {
        @Override
        public boolean equals(final Object other) {
            return other instanceof Key(final var otherEconomy, final var otherAccount)
                    && economy == otherEconomy && account.equals(otherAccount);
        }

        @Override
        public int hashCode() {
            return 31 * System.identityHashCode(economy) + account.hashCode();
        }
    }

    private static final class Entry {
        private final ReentrantLock lock = new ReentrantLock();
        private int users;
    }
}
