package net.thenextlvl.service.plugin.diagnostics;

import net.kyori.adventure.text.Component;
import net.thenextlvl.diagnostics.Diagnostics;
import net.thenextlvl.diagnostics.Impact;
import net.thenextlvl.diagnostics.Report;
import net.thenextlvl.diagnostics.RunOptions;
import net.thenextlvl.diagnostics.Scenario;
import net.thenextlvl.diagnostics.Selection;
import net.thenextlvl.diagnostics.Status;
import net.thenextlvl.diagnostics.StepResult;
import net.thenextlvl.effect.Context;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.effect.EffectRuntime;
import net.thenextlvl.service.economy.Account;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.currency.CurrencyController;
import net.thenextlvl.service.economy.currency.CurrencyData;
import org.bukkit.World;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EconomyScenariosTest {
    private static final Duration WAIT = Duration.ofSeconds(10);
    private static final String SUBJECT = "economy: Fake";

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
        assertEquals(3, reports.size());
        reports.forEach(report -> assertEquals(Status.PASSED, report.status(), report::toString));
        assertTrue(economy.accounts.isEmpty(), "the disposable account was left behind");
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
        assertTrue(economy.accounts.isEmpty());
    }

    @Test
    void declaresTheImpactOfEachScenario() {
        final var impacts = EconomyScenarios.create(SUBJECT, new FakeEconomy(true).proxy()).stream()
                .collect(Collectors.toMap(Scenario::name, Scenario::impact));
        assertEquals(Map.of(
                "currencies", Impact.READ_ONLY,
                "accounts", Impact.READ_ONLY,
                "account lifecycle", Impact.SELF_CLEANING
        ), impacts);
    }

    private List<Report> run(final FakeEconomy economy) {
        EconomyScenarios.create(SUBJECT, economy.proxy()).forEach(diagnostics::register);
        return diagnostics.run(Selection.subject(SUBJECT), RunOptions.defaults()).await(WAIT).reports();
    }

    private static StepResult step(final Report report, final String name) {
        return report.steps().stream().filter(step -> step.name().equals(name)).findFirst()
                .orElseThrow(() -> new AssertionError("No step " + name + " in " + report));
    }

    private static final class FakeEconomy {
        final Map<UUID, FakeAccount> accounts = new ConcurrentHashMap<>();
        final Currency currency = currency();
        final boolean canDelete;
        volatile boolean overdraft;

        FakeEconomy(final boolean canDelete) {
            this.canDelete = canDelete;
        }

        EconomyController proxy() {
            final var currencies = (CurrencyController) Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class<?>[]{CurrencyController.class}, (proxy, method, arguments) -> switch (method.getName()) {
                        case "getDefaultCurrency" -> currency;
                        case "getCurrency" ->
                                Optional.of(currency).filter(found -> found.getName().equals(arguments[0]));
                        case "currencyExists" -> currency.getName().equals(arguments[0]);
                        case "getCurrencies" -> Stream.of(currency);
                        default -> standard(proxy, method.getName(), arguments);
                    });
            return (EconomyController) Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class<?>[]{EconomyController.class}, (proxy, method, arguments) -> switch (method.getName()) {
                        case "getName" -> "Fake";
                        case "getCapabilities" -> Set.of();
                        case "hasCapability" -> false;
                        case "getCurrencyController" -> currencies;
                        case "getAccounts" -> Set.copyOf(accounts.values());
                        case "loadAccounts" -> Effect.succeed(Set.<Account>copyOf(accounts.values()));
                        case "getAccount" -> Optional.<Account>ofNullable(accounts.get(owner(arguments[0])));
                        case "loadAccount", "resolveAccount" ->
                                Effect.of(() -> Optional.<Account>ofNullable(accounts.get(owner(arguments[0]))));
                        case "createAccount" -> Effect.of(() -> {
                            final var account = new FakeAccount(owner(arguments[0]), this);
                            accounts.put(account.getOwner(), account);
                            return (Account) account;
                        });
                        case "deleteAccount" ->
                                Effect.of(() -> canDelete && accounts.remove(owner(arguments[0])) != null);
                        default -> standard(proxy, method.getName(), arguments);
                    });
        }

        private static UUID owner(final Object argument) {
            return argument instanceof final Account account ? account.getOwner() : (UUID) argument;
        }

        private static Object standard(final Object proxy, final String method, final Object[] arguments) {
            return switch (method) {
                case "hashCode" -> System.identityHashCode(proxy);
                case "equals" -> proxy == arguments[0];
                case "toString" -> "fake";
                default -> throw new UnsupportedOperationException(method);
            };
        }

        private static Currency currency() {
            final var data = CurrencyData.of("dollar", Component.text("$"), 2);
            return (Currency) Proxy.newProxyInstance(Currency.class.getClassLoader(),
                    new Class<?>[]{Currency.class}, (proxy, method, arguments) -> switch (method.getName()) {
                        case "getName" -> "dollar";
                        case "getSymbol" -> Component.text("$");
                        case "getFractionalDigits" -> OptionalInt.of(2);
                        case "getDisplayNameSingular", "getDisplayNamePlural" -> Optional.empty();
                        case "toData" -> data;
                        case "format" -> Component.text("$" + arguments[0]);
                        default -> standard(proxy, method.getName(), arguments);
                    });
        }
    }

    private static final class FakeAccount implements Account {
        private final UUID owner;
        private final FakeEconomy economy;
        private BigDecimal balance = BigDecimal.ZERO;

        FakeAccount(final UUID owner, final FakeEconomy economy) {
            this.owner = owner;
            this.economy = economy;
        }

        @Override
        public UUID getOwner() {
            return owner;
        }

        @Override
        public Optional<World> getWorld() {
            return Optional.empty();
        }

        @Override
        public synchronized BigDecimal getBalance(final Currency currency) {
            return balance;
        }

        @Override
        public synchronized TransactionResult deposit(final Number amount, final Currency currency) {
            balance = balance.add(new BigDecimal(amount.toString()));
            return new TransactionResult(currency, amount, balance, TransactionResult.Status.SUCCESS);
        }

        @Override
        public synchronized TransactionResult withdraw(final Number amount, final Currency currency) {
            final var value = new BigDecimal(amount.toString());
            if (!economy.overdraft && balance.compareTo(value) < 0)
                return new TransactionResult(currency, amount, balance, TransactionResult.Status.INSUFFICIENT_FUNDS);
            balance = balance.subtract(value);
            return new TransactionResult(currency, amount, balance, TransactionResult.Status.SUCCESS);
        }

        @Override
        public synchronized TransactionResult setBalance(final Number balance, final Currency currency) {
            this.balance = new BigDecimal(balance.toString());
            return new TransactionResult(currency, balance, this.balance, TransactionResult.Status.SUCCESS);
        }

        @Override
        public boolean canHold(final Currency currency) {
            return true;
        }
    }
}
