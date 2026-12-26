package net.thenextlvl.service.plugin.placeholder.economy;

import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.plugin.placeholder.api.PlaceholderStore;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;

import java.math.BigDecimal;

public final class ServiceEconomyPlaceholderStore extends PlaceholderStore<EconomyController> {
    private final Balances balances = new Balances();

    public ServiceEconomyPlaceholderStore(final Plugin plugin) {
        super(plugin, EconomyController.class);
    }

    @Override
    protected void registerResolvers() {
        // %serviceio_balance%
        registerResolver("balance", (provider, player, matcher) -> balance(provider, player).toPlainString());

        // %serviceio_balance_formatted%
        registerResolver("balance_formatted", (provider, player, matcher) ->
                Balances.format(provider.getDefaultCurrency(), balance(provider, player), player));
    }

    private BigDecimal balance(final EconomyController provider, final OfflinePlayer player) {
        return balances.get(player.getUniqueId(), provider.getAccount(player), provider.getDefaultCurrency());
    }
}
