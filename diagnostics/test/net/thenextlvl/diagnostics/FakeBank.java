package net.thenextlvl.diagnostics;

import net.thenextlvl.effect.Effect;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

/**
 * An in-memory economy-like service for the tests, with switches to make it misbehave.
 */
final class FakeBank {
    final Map<UUID, BigDecimal> accounts = new ConcurrentHashMap<>();
    volatile boolean refuseDeletion;
    volatile boolean hangOnDeposit;
    volatile boolean failDeposit;

    Effect<Optional<BigDecimal>> balance(final UUID id) {
        return Effect.async(() -> Optional.ofNullable(accounts.get(id)));
    }

    Effect<UUID> create(final UUID id) {
        return Effect.async(() -> {
            if (accounts.putIfAbsent(id, BigDecimal.ZERO) != null) throw new IllegalStateException("account exists");
            return id;
        });
    }

    Effect<BigDecimal> deposit(final UUID id, final BigDecimal amount) {
        if (hangOnDeposit) return Effect.fromFuture(CompletableFuture::new);
        return Effect.async(() -> {
            if (failDeposit) throw new Exception("the bank is closed");
            return accounts.merge(id, amount, BigDecimal::add);
        });
    }

    Effect<Boolean> delete(final UUID id) {
        return Effect.async(() -> !refuseDeletion && accounts.remove(id) != null);
    }
}
