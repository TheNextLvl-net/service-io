package net.thenextlvl.service.economy;

import dev.nonswag.effect.Effect;
import net.thenextlvl.service.economy.TransactionResult.Status;
import net.thenextlvl.service.economy.currency.Currency;

import java.math.BigDecimal;
import java.time.Duration;

/**
 * What the default methods of {@link Account} share.
 */
final class Transfers {
    private static final int REFUND_ATTEMPTS = 3;
    private static final Duration REFUND_DELAY = Duration.ofMillis(250);

    private Transfers() {
    }

    /**
     * Rounds an amount, but keeps one that would become zero, so that the account refuses it.
     */
    static BigDecimal round(final BigDecimal amount, final Currency currency) {
        final var rounded = currency.round(amount);
        return rounded.signum() == 0 ? amount : rounded;
    }

    static Effect<TransactionResult> transfer(
            final Account source, final Account target, final BigDecimal amount, final Currency currency
    ) {
        return Effect.defer(() -> {
            if (!target.canHold(currency))
                return Effect.succeed(TransactionResult.refused(Status.CURRENCY_NOT_SUPPORTED, currency, amount));
            return source.withdraw(amount, currency).flatMap(withdrawn -> withdrawn.successful()
                    ? deposit(source, target, amount, currency, withdrawn)
                    : Effect.succeed(withdrawn));
        }).uninterruptible();
    }

    private static Effect<TransactionResult> deposit(
            final Account source, final Account target, final BigDecimal amount, final Currency currency,
            final TransactionResult withdrawn
    ) {
        return target.deposit(amount, currency)
                .catchAll(problem -> refund(source, amount, currency, REFUND_ATTEMPTS).andThen(Effect.fail(problem)))
                .flatMap(deposited -> deposited.successful()
                        ? Effect.succeed(withdrawn)
                        : refund(source, amount, currency, REFUND_ATTEMPTS).map(refunded -> new TransactionResult(
                                deposited.status(), currency, amount, refunded.balance(), deposited.message()
                        )));
    }

    /**
     * Gives the money back. Only a refusal is tried again: an effect that failed may have added the money.
     */
    private static Effect<TransactionResult> refund(
            final Account source, final BigDecimal amount, final Currency currency, final int attempts
    ) {
        return source.deposit(amount, currency).flatMap(refunded -> {
            if (refunded.successful()) return Effect.succeed(refunded);
            if (attempts > 1) return Effect.sleep(REFUND_DELAY).andThen(refund(source, amount, currency, attempts - 1));
            return Effect.fail(new IllegalStateException("A transfer was refused by its target and "
                    + amount.toPlainString() + " " + currency.getName() + " could not be refunded: "
                    + refunded.status()));
        });
    }
}
