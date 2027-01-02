package net.thenextlvl.service.providers.theneweconomy;

import dev.nonswag.effect.Effect;
import net.thenextlvl.service.DoNotWrap;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.feature.AccountCreation;
import net.thenextlvl.service.economy.feature.AccountDeletion;
import net.thenextlvl.service.economy.feature.Leaderboard;
import net.thenextlvl.service.economy.feature.TransactionHistory;
import net.tnemc.core.EconomyManager;
import net.tnemc.core.TNECore;
import net.tnemc.core.account.Account;
import net.tnemc.core.account.holdings.HoldingsEntry;
import net.tnemc.core.manager.TransactionManager;
import net.tnemc.core.transaction.Receipt;
import net.tnemc.core.transaction.TransactionParticipant;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@DoNotWrap
@NullMarked
public final class TNEEconomyController
        implements EconomyController, TNECurrencyProvider, AccountCreation, AccountDeletion, Leaderboard,
        TransactionHistory {
    private final Plugin plugin;

    public TNEEconomyController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "TheNewEconomy";
    }

    @Override
    public PlayerAccount getAccount(final UUID owner) {
        return new TNEPlayerAccount(this, owner);
    }

    @Override
    public Effect<Set<PlayerAccount>> getAccounts() {
        return Effect.of(() -> Accounts.all()
                .filter(account -> !Accounts.isBank(account))
                .map(account -> getAccount(account.getIdentifier()))
                .collect(Collectors.toUnmodifiableSet()));
    }

    /**
     * {@inheritDoc}
     * <p>
     * TheNewEconomy hands out the start balance on the first join, but only if the player has no account by then.
     * Accounts created here get it right away.
     */
    @Override
    public Effect<Boolean> createAccount(final OfflinePlayer player) {
        return Effect.async(() -> {
            final var owner = player.getUniqueId();
            if (Accounts.find(owner).isPresent()) return false;
            final var name = player.getName();
            if (name == null) throw new IllegalStateException(
                    "TheNewEconomy needs a name to create an account, but the server does not know the one of " + owner
            );
            final var response = TNECore.eco().account().createAccount(owner.toString(), name);
            final var account = Accounts.find(owner).orElseThrow(() ->
                    new IllegalStateException("TheNewEconomy did not create an account for " + name));
            if (!response.getResponse().success()) return false;
            TNECore.eco().currency().currencies().stream().filter(TNEAccount::isVirtual).forEach(currency ->
                    account.setHoldings(new HoldingsEntry(TNEAccount.region(), currency.getUid(),
                            currency.getStartingHoldings(), EconomyManager.NORMAL)));
            return true;
        });
    }

    @Override
    public Effect<Boolean> deleteAccount(final UUID owner) {
        return Effect.async(() -> Accounts.find(owner).filter(account -> !Accounts.isBank(account)).isPresent()
                && Accounts.delete(owner));
    }

    /**
     * {@inheritDoc}
     * <p>
     * The ranking of TheNewEconomy only knows names, so this ranks the players itself and leaves out the same ones.
     */
    @Override
    public Effect<List<RankedAccount>> getTopAccounts(final Currency currency, final int offset, final int limit) {
        if (offset < 0) throw new IllegalArgumentException("The offset is negative: " + offset);
        if (limit < 0) throw new IllegalArgumentException("The limit is negative: " + limit);
        return Effect.async(() -> TNECurrency.find(currency)
                .map(tne -> Accounts.all()
                        .filter(Account::isPlayer)
                        .filter(account -> !isExcluded(account.getName()))
                        .map(account -> new RankedAccount(account.getIdentifier(), TNEAccount.total(account, tne)))
                        .sorted(Comparator.comparing(RankedAccount::balance).reversed())
                        .skip(offset)
                        .limit(limit)
                        .toList())
                .orElseGet(List::of));
    }

    @Override
    public Effect<List<HistoryEntry>> getTransactions(final UUID owner, final int limit) {
        if (limit < 0) throw new IllegalArgumentException("The limit is negative: " + limit);
        return Effect.async(() -> TransactionManager.receipts().getReceiptsByParticipant(owner).stream()
                .sorted(Comparator.comparingLong(Receipt::getTime).reversed())
                .flatMap(receipt -> Stream.concat(
                        entries(receipt, owner, receipt.getFrom(), receipt.getTo()),
                        entries(receipt, owner, receipt.getTo(), receipt.getFrom())
                ))
                .limit(limit)
                .toList());
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Stream.of(TNECore.instance(), TNECore.api(), TNECore.eco())
                .filter(type::isInstance).map(type::cast).findFirst();
    }

    private static boolean isExcluded(final String name) {
        final var top = TNECore.eco().getTopManager();
        return top.getRegexExclusions().stream().anyMatch(pattern -> pattern.matcher(name).matches())
                || top.getExclusions().stream().anyMatch(name::contains);
    }

    private static Stream<HistoryEntry> entries(
            final Receipt receipt, final UUID owner,
            final @Nullable TransactionParticipant participant, final @Nullable TransactionParticipant other
    ) {
        if (participant == null || !participant.getId().equals(owner)) return Stream.empty();
        final var counterparty = Optional.ofNullable(other).map(TransactionParticipant::getId)
                .filter(id -> !id.equals(owner));
        return changes(participant).entrySet().stream().flatMap(change ->
                TNECore.eco()
                        .currency()
                        .find(change.getKey()).stream()
                        .map(currency -> new HistoryEntry(
                                Instant.ofEpochMilli(receipt.getTime()), new TNECurrency(currency), change.getValue(),
                                counterparty, Optional.ofNullable(receipt.getType())
                        )));
    }

    /**
     * Compares the balances before and after a transaction. Those after it only contain what the transaction touched.
     */
    private static LinkedHashMap<UUID, BigDecimal> changes(final TransactionParticipant participant) {
        final var changes = new LinkedHashMap<UUID, BigDecimal>();
        for (final var ending : participant.getEndingBalances()) {
            final var before = participant.getStartingBalances().stream()
                    .filter(starting -> starting.getCurrency().equals(ending.getCurrency()))
                    .filter(starting -> starting.getRegion().equals(ending.getRegion()))
                    .filter(starting -> starting.getHandler().equals(ending.getHandler()))
                    .map(HoldingsEntry::getAmount)
                    .findFirst().orElse(BigDecimal.ZERO);
            changes.merge(ending.getCurrency(), ending.getAmount().subtract(before), BigDecimal::add);
        }
        return changes;
    }
}
