package net.thenextlvl.service.providers.essentials;

import com.earth2me.essentials.User;
import com.earth2me.essentials.api.Economy;
import com.earth2me.essentials.api.NoLoanPermittedException;
import com.earth2me.essentials.api.UserDoesNotExistException;
import com.earth2me.essentials.economy.EconomyLayers;
import dev.nonswag.effect.Effect;
import net.ess3.api.IEssentials;
import net.ess3.api.MaxMoneyException;
import net.thenextlvl.service.economy.AbstractAccount;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.TransactionResult.Status;
import net.thenextlvl.service.economy.currency.Currency;
import org.jspecify.annotations.NullMarked;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;

/**
 * An account of Essentials.
 * <p>
 * Balances change on the server thread, where the commands of Essentials change them too, so nothing happens between
 * the check of a balance and its change. The file of an offline player is loaded on a worker before.
 */
@NullMarked
final class EssentialsAccount extends AbstractAccount implements PlayerAccount {
    private final IEssentials essentials;
    private final UUID owner;

    EssentialsAccount(final EssentialsEconomyController controller, final IEssentials essentials, final UUID owner) {
        super(controller);
        this.essentials = essentials;
        this.owner = owner;
    }

    @Override
    public UUID getOwner() {
        return owner;
    }

    @Override
    public Effect<Boolean> exists() {
        return load(() -> essentials.getUser(owner) != null);
    }

    /**
     * Only answers for online players, whose data Essentials keeps in memory, and not if Essentials passes its economy
     * on to another plugin through Vault, which may have to load the balance.
     */
    @Override
    public Optional<BigDecimal> getCachedBalance(final Currency currency) {
        return canHold(currency) ? getCachedUser().map(User::getMoney) : Optional.empty();
    }

    private Optional<User> getCachedUser() {
        return isInMemory() ? Optional.ofNullable(essentials.getUser(owner)) : Optional.empty();
    }

    private boolean isInMemory() {
        return !EconomyLayers.isLayerSelected() && essentials.getServer().getPlayer(owner) != null;
    }

    private <T> Effect<T> load(final Callable<T> callable) {
        return Effect.defer(() -> isInMemory() ? Effect.of(callable) : Effect.async(callable));
    }

    @Override
    protected Effect<BigDecimal> loadBalance(final Currency currency) {
        return load(() -> {
            final var user = essentials.getUser(owner);
            return user != null ? user.getMoney() : BigDecimal.ZERO;
        });
    }

    @Override
    protected Effect<TransactionResult> applyDeposit(final BigDecimal amount, final Currency currency) {
        return transact(Operation.DEPOSIT, amount, currency);
    }

    @Override
    protected Effect<TransactionResult> applyWithdraw(final BigDecimal amount, final Currency currency) {
        return transact(Operation.WITHDRAWAL, amount, currency);
    }

    @Override
    protected Effect<TransactionResult> applyBalance(final BigDecimal balance, final Currency currency) {
        return transact(Operation.REPLACEMENT, balance, currency);
    }

    private Effect<TransactionResult> transact(
            final Operation operation, final BigDecimal amount, final Currency currency
    ) {
        return exists().flatMap(exists -> exists
                ? Effect.sync(() -> perform(operation, amount, currency))
                : Effect.succeed(TransactionResult.refused(Status.ACCOUNT_NOT_FOUND, currency, amount)));
    }

    /**
     * Essentials neither tells that its economy is disabled nor that a listener of its event chose another balance, so
     * the balance is compared afterwards. A transaction that moved less than requested is undone.
     */
    private TransactionResult perform(final Operation operation, final BigDecimal amount, final Currency currency) {
        final var user = essentials.getUser(owner);
        if (user == null) return TransactionResult.refused(Status.ACCOUNT_NOT_FOUND, currency, amount);

        final var settings = essentials.getSettings();
        if (settings.isEcoDisabled()) return TransactionResult.refused(Status.DENIED, currency, amount)
                .withMessage("The economy is disabled in the configuration of Essentials");

        final var before = user.getMoney();
        final var expected = operation.expect(before, amount);
        if (operation == Operation.WITHDRAWAL && before.compareTo(amount) < 0)
            return TransactionResult.refused(Status.INSUFFICIENT_FUNDS, currency, amount).withBalance(before);
        if (expected.compareTo(settings.getMaxMoney()) > 0)
            return TransactionResult.refused(Status.LIMIT_REACHED, currency, amount).withBalance(before);

        try {
            operation.perform(owner, amount);
        } catch (final UserDoesNotExistException e) {
            return TransactionResult.refused(Status.ACCOUNT_NOT_FOUND, currency, amount);
        } catch (final NoLoanPermittedException e) {
            final var status = expected.compareTo(settings.getMinMoney()) < 0 ? Status.LIMIT_REACHED : Status.DENIED;
            return TransactionResult.refused(status, currency, amount).withBalance(before)
                    .withMessage("The player is not permitted to have this balance");
        } catch (final MaxMoneyException e) {
            restore(before);
            return TransactionResult.refused(Status.LIMIT_REACHED, currency, amount).withBalance(before);
        }

        final var after = getMoney();
        if (operation.shortfall(expected, after).compareTo(tolerance(before, expected)) <= 0)
            return TransactionResult.success(currency, amount, after);
        restore(before);
        return TransactionResult.refused(Status.DENIED, currency, amount).withBalance(before)
                .withMessage("Another plugin changed the transaction");
    }

    private BigDecimal getMoney() {
        final var user = essentials.getUser(owner);
        if (user == null)
            throw new IllegalStateException("The Essentials user " + owner + " vanished during a transaction");
        return user.getMoney();
    }

    private void restore(final BigDecimal balance) {
        final var tolerance = tolerance(balance, balance);
        if (isEqual(getMoney(), balance, tolerance)) return;
        try {
            Economy.setMoney(owner, balance);
        } catch (final UserDoesNotExistException | NoLoanPermittedException | MaxMoneyException e) {
            throw new IllegalStateException(describeFailedRestore(balance), e);
        }
        if (!isEqual(getMoney(), balance, tolerance)) throw new IllegalStateException(describeFailedRestore(balance));
    }

    private String describeFailedRestore(final BigDecimal balance) {
        return "Another plugin changed a transaction of " + owner + " and the balance could not be set back to "
                + balance.toPlainString();
    }

    private static boolean isEqual(final BigDecimal first, final BigDecimal second, final BigDecimal tolerance) {
        return first.subtract(second).abs().compareTo(tolerance) <= 0;
    }

    /**
     * Essentials calculates exactly, but the balance is a {@code double} if it passes its economy on through Vault.
     */
    private static BigDecimal tolerance(final BigDecimal before, final BigDecimal expected) {
        if (!EconomyLayers.isLayerSelected()) return BigDecimal.ZERO;
        return before.abs().max(expected.abs()).max(BigDecimal.ONE).scaleByPowerOfTen(-14);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isAssignableFrom(User.class) ? getCachedUser().map(type::cast) : Optional.empty();
    }
}
