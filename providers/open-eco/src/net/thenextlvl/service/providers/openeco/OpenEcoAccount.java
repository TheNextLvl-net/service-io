package net.thenextlvl.service.providers.openeco;

import dev.alexisbinh.openeco.api.BalanceChangeResult;
import dev.alexisbinh.openeco.api.OpenEcoApi;
import dev.nonswag.effect.Effect;
import net.thenextlvl.service.economy.AbstractAccount;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.TransactionResult.Status;
import net.thenextlvl.service.economy.currency.Currency;
import org.jspecify.annotations.NullMarked;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;
import java.util.UUID;

@NullMarked
final class OpenEcoAccount extends AbstractAccount implements PlayerAccount {
    private final OpenEcoEconomyController controller;
    private final UUID owner;

    OpenEcoAccount(final OpenEcoEconomyController controller, final UUID owner) {
        super(controller);
        this.controller = controller;
        this.owner = owner;
    }

    @Override
    public UUID getOwner() {
        return owner;
    }

    @Override
    public Effect<Boolean> exists() {
        return Effect.async(() -> controller.api().hasAccount(owner));
    }

    /**
     * OpenEco cannot tell whether an account is in memory and would load it. Only the accounts of online players are
     * always there.
     */
    @Override
    public Optional<BigDecimal> getCachedBalance(final Currency currency) {
        if (controller.getPlugin().getServer().getPlayer(owner) == null) return Optional.empty();
        return controller.findApi()
                .filter(api -> canHold(currency) && api.hasAccount(owner))
                .map(api -> api.getBalance(owner, currency.getName()));
    }

    @Override
    protected Effect<BigDecimal> loadBalance(final Currency currency) {
        return Effect.async(() -> controller.api().getBalance(owner, currency.getName()));
    }

    @Override
    protected Effect<TransactionResult> applyDeposit(final BigDecimal amount, final Currency currency) {
        return transact(amount, currency, OpenEcoApi::deposit);
    }

    @Override
    protected Effect<TransactionResult> applyWithdraw(final BigDecimal amount, final Currency currency) {
        return transact(amount, currency, OpenEcoApi::withdraw);
    }

    @Override
    protected Effect<TransactionResult> applyBalance(final BigDecimal balance, final Currency currency) {
        return transact(balance, currency, OpenEcoApi::setBalance);
    }

    private Effect<TransactionResult> transact(
            final BigDecimal amount, final Currency currency, final Operation operation
    ) {
        return Effect.async(() -> controller.api().hasAccount(owner)).flatMap(exists -> exists
                ? Effect.sync(() -> apply(amount, currency, operation))
                : Effect.succeed(TransactionResult.refused(Status.ACCOUNT_NOT_FOUND, currency, amount)));
    }

    private TransactionResult apply(final BigDecimal amount, final Currency currency, final Operation operation) {
        final var api = controller.api();
        if (!OpenEcoCurrency.isPersistable(api, amount))
            return TransactionResult.refused(Status.INVALID_AMOUNT, currency, amount);

        final var scaled = amount.setScale(Math.max(0, amount.stripTrailingZeros().scale()), RoundingMode.UNNECESSARY);
        final var result = operation.apply(api, owner, currency.getName(), scaled);
        if (result.isSuccess()) return TransactionResult.success(currency, amount, result.newBalance());
        return TransactionResult.refused(status(result.status()), currency, amount);
    }

    private static Status status(final BalanceChangeResult.Status status) {
        return switch (status) {
            case SUCCESS -> Status.SUCCESS;
            case UNKNOWN_CURRENCY -> Status.CURRENCY_NOT_SUPPORTED;
            case ACCOUNT_NOT_FOUND -> Status.ACCOUNT_NOT_FOUND;
            case INVALID_AMOUNT -> Status.INVALID_AMOUNT;
            case INSUFFICIENT_FUNDS -> Status.INSUFFICIENT_FUNDS;
            case BALANCE_LIMIT -> Status.LIMIT_REACHED;
            case CANCELLED, FROZEN -> Status.DENIED;
        };
    }

    @FunctionalInterface
    private interface Operation {
        BalanceChangeResult apply(OpenEcoApi api, UUID owner, String currency, BigDecimal amount);
    }
}
