package net.thenextlvl.service.economy;

import dev.nonswag.effect.Effect;
import net.kyori.adventure.text.Component;
import net.thenextlvl.service.economy.TransactionResult.Status;
import net.thenextlvl.service.economy.currency.Currency;
import org.bukkit.plugin.Plugin;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A complete economy with one currency, which shows how little a provider has to implement.
 */
record ExampleEconomy(Plugin plugin, Map<UUID, BigDecimal> balances) implements EconomyController {
    ExampleEconomy(final Plugin plugin) {
        this(plugin, new ConcurrentHashMap<>());
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "Example";
    }

    @Override
    public Currency getDefaultCurrency() {
        return new Coins();
    }

    @Override
    public PlayerAccount getAccount(final UUID owner) {
        return new ExampleAccount(this, owner);
    }

    record Coins() implements Currency {
        @Override
        public String getName() {
            return "coins";
        }

        @Override
        public Component format(final BigDecimal amount, final Locale locale) {
            return Component.text(amount.toPlainString() + " coins");
        }

        @Override
        public OptionalInt getFractionalDigits() {
            return OptionalInt.of(2);
        }
    }

    static final class ExampleAccount extends AbstractAccount implements PlayerAccount {
        private final Map<UUID, BigDecimal> balances;
        private final UUID owner;

        ExampleAccount(final ExampleEconomy economy, final UUID owner) {
            super(economy);
            this.balances = economy.balances();
            this.owner = owner;
        }

        @Override
        public UUID getOwner() {
            return owner;
        }

        @Override
        public Effect<Boolean> exists() {
            return Effect.of(() -> balances.containsKey(owner));
        }

        @Override
        public Optional<BigDecimal> getCachedBalance(final Currency currency) {
            return Optional.of(balances.getOrDefault(owner, BigDecimal.ZERO));
        }

        @Override
        protected Effect<BigDecimal> loadBalance(final Currency currency) {
            return Effect.of(() -> balances.getOrDefault(owner, BigDecimal.ZERO));
        }

        @Override
        protected Effect<TransactionResult> applyDeposit(final BigDecimal amount, final Currency currency) {
            return Effect.of(
                    () -> TransactionResult.success(currency, amount, balances.merge(owner, amount, BigDecimal::add))
            );
        }

        @Override
        protected Effect<TransactionResult> applyWithdraw(final BigDecimal amount, final Currency currency) {
            return Effect.of(() -> {
                while (true) {
                    final var balance = balances.get(owner);
                    if (balance == null || balance.compareTo(amount) < 0)
                        return TransactionResult.refused(Status.INSUFFICIENT_FUNDS, currency, amount);
                    final var remaining = balance.subtract(amount);
                    if (balances.replace(owner, balance, remaining))
                        return TransactionResult.success(currency, amount, remaining);
                }
            });
        }

        @Override
        protected Effect<TransactionResult> applyBalance(final BigDecimal balance, final Currency currency) {
            return Effect.of(() -> {
                balances.put(owner, balance);
                return TransactionResult.success(currency, balance, balance);
            });
        }
    }
}
