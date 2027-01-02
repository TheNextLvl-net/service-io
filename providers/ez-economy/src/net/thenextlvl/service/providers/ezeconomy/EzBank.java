package net.thenextlvl.service.providers.ezeconomy;

import com.skyblockexp.ezeconomy.api.events.BankPostTransactionEvent;
import com.skyblockexp.ezeconomy.api.events.BankPreTransactionEvent;
import com.skyblockexp.ezeconomy.api.events.TransactionType;
import com.skyblockexp.ezeconomy.api.storage.EconomyMutationResult;
import com.skyblockexp.ezeconomy.api.storage.StorageProvider;
import com.skyblockexp.ezeconomy.util.EventDispatcher;
import dev.nonswag.effect.Effect;
import net.thenextlvl.service.economy.AbstractAccount;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.TransactionResult.Status;
import net.thenextlvl.service.economy.bank.Bank;
import net.thenextlvl.service.economy.bank.BankAction;
import net.thenextlvl.service.economy.bank.feature.BankMembers;
import net.thenextlvl.service.economy.currency.Currency;
import org.jspecify.annotations.NullMarked;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;

/**
 * The storage of EzEconomy fires the events of bank transactions on the server thread and blocks until they are done,
 * which would never happen while the server thread waits for the transaction. The events are therefore fired here in
 * steps of their own, and the storage is told not to fire them.
 */
@NullMarked
final class EzBank extends AbstractAccount implements Bank, BankMembers {
    private static final String BANK_NOT_FOUND = "Bank does not exist";
    private static final ReentrantLock CURRENCY_LOCK = new ReentrantLock();

    private final EzBankController controller;
    private final String name;
    private final Optional<UUID> owner;

    EzBank(final EzBankController controller, final String name, final Optional<UUID> owner) {
        super(controller);
        this.controller = controller;
        this.name = name;
        this.owner = owner;
    }

    @Override
    public String getId() {
        return name;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public Optional<UUID> getOwner() {
        return owner;
    }

    @Override
    public Effect<Boolean> exists() {
        return Effect.async(() -> controller.bankExists(storage(), name));
    }

    /**
     * EzEconomy allows every member to deposit and withdraw. The owner is asked for as well, because it is not always
     * known.
     */
    @Override
    public Effect<Boolean> isAllowed(final UUID player, final BankAction action) {
        return Effect.async(() -> {
            final var storage = storage();
            return storage.isBankOwner(name, player) || storage.isBankMember(name, player);
        });
    }

    @Override
    public Effect<Set<UUID>> getMembers() {
        return Effect.async(() -> {
            final var storage = storage();
            return storage.getBankMembers(name).stream()
                    .filter(member -> !storage.isBankOwner(name, member))
                    .collect(Collectors.toUnmodifiableSet());
        });
    }

    @Override
    public Effect<Boolean> addMember(final UUID player) {
        return Effect.async(() -> {
            final var storage = storage();
            if (!controller.bankExists(storage, name))
                throw new IllegalStateException("The bank " + name + " does not exist");
            if (storage.isBankOwner(name, player) || storage.isBankMember(name, player)) return false;
            final var added = storage.addBankMember(name, player);
            if (!storage.isBankMember(name, player))
                throw new IllegalStateException("EzEconomy could not add a member to the bank " + name);
            return added;
        });
    }

    @Override
    public Effect<Boolean> removeMember(final UUID player) {
        return Effect.async(() -> {
            final var storage = storage();
            if (storage.isBankOwner(name, player) || !storage.isBankMember(name, player)) return false;
            final var removed = storage.removeBankMember(name, player);
            if (storage.isBankMember(name, player))
                throw new IllegalStateException("EzEconomy could not remove a member from the bank " + name);
            return removed;
        });
    }

    @Override
    protected Effect<BigDecimal> loadBalance(final Currency currency) {
        return Effect.async(() -> {
            final var storage = storage();
            return controller.bankExists(storage, name)
                    ? BigDecimal.valueOf(storage.getBankBalance(name, currency.getName()))
                    : BigDecimal.ZERO;
        });
    }

    @Override
    protected Effect<TransactionResult> applyDeposit(final BigDecimal amount, final Currency currency) {
        return change(amount, currency, TransactionType.BANK_DEPOSIT);
    }

    @Override
    protected Effect<TransactionResult> applyWithdraw(final BigDecimal amount, final Currency currency) {
        return change(amount, currency, TransactionType.BANK_WITHDRAW);
    }

    @Override
    protected Effect<TransactionResult> applyBalance(final BigDecimal balance, final Currency currency) {
        return Effect.async(() -> {
            if (balance.signum() < 0 || !EzStorage.isRepresentable(balance))
                return TransactionResult.refused(Status.INVALID_AMOUNT, currency, balance);
            final var storage = storage();
            if (!controller.bankExists(storage, name))
                return TransactionResult.refused(Status.ACCOUNT_NOT_FOUND, currency, balance);
            storage.setBankBalance(name, currency.getName(), balance.doubleValue());
            return EzStorage.verifyBalance(storage.getBankBalance(name, currency.getName()), balance, currency);
        });
    }

    private StorageProvider storage() {
        return EzStorage.get(controller.plugin());
    }

    private Effect<TransactionResult> change(
            final BigDecimal amount, final Currency currency, final TransactionType type
    ) {
        return Effect.defer(() -> {
            if (!EzStorage.isRepresentable(amount))
                return Effect.succeed(TransactionResult.refused(Status.INVALID_AMOUNT, currency, amount));
            return announce(amount, type).flatMap(event -> event.isCancelled()
                    ? Effect.succeed(denied(event, amount, currency))
                    : Effect.async(() -> write(amount, currency, type)).flatMap(result -> conclude(result, type)));
        }).uninterruptible();
    }

    private Effect<BankPreTransactionEvent> announce(final BigDecimal amount, final TransactionType type) {
        return Effect.sync(() -> {
            final var event = new BankPreTransactionEvent(name, null, amount, type);
            controller.plugin().getServer().getPluginManager().callEvent(event);
            return event;
        });
    }

    private TransactionResult denied(
            final BankPreTransactionEvent event, final BigDecimal amount, final Currency currency
    ) {
        final var result = TransactionResult.refused(Status.DENIED, currency, amount);
        return event.getCancelReason() != null ? result.withMessage(event.getCancelReason()) : result;
    }

    /**
     * The money has moved at this point, so an event that cannot be fired, for example because the server stops, must
     * not make the transaction look failed.
     */
    private Effect<TransactionResult> conclude(final TransactionResult result, final TransactionType type) {
        if (!result.successful()) return Effect.succeed(result);
        final var after = result.balance().orElseThrow();
        final var before = type == TransactionType.BANK_DEPOSIT
                ? after.subtract(result.amount())
                : after.add(result.amount());
        return Effect.sync(() -> {
            controller.plugin().getServer().getPluginManager().callEvent(
                    new BankPostTransactionEvent(name, null, result.amount(), type, true, before, after)
            );
            return result;
        }).recover(ignored -> result);
    }

    private TransactionResult write(final BigDecimal amount, final Currency currency, final TransactionType type) {
        final var storage = storage();
        if (!controller.bankExists(storage, name))
            return TransactionResult.refused(Status.ACCOUNT_NOT_FOUND, currency, amount);
        final var before = storage.getBankBalance(name, currency.getName());
        final var refusal = EzStorage.refuseUnnoticeable(before, amount, currency);
        if (refusal.isPresent()) return refusal.get();
        final var withdrawal = type == TransactionType.BANK_WITHDRAW;
        final var changed = EventDispatcher.withoutBankEvents(() -> withdrawal
                ? storage.withdrawBankAndGetBalance(name, currency.getName(), amount.doubleValue())
                : deposit(storage, currency.getName(), amount.doubleValue()));
        return EzStorage.toResult(storage, changed, before, amount, currency, withdrawal);
    }

    /**
     * The databases of EzEconomy claim that a bank does not exist until it has a balance in the currency, and banks
     * are only created with one in dollars.
     */
    private EconomyMutationResult deposit(final StorageProvider storage, final String currency, final double amount) {
        final var result = storage.depositBankAndGetBalance(name, currency, amount);
        if (result.isSuccess() || !BANK_NOT_FOUND.equals(result.getFailureReason())) return result;
        CURRENCY_LOCK.lock();
        try {
            final var retried = storage.depositBankAndGetBalance(name, currency, amount);
            if (retried.isSuccess() || !BANK_NOT_FOUND.equals(retried.getFailureReason())) return retried;
            storage.setBankBalance(name, currency, 0);
            return storage.depositBankAndGetBalance(name, currency, amount);
        } finally {
            CURRENCY_LOCK.unlock();
        }
    }
}
