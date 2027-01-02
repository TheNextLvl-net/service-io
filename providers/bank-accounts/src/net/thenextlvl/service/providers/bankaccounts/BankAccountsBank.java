package net.thenextlvl.service.providers.bankaccounts;

import dev.nonswag.effect.Effect;
import net.thenextlvl.service.economy.AbstractAccount;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.TransactionResult.Status;
import net.thenextlvl.service.economy.bank.Bank;
import net.thenextlvl.service.economy.currency.Currency;
import org.jspecify.annotations.NullMarked;
import pro.cloudnode.smp.bankaccounts.Account;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/**
 * An account of BankAccounts. Accounts with infinite money, such as the one of the server, report the highest possible
 * balance, which transactions do not change.
 */
@NullMarked
final class BankAccountsBank extends AbstractAccount implements Bank {
    private final BankAccountsController controller;
    private final Account account;

    BankAccountsBank(final BankAccountsController controller, final Account account) {
        super(controller);
        this.controller = controller;
        this.account = account;
    }

    @Override
    public String getId() {
        return account.id;
    }

    @Override
    public String getName() {
        return account.name();
    }

    @Override
    public Optional<UUID> getOwner() {
        return Optional.of(account.owner.getUniqueId());
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(account) ? Optional.of(type.cast(account)) : Optional.empty();
    }

    @Override
    public Effect<Boolean> exists() {
        return Effect.async(() -> controller.findAccount(getId()).isPresent());
    }

    @Override
    protected Effect<BigDecimal> loadBalance(final Currency currency) {
        return Effect.async(
                () -> controller.findAccount(getId()).map(BankAccountsBank::balance).orElse(BigDecimal.ZERO)
        );
    }

    @Override
    protected Effect<TransactionResult> applyDeposit(final BigDecimal amount, final Currency currency) {
        return change(amount, currency, current -> {
            if (current.frozen) return TransactionResult.refused(Status.DENIED, currency, amount);
            return add(current, amount, amount, currency);
        });
    }

    @Override
    protected Effect<TransactionResult> applyWithdraw(final BigDecimal amount, final Currency currency) {
        return change(amount, currency, current -> {
            if (current.frozen) return TransactionResult.refused(Status.DENIED, currency, amount);
            if (!current.hasFunds(amount))
                return TransactionResult.refused(Status.INSUFFICIENT_FUNDS, currency, amount);
            return add(current, amount.negate(), amount, currency);
        });
    }

    /**
     * Also works for frozen accounts, like the command of BankAccounts.
     */
    @Override
    protected Effect<TransactionResult> applyBalance(final BigDecimal balance, final Currency currency) {
        return change(balance, currency, current -> {
            if (exceedsLimit(balance)) return TransactionResult.refused(Status.LIMIT_REACHED, currency, balance);
            current.balance = balance;
            current.update();
            return verified(balance, balance, currency);
        });
    }

    private Effect<TransactionResult> change(
            final BigDecimal amount, final Currency currency, final Function<Account, TransactionResult> action
    ) {
        return controller.locked(getId(), () -> controller.findAccount(getId()).map(action)
                .orElseGet(() -> TransactionResult.refused(Status.ACCOUNT_NOT_FOUND, currency, amount)));
    }

    private TransactionResult add(
            final Account current, final BigDecimal difference, final BigDecimal amount, final Currency currency
    ) {
        if (current.balance == null) return TransactionResult.success(currency, amount, balance(current));
        final var expected = current.balance.add(difference);
        if (difference.signum() > 0 && exceedsLimit(expected))
            return TransactionResult.refused(Status.LIMIT_REACHED, currency, amount);
        current.updateBalance(difference);
        return verified(expected, amount, currency);
    }

    /**
     * BankAccounts only logs that a balance could not be saved, so it has to be loaded again to find out.
     */
    private TransactionResult verified(final BigDecimal expected, final BigDecimal amount, final Currency currency) {
        final var balance = controller.findAccount(getId()).map(saved -> saved.balance).orElse(null);
        if (balance == null || rounded(balance).compareTo(rounded(expected)) != 0)
            throw new IllegalStateException("The balance of the account " + getId() + " should be "
                    + expected.toPlainString() + " but is " + (balance != null ? balance.toPlainString() : "unknown"));
        return TransactionResult.success(currency, amount, balance);
    }

    private static BigDecimal rounded(final BigDecimal balance) {
        return balance.setScale(2, RoundingMode.HALF_UP);
    }

    private static boolean exceedsLimit(final BigDecimal balance) {
        return balance.abs().compareTo(BankAccountsCurrency.MAX_BALANCE) > 0;
    }

    private static BigDecimal balance(final Account account) {
        return account.balance != null ? account.balance : BankAccountsCurrency.MAX_BALANCE;
    }
}
