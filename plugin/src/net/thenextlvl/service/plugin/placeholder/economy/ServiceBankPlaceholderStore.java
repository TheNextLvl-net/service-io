package net.thenextlvl.service.plugin.placeholder.economy;

import net.thenextlvl.service.economy.bank.Bank;
import net.thenextlvl.service.economy.bank.BankController;
import net.thenextlvl.service.plugin.placeholder.api.LastKnown;
import net.thenextlvl.service.plugin.placeholder.api.PlaceholderStore;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Placeholders for the banks a player owns or is a member of. Placeholders for a single bank use the first bank the
 * player owns, or the first one they are a member of, by name.
 */
public final class ServiceBankPlaceholderStore extends PlaceholderStore<BankController> {
    private final LastKnown<Key, List<Bank>> banks = new LastKnown<>(Duration.ofSeconds(10));
    private final Balances balances = new Balances();

    public ServiceBankPlaceholderStore(final Plugin plugin) {
        super(plugin, BankController.class);
    }

    @Override
    protected void registerResolvers() {
        // %serviceio_bank%
        registerResolver("bank", (provider, player, matcher) -> bank(provider, player).map(Bank::getName).orElse(""));

        // %serviceio_bank_balance%
        registerResolver("bank_balance", (provider, player, matcher) -> balance(provider, player).toPlainString());

        // %serviceio_bank_balance_formatted%
        registerResolver("bank_balance_formatted", (provider, player, matcher) ->
                Balances.format(provider.getDefaultCurrency(), balance(provider, player), player));

        // %serviceio_banks%
        registerResolver("banks", (provider, player, matcher) ->
                banks(provider, player).stream().map(Bank::getName).collect(Collectors.joining(", ")));
    }

    private List<Bank> banks(final BankController provider, final OfflinePlayer player) {
        final var id = player.getUniqueId();
        return banks.get(new Key(provider, id), provider.getBanks(id).map(found -> found.stream()
                .sorted(Comparator.comparing((Bank bank) -> bank.getOwner().filter(id::equals).isEmpty())
                        .thenComparing(Bank::getName)
                        .thenComparing(Bank::getId))
                .toList())).orElse(List.of());
    }

    private Optional<Bank> bank(final BankController provider, final OfflinePlayer player) {
        return banks(provider, player).stream().findFirst();
    }

    private BigDecimal balance(final BankController provider, final OfflinePlayer player) {
        return bank(provider, player)
                .map(bank -> balances.get(bank.getId(), bank, provider.getDefaultCurrency()))
                .orElse(BigDecimal.ZERO);
    }

    private record Key(BankController provider, UUID player) {
    }
}
