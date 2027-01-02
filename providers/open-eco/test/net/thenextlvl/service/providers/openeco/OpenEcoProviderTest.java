package net.thenextlvl.service.providers.openeco;

import dev.alexisbinh.openeco.api.AccountSnapshot;
import dev.alexisbinh.openeco.api.CurrencyInfo;
import dev.alexisbinh.openeco.api.LeaderboardPage;
import dev.alexisbinh.openeco.api.OpenEcoApi;
import net.kyori.adventure.text.Component;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.feature.Leaderboard.RankedAccount;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicesManager;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class OpenEcoProviderTest {
    private static final CurrencyInfo COINS = new CurrencyInfo("coins", "Coin", "Coins", 2, BigDecimal.ZERO, null);
    private static final List<AccountSnapshot> RANKING = IntStream.range(0, 200)
            .mapToObj(rank -> new AccountSnapshot(new UUID(0, rank), "player" + rank, BigDecimal.valueOf(1000 - rank),
                    0, 0, false))
            .toList();

    private int largestPage;
    private boolean outdated;
    private int persistableChecks;

    private final OpenEcoApi api = fake(OpenEcoApi.class, Map.of(
            "getCurrencyInfo", arguments -> COINS,
            "getCurrencies", arguments -> List.of(COINS),
            "hasCurrency", arguments -> arguments[0].equals("coins"),
            "hasAccount", arguments -> true,
            "getBalance", arguments -> BigDecimal.TEN,
            "format", arguments -> format((BigDecimal) arguments[0]),
            "isPersistableAmount", arguments -> isPersistable((BigDecimal) arguments[0]),
            "getTopAccounts", arguments -> page((int) arguments[0], (int) arguments[1])
    ));
    private final Server server = server();
    private final OpenEcoEconomyController controller = new OpenEcoEconomyController(
            fake(Plugin.class, Map.of("getServer", arguments -> server, "getName", arguments -> "openeco"))
    );

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        setServer(server);
    }

    @AfterEach
    void tearDown() throws ReflectiveOperationException {
        setServer(null);
    }

    @Test
    void cachedBalanceNeedsACurrencyOfOpenEco() {
        final var account = controller.getAccount(UUID.randomUUID());
        final var foreign = new ForeignCurrency("coins");

        assertFalse(account.canHold(foreign));
        assertEquals(Optional.empty(), account.getCachedBalance(foreign));
        assertEquals(Optional.of(BigDecimal.TEN), account.getCachedBalance());
    }

    @Test
    void amountsThatRoundToTooManyDigitsAreFormatted() {
        assertAmountsAreFormatted();
        assertTrue(persistableChecks > 0, "OpenEco was not asked");
    }

    @Test
    void amountsAreFormattedWithoutTheCheckOfOpenEco() {
        outdated = true;
        assertAmountsAreFormatted();
    }

    private void assertAmountsAreFormatted() {
        final var currency = controller.getDefaultCurrency();

        assertEquals(Component.text("9999999999999999999999.995 coins"),
                currency.format(new BigDecimal("9999999999999999999999.995"), Locale.US));
        assertEquals(Component.text("$9999999999999999999999.99"),
                currency.format(new BigDecimal("9999999999999999999999.994"), Locale.US));
        assertEquals(Component.text("$1.01"), currency.format(new BigDecimal("1.005"), Locale.US));
    }

    @Test
    void everyPartOfTheRankingIsReturned() {
        for (var offset = 0; offset <= RANKING.size() + 5; offset++)
            for (var limit = 1; limit <= 30; limit++) {
                final var expected = RANKING.stream().skip(offset).limit(limit).map(AccountSnapshot::id).toList();
                assertEquals(expected, top(offset, limit), offset + ", " + limit);
            }
    }

    @Test
    void deepPagesDoNotLoadEverythingBefore() {
        assertEquals(20, top(155, 20).size());
        assertTrue(largestPage < 40, "A page of " + largestPage + " accounts was loaded");
    }

    @Test
    void hugeOffsetsAndLimitsDoNotOverflow() {
        assertEquals(List.of(), top(Integer.MAX_VALUE, Integer.MAX_VALUE));
        assertEquals(List.of(), top(Integer.MAX_VALUE, 20));
        assertEquals(RANKING.size() - 1, top(1, Integer.MAX_VALUE).size());
    }

    private List<UUID> top(final int offset, final int limit) {
        return controller.getTopAccounts(controller.getDefaultCurrency(), offset, limit)
                .await(Duration.ofSeconds(5)).stream().map(RankedAccount::owner).toList();
    }

    private LeaderboardPage page(final int page, final int size) {
        largestPage = Math.max(largestPage, size);
        final var entries = RANKING.stream().skip((page - 1L) * size).limit(size).toList();
        return new LeaderboardPage(page, size, RANKING.size(), Math.ceilDiv(RANKING.size(), size), entries);
    }

    /**
     * Is missing in versions of OpenEco before 1.8.0.
     */
    private boolean isPersistable(final BigDecimal amount) {
        if (outdated) throw new NoSuchMethodError("isPersistableAmount");
        persistableChecks++;
        return amount.setScale(8, RoundingMode.HALF_UP).precision() - 8 <= 22;
    }

    /**
     * Refuses the same amounts as OpenEco.
     */
    private static String format(final BigDecimal amount) {
        if (amount.precision() - amount.scale() > 22) throw new IllegalArgumentException("Cannot be stored: " + amount);
        return "$" + amount.toPlainString();
    }

    private Server server() {
        final var services = fake(ServicesManager.class, Map.of("load", arguments -> api));
        final var player = fake(Player.class, Map.of());
        return fake(Server.class,
                Map.of("getServicesManager", arguments -> services, "getPlayer", arguments -> player));
    }

    /**
     * {@link Bukkit#setServer(Server)} works only once and needs a real server.
     */
    private static void setServer(final @Nullable Server server) throws ReflectiveOperationException {
        final var field = Bukkit.class.getDeclaredField("server");
        field.setAccessible(true);
        field.set(null, server);
    }

    private static <T> T fake(final Class<T> type, final Map<String, Function<Object[], ?>> methods) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, arguments) -> {
                    final var answer = methods.get(method.getName());
                    if (answer != null) return answer.apply(arguments);
                    if (method.isDefault()) return InvocationHandler.invokeDefault(proxy, method, arguments);
                    throw new UnsupportedOperationException(method.getName());
                }));
    }

    private record ForeignCurrency(String name) implements Currency {
        @Override
        public String getName() {
            return name;
        }

        @Override
        public Component format(final BigDecimal amount, final Locale locale) {
            return Component.text(amount.toPlainString());
        }
    }
}
