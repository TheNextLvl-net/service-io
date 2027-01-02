package net.thenextlvl.service.economy;

import dev.nonswag.effect.Effect;
import dev.nonswag.effect.EffectException;
import net.kyori.adventure.text.Component;
import net.thenextlvl.service.economy.TransactionResult.Status;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.feature.AccountCreation;
import net.thenextlvl.service.economy.feature.Leaderboard;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccountTest {
    private static final Duration WAIT = Duration.ofSeconds(5);

    // jpm-ignore lint/correctness/SuspiciousInvocationHandlerImplementation: the tests call no method of this plugin
    private final Plugin plugin = (Plugin) Proxy.newProxyInstance(Plugin.class.getClassLoader(),
            new Class<?>[]{Plugin.class}, (proxy, method, args) -> null);
    private final ExampleEconomy economy = new ExampleEconomy(plugin);
    private final PlayerAccount alice = economy.getAccount(UUID.randomUUID());
    private final PlayerAccount bob = economy.getAccount(UUID.randomUUID());

    @Test
    void movesMoneyInTheDefaultCurrency() {
        assertTrue(await(alice.deposit(100)).successful());
        final var result = await(alice.withdraw(29.99));
        assertEquals(Status.SUCCESS, result.status());
        assertBalance("70.01", alice);
        assertEquals(0, result.balance().orElseThrow().compareTo(new BigDecimal("70.01")));
        assertTrue(await(alice.has(new BigDecimal("70.01"))));
        assertFalse(await(alice.has(new BigDecimal("70.02"))));
    }

    @Test
    void doesNothingUntilTheEffectRuns() {
        final var deposit = alice.deposit(100);
        assertBalance("0", alice);
        await(deposit);
        await(deposit);
        assertBalance("200", alice);
    }

    @Test
    void refusesInvalidTransactions() {
        await(alice.deposit(10));
        assertEquals(Status.INSUFFICIENT_FUNDS, await(alice.withdraw(11)).status());
        assertEquals(Status.INVALID_AMOUNT, await(alice.deposit(-1)).status());
        assertEquals(Status.INVALID_AMOUNT, await(alice.withdraw(new BigDecimal("0.001"))).status());
        assertEquals(Status.CURRENCY_NOT_SUPPORTED, await(alice.deposit(BigDecimal.ONE, new Unknown())).status());
        assertEquals(Status.SUCCESS, await(alice.withdraw(0)).status());
        assertBalance("10", alice);
    }

    @Test
    void roundsDoublesToTheCurrency() {
        await(alice.deposit(0.1 + 0.2));
        assertBalance("0.3", alice);
    }

    @Test
    void transfersMoney() {
        await(alice.deposit(100));
        assertTrue(await(alice.transfer(bob, new BigDecimal("40"))).successful());
        assertBalance("60", alice);
        assertBalance("40", bob);
        assertEquals(Status.INSUFFICIENT_FUNDS, await(alice.transfer(bob, new BigDecimal("61"))).status());
        assertBalance("60", alice);
        assertBalance("40", bob);
    }

    @Test
    void refundsWhenTheTargetRefuses() {
        await(alice.deposit(100));
        final var full = new Target(Effect.succeed(
                TransactionResult.refused(Status.LIMIT_REACHED, economy.getDefaultCurrency(), BigDecimal.TEN)
        ));
        assertEquals(Status.LIMIT_REACHED, await(alice.transfer(full, BigDecimal.TEN)).status());
        assertBalance("100", alice);
    }

    @Test
    void refundsWhenTheTargetFails() {
        await(alice.deposit(100));
        final var broken = new Target(Effect.fail(new IllegalStateException("database is gone")));
        assertThrows(EffectException.class, () -> await(alice.transfer(broken, BigDecimal.TEN)));
        assertBalance("100", alice);
    }

    @Test
    void refundsWhenTheTargetIsCancelled() {
        await(alice.deposit(100));
        final var cancelled = new Target(Effect.fromFuture(() -> {
            final var future = new CompletableFuture<TransactionResult>();
            future.cancel(false);
            return future;
        }));
        assertThrows(EffectException.class, () -> await(alice.transfer(cancelled, BigDecimal.TEN)));
        assertBalance("100", alice);
    }

    @Test
    void refusesAmountsThatWouldBecomeZero() {
        await(alice.deposit(10));
        assertEquals(Status.INVALID_AMOUNT, await(alice.withdraw(0.004)).status());
        assertBalance("10", alice);
    }

    @Test
    void transfersToItself() {
        await(alice.deposit(10));
        final var same = economy.getAccount(alice.getOwner());
        assertEquals(alice, same);
        assertEquals(0, await(alice.transfer(same, BigDecimal.TEN)).balance().orElseThrow().compareTo(BigDecimal.TEN));
        assertEquals(Status.INSUFFICIENT_FUNDS, await(alice.transfer(same, new BigDecimal("11"))).status());
        assertBalance("10", alice);
    }

    @Test
    void finishesATransferThatIsInterrupted() throws InterruptedException {
        await(alice.deposit(100));
        final var started = new CountDownLatch(1);
        final var deposited = new CountDownLatch(1);
        final var slow = new Target(Effect.async(() -> {
            started.countDown();
            Thread.sleep(200);
            return TransactionResult.success(economy.getDefaultCurrency(), BigDecimal.TEN, BigDecimal.TEN);
        }).flatMap(result -> bob.deposit(BigDecimal.TEN)).tap(result -> deposited.countDown()));
        final var handle = alice.transfer(slow, BigDecimal.TEN).runAsync();
        assertTrue(started.await(5, TimeUnit.SECONDS));
        handle.cancel();
        assertTrue(deposited.await(5, TimeUnit.SECONDS));
        assertBalance("90", alice);
        assertBalance("10", bob);
    }

    @Test
    void findsOnlySupportedFeatures() {
        assertEquals(Optional.empty(), economy.getFeature(Leaderboard.class));
        assertFalse(economy.hasFeature(AccountCreation.class));
    }

    private static void assertBalance(final String expected, final Account account) {
        assertEquals(0, new BigDecimal(expected).compareTo(await(account.getBalance())));
    }

    private static <T> T await(final Effect<T> effect) {
        return effect.await(WAIT);
    }

    private final class Target extends AbstractAccount {
        private final Effect<TransactionResult> deposit;

        private Target(final Effect<TransactionResult> deposit) {
            super(economy);
            this.deposit = deposit;
        }

        @Override
        public Effect<Boolean> exists() {
            return Effect.succeed(true);
        }

        @Override
        protected Effect<BigDecimal> loadBalance(final Currency currency) {
            return Effect.succeed(BigDecimal.ZERO);
        }

        @Override
        protected Effect<TransactionResult> applyDeposit(final BigDecimal amount, final Currency currency) {
            return deposit;
        }

        @Override
        protected Effect<TransactionResult> applyWithdraw(final BigDecimal amount, final Currency currency) {
            throw new UnsupportedOperationException();
        }

        @Override
        protected Effect<TransactionResult> applyBalance(final BigDecimal balance, final Currency currency) {
            throw new UnsupportedOperationException();
        }
    }

    private record Unknown() implements Currency {
        @Override
        public String getName() {
            return "unknown";
        }

        @Override
        public Component format(final BigDecimal amount, final Locale locale) {
            return Component.empty();
        }
    }
}
