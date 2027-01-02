package net.thenextlvl.service.plugin.wrapper.service.model;

import dev.nonswag.effect.Context;
import dev.nonswag.effect.Effect;
import dev.nonswag.effect.EffectRuntime;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.currency.Currency;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccountLocksTest {
    private static final Currency CURRENCY = (Currency) Proxy.newProxyInstance(Currency.class.getClassLoader(),
            new Class<?>[]{Currency.class}, (proxy, method, arguments) -> switch (method.getName()) {
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == arguments[0];
                case "toString" -> "currency";
                default -> null;
            });

    private final Object economy = new Object();
    private ExecutorService firstExecutor;
    private ExecutorService secondExecutor;
    private Context first;
    private Context second;
    private EffectRuntime runtime;

    @BeforeEach
    void installRuntime() {
        firstExecutor = Executors.newSingleThreadExecutor(runnable -> new Thread(runnable, "first"));
        secondExecutor = Executors.newSingleThreadExecutor(runnable -> new Thread(runnable, "second"));
        first = Context.of("first", firstExecutor, () -> Thread.currentThread().getName().equals("first"));
        second = Context.of("second", secondExecutor, () -> Thread.currentThread().getName().equals("second"));
        runtime = EffectRuntime.builder().reporter(cause -> {
        }).build().install();
    }

    @AfterEach
    void closeRuntime() throws InterruptedException {
        runtime.close();
        firstExecutor.shutdownNow();
        secondExecutor.shutdownNow();
        firstExecutor.awaitTermination(5, TimeUnit.SECONDS);
        secondExecutor.awaitTermination(5, TimeUnit.SECONDS);
    }

    private TransactionResult success() {
        return TransactionResult.success(CURRENCY, BigDecimal.ONE, BigDecimal.ONE);
    }

    @Test
    void serializesTransactionsOnTheSameAccountAcrossContexts() {
        final var inside = new AtomicInteger();
        final var overlaps = new AtomicInteger();
        final Effect<TransactionResult> transaction = Effect.of(() -> AccountLocks.withLock(economy, "account",
                CURRENCY, BigDecimal.ONE, () -> {
                    if (inside.incrementAndGet() > 1) overlaps.incrementAndGet();
                    try {
                        Thread.sleep(5);
                    } catch (final InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    inside.decrementAndGet();
                    return success();
                }));
        final var results = Effect.all(
                transaction.on(first), transaction.on(second),
                transaction.on(first), transaction.on(second),
                transaction.on(first), transaction.on(second)
        ).await(Duration.ofSeconds(10));
        assertEquals(0, overlaps.get());
        results.forEach(result -> assertEquals(TransactionResult.Status.SUCCESS, result.status()));
    }

    @Test
    void rejectsATransactionThatWaitsLongerThanOneSecond() throws InterruptedException {
        final var held = new CountDownLatch(1);
        final var release = new CountDownLatch(1);
        Effect.on(first, () -> AccountLocks.withLock(economy, "account", CURRENCY, BigDecimal.ONE, () -> {
            held.countDown();
            try {
                release.await(10, TimeUnit.SECONDS);
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return success();
        })).fork();
        assertTrue(held.await(5, TimeUnit.SECONDS));
        try {
            final var started = System.nanoTime();
            final var rejected = Effect.on(second,
                            () -> AccountLocks.withLock(economy, "account", CURRENCY, BigDecimal.TEN, this::success))
                    .await(Duration.ofSeconds(10));
            final var waited = Duration.ofNanos(System.nanoTime() - started);
            assertEquals(TransactionResult.Status.FAILURE, rejected.status());
            assertEquals(BigDecimal.TEN, rejected.amount());
            assertTrue(waited.compareTo(Duration.ofMillis(900)) >= 0, "waited " + waited);
        } finally {
            release.countDown();
        }
    }

    @Test
    void doesNotSerializeDifferentAccounts() throws InterruptedException {
        final var held = new CountDownLatch(1);
        final var release = new CountDownLatch(1);
        Effect.on(first, () -> AccountLocks.withLock(economy, "account", CURRENCY, BigDecimal.ONE, () -> {
            held.countDown();
            try {
                release.await(10, TimeUnit.SECONDS);
            } catch (final InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return success();
        })).fork();
        assertTrue(held.await(5, TimeUnit.SECONDS));
        try {
            final var other = Effect.on(second,
                            () -> AccountLocks.withLock(economy, "other", CURRENCY, BigDecimal.ONE, this::success))
                    .await(Duration.ofMillis(500));
            assertEquals(TransactionResult.Status.SUCCESS, other.status());
        } finally {
            release.countDown();
        }
    }
}
