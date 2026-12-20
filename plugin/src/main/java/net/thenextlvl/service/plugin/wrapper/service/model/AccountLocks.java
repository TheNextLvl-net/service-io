package net.thenextlvl.service.plugin.wrapper.service.model;

import java.util.Arrays;

/**
 * Striped locks shared by all wrapper instances of the same underlying account.
 * <p>
 * Account lookups create fresh wrapper objects, so synchronizing on the wrapper itself
 * does not make read-modify-write operations like {@code setBalance} atomic.
 * This only serializes operations that go through ServiceIO;
 * plugins talking to the economy provider directly are not covered.
 */
final class AccountLocks {
    private static final Object[] LOCKS = new Object[256];

    static {
        Arrays.setAll(LOCKS, i -> new Object());
    }

    private AccountLocks() {
    }

    static Object of(final Object economy, final Object... key) {
        final var hash = 31 * System.identityHashCode(economy) + Arrays.hashCode(key);
        return LOCKS[Math.floorMod(hash, LOCKS.length)];
    }
}
