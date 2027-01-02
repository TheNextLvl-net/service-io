package net.thenextlvl.service.providers.multibank;

import dev.nonswag.effect.Effect;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.economy.AbstractAccount;
import net.thenextlvl.service.economy.Account;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.TransactionResult.Status;
import net.thenextlvl.service.economy.bank.Bank;
import net.thenextlvl.service.economy.bank.BankAction;
import net.thenextlvl.service.economy.bank.feature.BankMembers;
import net.thenextlvl.service.economy.currency.Currency;
import org.jspecify.annotations.NullMarked;
import pt.henrique.multibank.model.AccountMember;
import pt.henrique.multibank.model.AccountType;
import pt.henrique.multibank.model.Role;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongFunction;
import java.util.stream.Collectors;

@NullMarked
final class MultiBankBank extends AbstractAccount implements Bank, BankMembers {
    private static final String REASON = "ServiceIO";

    private final MultiBankController controller;
    private final pt.henrique.multibank.model.Account account;

    MultiBankBank(final MultiBankController controller, final pt.henrique.multibank.model.Account account) {
        super(controller);
        this.controller = controller;
        this.account = account;
    }

    @Override
    public String getId() {
        return account.getAccountId();
    }

    @Override
    public String getName() {
        return account.getName();
    }

    @Override
    public Optional<UUID> getOwner() {
        return Optional.of(account.getOwnerUuid());
    }

    /**
     * Only the members of group accounts are managed by players; faction accounts follow the members of their faction
     * and personal accounts have none.
     */
    @Override
    public <T extends Feature> Optional<T> getFeature(final Class<T> type) {
        if (type == BankMembers.class && account.getType() != AccountType.GROUP) return Optional.empty();
        return Bank.super.getFeature(type);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(account) ? Optional.of(type.cast(account)) : Optional.empty();
    }

    @Override
    public Effect<Boolean> exists() {
        return controller.findAccount(getId()).map(Optional::isPresent);
    }

    @Override
    public Effect<Boolean> isAllowed(final UUID player, final BankAction action) {
        final var permission = switch (action) {
            case VIEW -> Role.Permission.VIEW;
            case DEPOSIT -> Role.Permission.DEPOSIT;
            case WITHDRAW -> Role.Permission.WITHDRAW;
        };
        return findMember(player)
                .map(member -> member.filter(found -> found.role().hasPermission(permission)).isPresent());
    }

    @Override
    public Effect<Set<UUID>> getMembers() {
        return Effect.fromFuture(() -> controller.plugin().getAccountRepo().getMembers(getId()))
                .map(members -> members.stream()
                        .map(AccountMember::playerUuid)
                        .filter(member -> !member.equals(account.getOwnerUuid()))
                        .collect(Collectors.toUnmodifiableSet()));
    }

    @Override
    public Effect<Boolean> addMember(final UUID player) {
        return findMember(player).flatMap(member -> member.isPresent()
                ? Effect.succeed(false)
                : Effect.fromFuture(() -> controller.plugin().getAccountRepo().addMember(getId(), player, Role.MEMBER))
                        .map(ignored -> true));
    }

    @Override
    public Effect<Boolean> removeMember(final UUID player) {
        if (player.equals(account.getOwnerUuid())) return Effect.succeed(false);
        return findMember(player).flatMap(member -> member.isEmpty()
                ? Effect.succeed(false)
                : Effect.fromFuture(() -> controller.plugin().getAccountRepo().removeMember(getId(), player))
                        .map(ignored -> true));
    }

    @Override
    protected Effect<TransactionResult> applyTransfer(
            final Account target, final BigDecimal amount, final Currency currency
    ) {
        if (!(target instanceof final MultiBankBank bank)) return super.applyTransfer(target, amount, currency);
        return transact(amount, currency, Status.LIMIT_REACHED, cents ->
                controller.plugin().getApi().transfer(getId(), bank.getId(), cents, REASON, null));
    }

    @Override
    protected Effect<BigDecimal> loadBalance(final Currency currency) {
        return controller.findAccount(getId()).map(found -> found
                .map(loaded -> MultiBankCurrency.toAmount(loaded.getBalanceCents()))
                .orElse(BigDecimal.ZERO));
    }

    @Override
    protected Effect<TransactionResult> applyDeposit(final BigDecimal amount, final Currency currency) {
        return transact(amount, currency, Status.LIMIT_REACHED, cents ->
                controller.plugin().getApi().deposit(getId(), cents, REASON, null));
    }

    @Override
    protected Effect<TransactionResult> applyWithdraw(final BigDecimal amount, final Currency currency) {
        return transact(amount, currency, Status.INVALID_AMOUNT, cents ->
                controller.plugin().getApi().withdraw(getId(), cents, REASON, null));
    }

    @Override
    protected Effect<TransactionResult> applyBalance(final BigDecimal balance, final Currency currency) {
        return transact(balance, currency, Status.INVALID_AMOUNT, cents ->
                controller.plugin().getEconomyManager().setBalance(getId(), cents, REASON, null));
    }

    private Effect<Optional<AccountMember>> findMember(final UUID player) {
        return Effect.fromFuture(() -> controller.plugin().getAccountRepo().getMember(getId(), player));
    }

    /**
     * @param invalidAmount what MultiBank means by an invalid amount, which includes balances that are too high
     */
    private Effect<TransactionResult> transact(
            final BigDecimal amount, final Currency currency, final Status invalidAmount,
            final LongFunction<CompletableFuture<pt.henrique.multibank.economy.TransactionResult>> action
    ) {
        return Effect.defer(() -> {
            final var cents = MultiBankCurrency.toCents(amount);
            if (cents.isEmpty())
                return Effect.succeed(TransactionResult.refused(Status.INVALID_AMOUNT, currency, amount));
            return Effect.fromFuture(() -> action.apply(cents.getAsLong())).flatMap(result -> switch (result.status()) {
                case SUCCESS -> completed(amount, currency);
                case INSUFFICIENT_FUNDS -> refused(Status.INSUFFICIENT_FUNDS, amount, currency);
                case ACCOUNT_NOT_FOUND -> refused(Status.ACCOUNT_NOT_FOUND, amount, currency);
                case INVALID_AMOUNT -> refused(invalidAmount, amount, currency);
                case ACCOUNT_FROZEN, NO_PERMISSION, RATE_LIMITED ->
                        Effect.succeed(TransactionResult.refused(Status.DENIED, currency, amount)
                                .withMessage(result.status().name()));
                case ERROR -> Effect.fail(
                        new IllegalStateException("MultiBank could not complete a transaction of " + getId())
                );
            });
        }).uninterruptible();
    }

    private Effect<TransactionResult> refused(final Status status, final BigDecimal amount, final Currency currency) {
        return Effect.succeed(TransactionResult.refused(status, currency, amount));
    }

    /**
     * MultiBank does not tell the balance after a transaction. The money has moved at this point, so a balance that
     * cannot be loaded must not make the transaction look failed.
     */
    private Effect<TransactionResult> completed(final BigDecimal amount, final Currency currency) {
        final var result = new TransactionResult(Status.SUCCESS, currency, amount, Optional.empty(), Optional.empty());
        return controller.findAccount(getId())
                .map(found -> found
                        .map(loaded -> result.withBalance(MultiBankCurrency.toAmount(loaded.getBalanceCents())))
                        .orElse(result))
                .recover(ignored -> result);
    }
}
