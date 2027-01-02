package net.thenextlvl.service.providers.playerpoints;

import dev.nonswag.effect.Effect;
import dev.nonswag.effect.KeyedLock;
import net.thenextlvl.service.economy.AbstractAccount;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.TransactionResult.Status;
import net.thenextlvl.service.economy.currency.Currency;
import org.black_ixx.playerpoints.PlayerPoints;
import org.black_ixx.playerpoints.event.PlayerPointsChangeEvent;
import org.black_ixx.playerpoints.manager.DataManager;
import org.black_ixx.playerpoints.models.TransactionType;
import org.jspecify.annotations.NullMarked;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * An account of PlayerPoints.
 * <p>
 * Transactions do what {@code PlayerPointsAPI} does, call the event and hand the change to the data manager, because
 * the API only tells whether something was changed, not whether a listener of the event changed the amount. The balance
 * cannot be compared afterwards instead: PlayerPoints returns the previous one while it saves.
 * <p>
 * There is no cached balance, because PlayerPoints does not tell whether reading a balance queries the database, which
 * it also does regularly for online players.
 */
@NullMarked
final class PlayerPointsAccount extends AbstractAccount implements PlayerAccount {
    private final PlayerPoints playerPoints;
    private final UUID owner;
    private final KeyedLock<UUID> locks;

    PlayerPointsAccount(
            final PlayerPointsEconomyController controller,
            final PlayerPoints playerPoints, final UUID owner, final KeyedLock<UUID> locks
    ) {
        super(controller);
        this.playerPoints = playerPoints;
        this.owner = owner;
        this.locks = locks;
    }

    @Override
    public UUID getOwner() {
        return owner;
    }

    @Override
    public Effect<Boolean> exists() {
        return Effect.succeed(true);
    }

    @Override
    protected Effect<BigDecimal> loadBalance(final Currency currency) {
        return Effect.async(() -> BigDecimal.valueOf(playerPoints.getAPI().look(owner)));
    }

    @Override
    protected Effect<TransactionResult> applyDeposit(final BigDecimal amount, final Currency currency) {
        if (amount.compareTo(PointsCurrency.MAX_BALANCE) > 0)
            return Effect.succeed(TransactionResult.refused(Status.INVALID_AMOUNT, currency, amount));
        return locks.run(owner, Effect.async(() -> offset(amount.intValueExact(), "Give", amount, currency)));
    }

    @Override
    protected Effect<TransactionResult> applyWithdraw(final BigDecimal amount, final Currency currency) {
        if (amount.compareTo(PointsCurrency.MAX_BALANCE) > 0)
            return Effect.succeed(TransactionResult.refused(Status.INVALID_AMOUNT, currency, amount));
        return locks.run(owner, Effect.async(() -> offset(-amount.intValueExact(), "Take", amount, currency)));
    }

    @Override
    protected Effect<TransactionResult> applyBalance(final BigDecimal balance, final Currency currency) {
        if (balance.signum() < 0 || balance.compareTo(PointsCurrency.MAX_BALANCE) > 0)
            return Effect.succeed(TransactionResult.refused(Status.LIMIT_REACHED, currency, balance));
        return locks.run(owner, Effect.async(() -> set(balance.intValueExact(), balance, currency)));
    }

    private TransactionResult offset(
            final int change, final String description, final BigDecimal amount, final Currency currency
    ) {
        final var data = playerPoints.getManager(DataManager.class);
        final var before = data.getEffectivePoints(owner);
        final var refusal = check(before, change);
        if (refusal != Status.SUCCESS) return refuse(refusal, before, amount, currency);

        final var event = new PlayerPointsChangeEvent(owner, change, TransactionType.OFFSET);
        final var allowed = event.callEvent();
        final var actual = event.getChange();
        if (!allowed || (change > 0 ? actual < change : actual > change))
            return refuse(Status.DENIED, before, amount, currency);

        final var changed = check(before, actual);
        if (changed != Status.SUCCESS) return refuse(changed, before, amount, currency);
        if (!data.offsetPoints(TransactionType.OFFSET, owner, description, null, actual))
            return refuse(change > 0 ? Status.FAILURE : Status.INSUFFICIENT_FUNDS, before, amount, currency);
        return TransactionResult.success(currency, amount, BigDecimal.valueOf(before + actual));
    }

    private TransactionResult set(final int balance, final BigDecimal amount, final Currency currency) {
        final var data = playerPoints.getManager(DataManager.class);
        final var before = data.getEffectivePoints(owner);

        final var event = new PlayerPointsChangeEvent(owner, balance - before, TransactionType.SET);
        if (!event.callEvent() || event.getChange() != balance - before)
            return refuse(Status.DENIED, before, amount, currency);

        if (!data.setPoints(TransactionType.SET, owner, "Set", null, balance))
            return refuse(Status.FAILURE, before, amount, currency);
        return TransactionResult.success(currency, amount, amount);
    }

    private static Status check(final int balance, final int change) {
        final var result = (long) balance + change;
        if (result < 0) return Status.INSUFFICIENT_FUNDS;
        return result > Integer.MAX_VALUE ? Status.LIMIT_REACHED : Status.SUCCESS;
    }

    private static TransactionResult refuse(
            final Status status, final int balance, final BigDecimal amount, final Currency currency
    ) {
        return TransactionResult.refused(status, currency, amount).withBalance(BigDecimal.valueOf(balance));
    }
}
