package net.thenextlvl.service.diagnostics;

import dev.nonswag.effect.Context;
import dev.nonswag.effect.Effect;
import dev.nonswag.effect.EffectRuntime;
import net.kyori.adventure.text.Component;
import net.thenextlvl.diagnostics.Diagnostics;
import net.thenextlvl.diagnostics.Impact;
import net.thenextlvl.diagnostics.Report;
import net.thenextlvl.diagnostics.RunOptions;
import net.thenextlvl.diagnostics.Scenario;
import net.thenextlvl.diagnostics.Selection;
import net.thenextlvl.diagnostics.Status;
import net.thenextlvl.diagnostics.StepResult;
import net.thenextlvl.service.economy.AbstractAccount;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.feature.AccountCreation;
import net.thenextlvl.service.economy.feature.AccountDeletion;
import org.bukkit.OfflinePlayer;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EconomyScenariosTest {
    private static final Duration WAIT = Duration.ofSeconds(10);
    private static final String SUBJECT = "economy: Fake";

    private static final UUID PLAYER = UUID.randomUUID();
    private static final BigDecimal STARTING = new BigDecimal("12.34");

    private final Players players = new Players(() -> List.of(player(PLAYER)));
    private ExecutorService sync;
    private ExecutorService async;
    private EffectRuntime runtime;
    private Diagnostics diagnostics;

    @BeforeEach
    void installRuntime() {
        sync = Executors.newSingleThreadExecutor(runnable -> new Thread(runnable, "fake-sync"));
        async = Executors.newCachedThreadPool(runnable -> new Thread(runnable, "fake-async"));
        runtime = EffectRuntime.builder()
                .sync(Context.of("sync", sync, () -> Thread.currentThread().getName().equals("fake-sync")))
                .async(Context.of("async", async, () -> Thread.currentThread().getName().equals("fake-async")))
                .reporter(cause -> {
                })
                .build().install();
        diagnostics = Diagnostics.create();
    }

    @AfterEach
    void closeRuntime() throws InterruptedException {
        runtime.close();
        sync.shutdownNow();
        async.shutdownNow();
        sync.awaitTermination(5, TimeUnit.SECONDS);
        async.awaitTermination(5, TimeUnit.SECONDS);
    }

    @Test
    void everyScenarioPassesAgainstAWorkingEconomy() {
        final var economy = new FakeEconomy(true);
        final var reports = run(economy);
        assertEquals(4, reports.size());
        reports.forEach(report -> assertEquals(Status.PASSED, report.status(), report::toString));
        assertEquals(Map.of(PLAYER, STARTING), economy.balances, "the balances were not restored");
    }

    @Test
    void anAccountThatCannotBeDeletedIsACleanupFailure() {
        final var economy = new FakeEconomy(false);
        final var lifecycle = run(economy).stream()
                .filter(report -> report.scenario().equals("account lifecycle")).findFirst().orElseThrow();
        assertEquals(Status.CLEANUP_FAILED, lifecycle.status());
        final var delete = step(lifecycle, "delete account");
        assertEquals(Status.FAILED, delete.status());
        assertTrue(String.valueOf(delete.message()).contains("could not be deleted"), String.valueOf(delete.message()));
    }

    @Test
    void anOverdraftThatSucceedsFailsTheStepAndStillCleansUp() {
        final var economy = new FakeEconomy(true);
        economy.overdraft = true;
        final var lifecycle = run(economy).stream()
                .filter(report -> report.scenario().equals("account lifecycle")).findFirst().orElseThrow();
        assertEquals(Status.FAILED, lifecycle.status());
        assertEquals(Status.FAILED, step(lifecycle, "withdraw more than the balance").status());
        assertEquals(Status.PASSED, step(lifecycle, "delete account").status());
        assertEquals(Set.of(PLAYER), economy.balances.keySet());
    }

    @Test
    void declaresTheImpactOfEachScenario() {
        final var impacts = EconomyScenarios.create(SUBJECT, new FakeEconomy(true), players).stream()
                .collect(Collectors.toMap(Scenario::name, Scenario::impact));
        assertEquals(Map.of(
                "currencies", Impact.READ_ONLY,
                "accounts", Impact.READ_ONLY,
                "account lifecycle", Impact.SELF_CLEANING,
                "player account", Impact.MUTATING
        ), impacts);
    }

    private List<Report> run(final FakeEconomy economy) {
        economy.balances.put(PLAYER, STARTING);
        EconomyScenarios.create(SUBJECT, economy, players).forEach(diagnostics::register);
        return diagnostics.run(Selection.subject(SUBJECT), RunOptions.defaults().allowMutating()).await(WAIT).reports();
    }

    private static StepResult step(final Report report, final String name) {
        return report.steps().stream().filter(step -> step.name().equals(name)).findFirst()
                .orElseThrow(() -> new AssertionError("No step " + name + " in " + report));
    }

    private static final class FakeEconomy implements EconomyController, AccountCreation, AccountDeletion {
        final Map<UUID, BigDecimal> balances = new ConcurrentHashMap<>();
        final boolean canDelete;
        volatile boolean overdraft;

        FakeEconomy(final boolean canDelete) {
            this.canDelete = canDelete;
        }

        @Override
        public Plugin getPlugin() {
            return proxy(Plugin.class, Map.of("getServer", arguments -> proxy(Server.class, Map.of("getOfflinePlayer",
                    names -> player(UUID.nameUUIDFromBytes(((String) names[0]).getBytes(StandardCharsets.UTF_8)))))));
        }

        @Override
        public String getName() {
            return "Fake";
        }

        @Override
        public Currency getDefaultCurrency() {
            return new Dollar();
        }

        @Override
        public PlayerAccount getAccount(final UUID owner) {
            return new FakeAccount(owner, this);
        }

        @Override
        public Effect<Set<PlayerAccount>> getAccounts() {
            return Effect.of(() -> balances.keySet().stream().map(this::getAccount).collect(Collectors.toSet()));
        }

        @Override
        public Effect<Boolean> createAccount(final OfflinePlayer player) {
            return Effect.of(() -> balances.putIfAbsent(player.getUniqueId(), BigDecimal.ZERO) == null);
        }

        @Override
        public Effect<Boolean> deleteAccount(final UUID owner) {
            return Effect.of(() -> canDelete && balances.remove(owner) != null);
        }
    }

    private static Player player(final UUID id) {
        return proxy(Player.class, Map.of("getUniqueId", arguments -> id, "getName", arguments -> "Alice"));
    }

    private static <T> T proxy(final Class<T> type, final Map<String, Function<Object[], Object>> methods) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, arguments) -> {
                    final var implementation = methods.get(method.getName());
                    if (implementation != null) return implementation.apply(arguments);
                    return switch (method.getName()) {
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == arguments[0];
                        case "toString" -> "fake " + type.getSimpleName();
                        default -> throw new UnsupportedOperationException(method.getName());
                    };
                }));
    }

    private record Dollar() implements Currency {
        @Override
        public String getName() {
            return "dollar";
        }

        @Override
        public Component format(final BigDecimal amount, final Locale locale) {
            return Component.text("$" + amount);
        }

        @Override
        public OptionalInt getFractionalDigits() {
            return OptionalInt.of(2);
        }
    }

    private static final class FakeAccount extends AbstractAccount implements PlayerAccount {
        private final UUID owner;
        private final FakeEconomy economy;

        FakeAccount(final UUID owner, final FakeEconomy economy) {
            super(economy);
            this.owner = owner;
            this.economy = economy;
        }

        @Override
        public UUID getOwner() {
            return owner;
        }

        @Override
        public Effect<Boolean> exists() {
            return Effect.of(() -> economy.balances.containsKey(owner));
        }

        @Override
        protected Effect<BigDecimal> loadBalance(final Currency currency) {
            return Effect.of(() -> economy.balances.getOrDefault(owner, BigDecimal.ZERO));
        }

        @Override
        protected Effect<TransactionResult> applyDeposit(final BigDecimal amount, final Currency currency) {
            return Effect.of(() -> TransactionResult.success(currency, amount,
                    economy.balances.merge(owner, amount, BigDecimal::add)));
        }

        @Override
        protected Effect<TransactionResult> applyWithdraw(final BigDecimal amount, final Currency currency) {
            return Effect.of(() -> {
                if (!economy.overdraft && economy.balances.get(owner).compareTo(amount) < 0)
                    return TransactionResult.refused(TransactionResult.Status.INSUFFICIENT_FUNDS, currency, amount);
                return TransactionResult.success(currency, amount,
                        economy.balances.merge(owner, amount.negate(), BigDecimal::add));
            });
        }

        @Override
        protected Effect<TransactionResult> applyBalance(final BigDecimal balance, final Currency currency) {
            return Effect.of(() -> {
                economy.balances.put(owner, balance);
                return TransactionResult.success(currency, balance, balance);
            });
        }
    }
}
