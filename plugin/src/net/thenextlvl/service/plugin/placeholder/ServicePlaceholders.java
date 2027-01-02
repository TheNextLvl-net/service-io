package net.thenextlvl.service.plugin.placeholder;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ComponentLike;
import net.thenextlvl.service.Controller;
import net.thenextlvl.service.Services;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.bank.Bank;
import net.thenextlvl.service.economy.bank.BankController;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.feature.GroupMember;
import net.thenextlvl.service.permission.feature.Prefixes;
import net.thenextlvl.service.placeholder.Expansion;
import net.thenextlvl.service.placeholder.FormattedText;
import net.thenextlvl.service.plugin.placeholder.api.LastKnown;
import net.thenextlvl.service.plugin.placeholder.economy.Balances;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The placeholders of ServiceIO itself. What has to be loaded first is the last known value.
 * <p>
 * Placeholders for a single bank use the first bank the player owns, or the first one they are a member of, by name.
 */
public final class ServicePlaceholders {
    private static final Duration INTERVAL = Duration.ofSeconds(1);

    private final LastKnown<Key, List<Bank>> banks = new LastKnown<>(Duration.ofSeconds(10));
    private final LastKnown<Key, Optional<String>> prefixes = new LastKnown<>(INTERVAL);
    private final LastKnown<Key, Optional<String>> suffixes = new LastKnown<>(INTERVAL);
    private final LastKnown<Key, Optional<String>> primaryGroups = new LastKnown<>(INTERVAL);
    private final LastKnown<Key, Set<String>> groups = new LastKnown<>(INTERVAL);
    private final Balances accountBalances = new Balances();
    private final Balances bankBalances = new Balances();

    private ServicePlaceholders() {
    }

    public static Expansion create(final Plugin plugin) {
        final var placeholders = new ServicePlaceholders();
        return Expansion.builder(plugin, "serviceio")
                .global("version", arguments -> Component.text(plugin.getPluginMeta().getVersion()))
                .player("balance", placeholders.with(EconomyController.class, (economy, player) ->
                        Component.text(placeholders.balance(economy, player).toPlainString())))
                .player("balance_formatted", placeholders.with(EconomyController.class, (economy, player) ->
                        Balances.format(economy.getDefaultCurrency(), placeholders.balance(economy, player), player)))
                .player("bank", placeholders.with(BankController.class, (controller, player) ->
                        Component.text(placeholders.bank(controller, player).map(Bank::getName).orElse(""))))
                .player("bank_balance", placeholders.with(BankController.class, (controller, player) ->
                        Component.text(placeholders.bankBalance(controller, player).toPlainString())))
                .player("bank_balance_formatted", placeholders.with(BankController.class, (controller, player) ->
                        Balances.format(
                                controller.getDefaultCurrency(), placeholders.bankBalance(controller, player), player
                        )))
                .player("banks", placeholders.with(BankController.class, (controller, player) -> Component.text(
                        placeholders.banks(controller, player).stream()
                                .map(Bank::getName)
                                .collect(Collectors.joining(", "))
                )))
                .player("prefix", placeholders.with(PermissionController.class, placeholders::prefix))
                .player("suffix", placeholders.with(PermissionController.class, placeholders::suffix))
                .player("group", placeholders.with(PermissionController.class, placeholders::group))
                .player("groups", placeholders.with(PermissionController.class, placeholders::groups))
                .player("displayname", (player, arguments) -> displayName(player))
                .build();
    }

    private <C extends Controller> Expansion.PlayerPlaceholder with(final Class<C> type, final Resolver<C> resolver) {
        return (player, arguments) -> {
            final var controller = Services.find(type).orElse(null);
            return controller != null ? resolver.resolve(controller, player) : null;
        };
    }

    private BigDecimal balance(final EconomyController economy, final OfflinePlayer player) {
        return accountBalances.get(player.getUniqueId(), economy.getAccount(player), economy.getDefaultCurrency());
    }

    private List<Bank> banks(final BankController controller, final OfflinePlayer player) {
        final var id = player.getUniqueId();
        return banks.get(new Key(controller, id), controller.getBanks(id).map(found -> found.stream()
                        .sorted(Comparator.comparing((Bank bank) -> bank.getOwner().filter(id::equals).isEmpty())
                                .thenComparing(Bank::getName)
                                .thenComparing(Bank::getId))
                        .toList()))
                .orElse(List.of());
    }

    private Optional<Bank> bank(final BankController controller, final OfflinePlayer player) {
        return banks(controller, player).stream().findFirst();
    }

    private BigDecimal bankBalance(final BankController controller, final OfflinePlayer player) {
        return bank(controller, player)
                .map(bank -> bankBalances.get(bank.getId(), bank, controller.getDefaultCurrency()))
                .orElse(BigDecimal.ZERO);
    }

    private ComponentLike prefix(final PermissionController permissions, final OfflinePlayer player) {
        return new FormattedText(permissions.getUser(player).getFeature(Prefixes.class)
                .flatMap(user -> user.getCachedPrefix()
                        .or(() -> prefixes.get(key(permissions, player), user.getPrefix()).flatMap(prefix -> prefix)))
                .orElse(""));
    }

    private ComponentLike suffix(final PermissionController permissions, final OfflinePlayer player) {
        return new FormattedText(permissions.getUser(player).getFeature(Prefixes.class)
                .flatMap(user -> user.getCachedSuffix()
                        .or(() -> suffixes.get(key(permissions, player), user.getSuffix()).flatMap(suffix -> suffix)))
                .orElse(""));
    }

    private ComponentLike group(final PermissionController permissions, final OfflinePlayer player) {
        return Component.text(permissions.getUser(player).getFeature(GroupMember.class)
                .flatMap(member -> primaryGroups.get(key(permissions, player), member.getPrimaryGroup()))
                .flatMap(group -> group)
                .orElse(""));
    }

    private ComponentLike groups(final PermissionController permissions, final OfflinePlayer player) {
        return Component.text(permissions.getUser(player).getFeature(GroupMember.class)
                .flatMap(member -> groups.get(key(permissions, player), member.getGroups()))
                .orElseGet(Set::of).stream()
                .sorted()
                .collect(Collectors.joining(", ")));
    }

    private static @Nullable ComponentLike displayName(final OfflinePlayer player) {
        return Optional.ofNullable(player.getPlayer()).map(Player::displayName)
                .orElseGet(() -> player.getName() != null ? Component.text(player.getName()) : null);
    }

    private static Key key(final Controller controller, final OfflinePlayer player) {
        return new Key(controller, player.getUniqueId());
    }

    private record Key(Controller controller, UUID player) {
    }

    @FunctionalInterface
    private interface Resolver<C extends Controller> {
        @Nullable
        ComponentLike resolve(C controller, OfflinePlayer player);
    }
}
