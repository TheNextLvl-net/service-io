package net.thenextlvl.service.economy;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.FeatureHolder;
import net.thenextlvl.service.NativeAccess;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.currency.CurrencyProvider;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * Something that holds money: a player's account or a bank.
 * <p>
 * Everything that can require loading or saving is an {@link Effect}, which does nothing until it is run:
 * <pre>{@code
 * account.withdraw(price).on(PaperEffects.entity(player)).tap(result -> {
 *     if (result.successful()) player.sendMessage("You bought a rank");
 *     else player.sendMessage("You cannot afford that");
 * }).fork();
 * }</pre>
 * {@code on} moves to the thread that owns the player. Money is not returned if what follows fails: if the goods cannot
 * be handed out, {@link #deposit(BigDecimal, Currency) deposit} the price again.
 * <p>
 * Code that is not on the server thread and needs the value right away can wait for it with
 * {@link Effect#await(java.time.Duration)}. {@link #getCachedBalance(Currency)} answers immediately for scoreboards and
 * placeholders.
 *
 * @apiNote Do not check the balance before a withdrawal, another transaction can happen in between. Withdraw and look
 * at the result: a refused transaction is a normal result, not a failure of the effect.
 * <p>
 * If a transaction fails or times out, it is unknown whether the balance changed. Do not simply repeat or refund it.
 * @implSpec Extend {@link AbstractAccount}, which validates amounts and currencies. Accounts may be used from any
 * thread. Methods returning an {@link Effect} only describe the work and must not do any of it when they are called.
 * @since 1.0.0
 */
public interface Account extends FeatureHolder, NativeAccess {
    /**
     * Returns the provider of the currencies this account uses, which is the controller the account came from.
     *
     * @return the currency provider
     * @since 3.0.0
     */
    @Contract(pure = true)
    CurrencyProvider getCurrencyProvider();

    /**
     * Returns whether this account can hold a currency.
     *
     * @param currency the currency
     * @return {@code true} if the currency can be used in transactions of this account
     * @since 3.0.0
     */
    @Contract(pure = true)
    default boolean canHold(final Currency currency) {
        return getCurrencyProvider().getCurrency(currency.getName()).filter(currency::equals).isPresent();
    }

    /**
     * Returns whether this account exists.
     * <p>
     * Economies that create accounts on demand report that every account exists. In economies with an account per
     * currency, one of them is enough.
     *
     * @return a lazy effect that produces {@code true} if the account exists
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> exists();

    /**
     * Returns the balance if it is in memory, without loading anything.
     *
     * @param currency the currency
     * @return the balance, or empty if it would have to be loaded
     * @since 3.0.0
     */
    @Contract(pure = true)
    default Optional<BigDecimal> getCachedBalance(final Currency currency) {
        return Optional.empty();
    }

    /**
     * Returns the balance in the default currency if it is in memory, without loading anything.
     *
     * @return the balance, or empty if it would have to be loaded
     * @since 3.0.0
     */
    @Contract(pure = true)
    default Optional<BigDecimal> getCachedBalance() {
        return getCachedBalance(getCurrencyProvider().getDefaultCurrency());
    }

    /**
     * Returns the balance. Some economies store balances with more digits than the currency has;
     * {@link Currency#round(BigDecimal) round} it before using it as the amount of a transaction.
     *
     * @param currency the currency
     * @return a lazy effect that produces the balance, which is zero if the account does not exist or cannot hold the
     * currency
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<BigDecimal> getBalance(Currency currency);

    /**
     * Returns the balance in the default currency.
     *
     * @return a lazy effect that produces the balance, which is zero if the account does not exist
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<BigDecimal> getBalance() {
        return Effect.defer(() -> getBalance(getCurrencyProvider().getDefaultCurrency()));
    }

    /**
     * Adds money to the account.
     *
     * @param amount   the amount to add, not negative
     * @param currency the currency
     * @return a lazy effect that produces the result. If another plugin changes how much is added, for example with a
     * booster, the result is successful and its balance tells what happened
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<TransactionResult> deposit(BigDecimal amount, Currency currency);

    /**
     * Adds money in the default currency to the account.
     *
     * @param amount the amount to add, not negative
     * @return a lazy effect that produces the result
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<TransactionResult> deposit(final BigDecimal amount) {
        return Effect.defer(() -> deposit(amount, getCurrencyProvider().getDefaultCurrency()));
    }

    /**
     * Adds money in the default currency to the account, {@link Currency#round(BigDecimal) rounded} to what the
     * currency can hold. An amount that is too small for the currency is refused.
     *
     * @param amount the amount to add, not negative
     * @return a lazy effect that produces the result
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<TransactionResult> deposit(final double amount) {
        return Effect.defer(() -> {
            final var currency = getCurrencyProvider().getDefaultCurrency();
            return deposit(Transfers.round(BigDecimal.valueOf(amount), currency), currency);
        });
    }

    /**
     * Takes money from the account. The account keeps its money unless it has enough.
     *
     * @param amount   the amount to take, not negative
     * @param currency the currency
     * @return a lazy effect that produces the result
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<TransactionResult> withdraw(BigDecimal amount, Currency currency);

    /**
     * Takes money in the default currency from the account. The account keeps its money unless it has enough.
     *
     * @param amount the amount to take, not negative
     * @return a lazy effect that produces the result
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<TransactionResult> withdraw(final BigDecimal amount) {
        return Effect.defer(() -> withdraw(amount, getCurrencyProvider().getDefaultCurrency()));
    }

    /**
     * Takes money in the default currency from the account, {@link Currency#round(BigDecimal) rounded} to what the
     * currency can hold. An amount that is too small for the currency is refused, so that nothing is free. The account
     * keeps its money unless it has enough.
     *
     * @param amount the amount to take, not negative
     * @return a lazy effect that produces the result
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<TransactionResult> withdraw(final double amount) {
        return Effect.defer(() -> {
            final var currency = getCurrencyProvider().getDefaultCurrency();
            return withdraw(Transfers.round(BigDecimal.valueOf(amount), currency), currency);
        });
    }

    /**
     * Replaces the balance.
     *
     * @param balance  the new balance
     * @param currency the currency
     * @return a lazy effect that produces the result
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<TransactionResult> setBalance(BigDecimal balance, Currency currency);

    /**
     * Replaces the balance in the default currency.
     *
     * @param balance the new balance
     * @return a lazy effect that produces the result
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<TransactionResult> setBalance(final BigDecimal balance) {
        return Effect.defer(() -> setBalance(balance, getCurrencyProvider().getDefaultCurrency()));
    }

    /**
     * Checks whether the balance is at least the given amount, for example to show whether something is affordable.
     *
     * @param amount   the amount
     * @param currency the currency
     * @return a lazy effect that produces {@code true} if the balance is high enough
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Boolean> has(final BigDecimal amount, final Currency currency) {
        return getBalance(currency).map(balance -> balance.compareTo(amount) >= 0);
    }

    /**
     * Checks whether the balance in the default currency is at least the given amount.
     *
     * @param amount the amount
     * @return a lazy effect that produces {@code true} if the balance is high enough
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Boolean> has(final BigDecimal amount) {
        return Effect.defer(() -> has(amount, getCurrencyProvider().getDefaultCurrency()));
    }

    /**
     * Moves money from this account to another one. The target can belong to another provider, such as a bank, if it
     * can hold the currency.
     * <p>
     * If the target does not accept the money, this account gets it back.
     *
     * @param target   the account that receives the money
     * @param amount   the amount to move, not negative
     * @param currency the currency
     * @return a lazy effect that produces the result with the balance of this account, or the refusal of either account
     * @implSpec The default implementation withdraws, deposits and refunds, and cannot be interrupted in between.
     * {@link AbstractAccount#applyTransfer} is the place for a transfer of the provider.
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<TransactionResult> transfer(final Account target, final BigDecimal amount, final Currency currency) {
        return Transfers.transfer(this, target, amount, currency);
    }

    /**
     * Moves money in the default currency from this account to another one, like
     * {@link #transfer(Account, BigDecimal, Currency)}.
     *
     * @param target the account that receives the money
     * @param amount the amount to move, not negative
     * @return a lazy effect that produces the result with the balance of this account, or the refusal of either account
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<TransactionResult> transfer(final Account target, final BigDecimal amount) {
        return Effect.defer(() -> transfer(target, amount, getCurrencyProvider().getDefaultCurrency()));
    }
}
