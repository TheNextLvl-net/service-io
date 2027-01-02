package net.thenextlvl.service.plugin.wrapper;

import dev.nonswag.effect.Effect;
import net.kyori.adventure.text.Component;
import net.milkbowl.vault2.chat.InfoKey;
import net.milkbowl.vault2.economy.EconomyResponse.ResponseType;
import net.milkbowl.vault2.helper.TriState;
import net.milkbowl.vault2.helper.context.Context;
import net.milkbowl.vault2.helper.subject.Subject;
import net.thenextlvl.service.economy.AbstractAccount;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.PlayerAccount;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.TransactionResult.Status;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.economy.feature.AccountCreation;
import net.thenextlvl.service.permission.feature.GroupMember;
import net.thenextlvl.service.permission.feature.Inheritance;
import net.thenextlvl.service.permission.feature.Metadata;
import net.thenextlvl.service.permission.feature.Prefixes;
import net.thenextlvl.service.plugin.Fakes;
import net.thenextlvl.service.plugin.MemoryPermissions;
import net.thenextlvl.service.plugin.wrapper.service.PermissionUnlockedServiceWrapper;
import net.thenextlvl.service.plugin.wrapper.service.VaultUnlockedEconomyServiceWrapper;
import net.thenextlvl.service.plugin.wrapper.vaultunlocked.ChatUnlockedServiceWrapper;
import org.bukkit.OfflinePlayer;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Offers a controller on VaultUnlocked, and wraps what is offered in a controller again.
 */
@NullMarked
class VaultUnlockedBridgeTest {
    private final World nether = Fakes.world("nether");
    private final OfflinePlayer alice = Fakes.player("Alice");
    private final OfflinePlayer bob = Fakes.player("Bob");
    private final Server plain = Fakes.server(List.of(nether), alice, bob);
    private final Server server = Fakes.fake(Server.class, "server", Map.of("getPlayer", arguments -> null,
            // jpm-ignore lint/suspicious/ObsoleteApiUsage: see docs/adr/0001-legacy-world-identification.md
            "getWorld", arguments -> plain.getWorld((String) arguments[0]),
            "getOfflinePlayer", arguments -> plain.getOfflinePlayer((UUID) arguments[0])));
    private final Plugin plugin = Fakes.plugin("Bridge", server);
    private final Subject player = Subject.player(alice.getUniqueId(), "Alice");

    private final MemoryPermissions memory = new MemoryPermissions(plugin);
    private final net.thenextlvl.service.plugin.wrapper.vaultunlocked.PermissionUnlockedServiceWrapper permission =
            new net.thenextlvl.service.plugin.wrapper.vaultunlocked.PermissionUnlockedServiceWrapper(memory, plugin);
    private final ChatUnlockedServiceWrapper chat = new ChatUnlockedServiceWrapper(memory, plugin);

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        Fakes.setServer(server);
    }

    @AfterEach
    void tearDown() throws ReflectiveOperationException {
        Fakes.setServer(null);
    }

    @Test
    void offersPermissions() {
        assertEquals(TriState.UNDEFINED, permission.has(Context.GLOBAL, player, "fly"));
        assertTrue(permission.setPermission(Context.GLOBAL, player, "fly", TriState.FALSE));
        assertEquals(TriState.FALSE, permission.has(Context.GLOBAL, player, "fly"));
        assertEquals(TriState.FALSE, permission.hasAsync(Context.GLOBAL, player, "fly").join());
        assertTrue(permission.setPermission(new Context("nether"), player, "portal", TriState.TRUE));
        assertEquals(TriState.UNDEFINED, permission.has(Context.GLOBAL, player, "portal"));
        assertEquals(TriState.TRUE, permission.has(new Context("nether"), player, "portal"));
        assertTrue(permission.setPermission(Context.GLOBAL, player, "fly", TriState.UNDEFINED));
        assertEquals(TriState.UNDEFINED, permission.has(Context.GLOBAL, player, "fly"));
        assertFalse(
                permission.setTransientPermission(Context.GLOBAL, player, "fly", TriState.TRUE), "the player is offline"
        );
    }

    @Test
    void offersGroups() {
        await(memory.createGroup(memory.getGroup("vip")));
        await(memory.createGroup(memory.getGroup("member")));
        final var vip = Subject.group("vip");
        assertFalse(permission.inGroup(Context.GLOBAL, player));
        assertTrue(permission.addGroup(Context.GLOBAL, player, "vip"));
        assertFalse(permission.addGroup(Context.GLOBAL, player, "unknown"));
        assertTrue(permission.inGroup(Context.GLOBAL, player, "vip"));
        assertEquals("vip", permission.primaryGroup(Context.GLOBAL, player));
        assertArrayEquals(new String[]{"vip"}, permission.getGroups(Context.GLOBAL, player));
        assertTrue(permission.addGroup(Context.GLOBAL, vip, "member"));
        assertArrayEquals(new String[]{"member"}, permission.getGroups(Context.GLOBAL, vip));
        assertTrue(permission.groupSetPermission(Context.GLOBAL, "vip", "fly", TriState.TRUE));
        assertEquals(TriState.TRUE, permission.groupHas(Context.GLOBAL, "vip", "fly"));

        final var other = Subject.player(bob.getUniqueId(), "Bob");
        assertTrue(permission.copyGroups(Context.GLOBAL, player, other));
        assertTrue(permission.copyPermissions(Context.GLOBAL, vip, other, false));
        assertTrue(permission.inGroup(Context.GLOBAL, other, "vip"));
        assertEquals(TriState.TRUE, permission.has(Context.GLOBAL, other, "fly"));
    }

    @Test
    void offersPrefixesAndMetadata() {
        assertEquals(Optional.empty(), chat.getPrefix(Context.GLOBAL, player));
        assertTrue(chat.setPrefix(Context.GLOBAL, player, "[A] "));
        assertEquals(Optional.of("[A] "), chat.getPrefixAsync(Context.GLOBAL, player).join());
        assertTrue(chat.setPrefix(Context.GLOBAL, player, ""));
        assertEquals(Optional.empty(), chat.getPrefix(Context.GLOBAL, player));

        assertTrue(chat.set(Context.GLOBAL, player, InfoKey.intKey("homes"), 3));
        assertEquals(3, chat.getOrDefault(Context.GLOBAL, player, InfoKey.intKey("homes"), 1));
        assertEquals(1, chat.getOrDefault(Context.GLOBAL, player, InfoKey.intKey("warps"), 1));
        assertEquals(Optional.of("3"), chat.get(Context.GLOBAL, player, InfoKey.stringKey("homes")));
    }

    @Test
    void wrapsPermissionsAndPrefixes() {
        await(memory.createGroup(memory.getGroup("vip")));
        await(memory.createGroup(memory.getGroup("member")));
        final var controller = new PermissionUnlockedServiceWrapper("Bridge", () -> permission, () -> chat, plugin);
        final var user = controller.getUser(alice.getUniqueId());
        assertTrue(await(user.setPermission("fly", false)));
        assertEquals(net.kyori.adventure.util.TriState.FALSE, await(user.checkPermission("fly")));
        assertTrue(await(user.in(nether).addPermission("portal")));
        assertEquals(Map.of("portal", true), await(memory.getUser(alice).in(nether).getPermissions()));

        final var member = user.require(GroupMember.class);
        assertEquals(Optional.empty(), await(member.getPrimaryGroup()));
        assertTrue(await(member.addGroup("vip")));
        assertEquals(Set.of("vip"), await(member.getGroups()));
        assertEquals(Optional.of("vip"), await(member.getPrimaryGroup()));
        final var group = controller.getGroup("vip");
        assertTrue(await(group.exists()));
        assertFalse(await(controller.getGroup("unknown").exists()));
        assertTrue(await(group.require(Inheritance.class).addParent("member")));
        assertEquals(Set.of("member"), await(group.require(Inheritance.class).getParents()));

        final var prefixes = user.require(Prefixes.class);
        assertTrue(await(prefixes.setPrefix("[A] ")));
        assertEquals(Optional.of("[A] "), await(prefixes.getPrefix()));
        assertTrue(await(prefixes.setPrefix(null)));
        assertEquals(Optional.empty(), await(prefixes.getPrefix()));
        assertTrue(await(user.require(Metadata.class).setMetadata("homes", "3")));
        assertEquals(Optional.of("3"), await(user.require(Metadata.class).getMetadata("homes")));

        final var withoutChat = new PermissionUnlockedServiceWrapper("Bridge", () -> permission, () -> null, plugin);
        assertFalse(withoutChat.getUser(alice.getUniqueId()).hasFeature(Prefixes.class));
    }

    @Test
    void offersAndWrapsAnAsynchronousEconomy() {
        final var coins = new Coins(plugin);
        final var offered = new net.thenextlvl.service.plugin.wrapper.vaultunlocked.VaultUnlockedEconomyServiceWrapper(
                coins, plugin
        );
        assertTrue(offered.supportsAsync());
        final var async = offered.async().orElseThrow();
        assertFalse(async.deposit("Test", alice.getUniqueId(), BigDecimal.TEN).join().transactionSuccess());
        assertTrue(async.createAccount(alice.getUniqueId(), "Alice", true).join());
        assertTrue(async.createAccount(bob.getUniqueId(), "Bob", true).join());
        assertTrue(async.set("Test", alice.getUniqueId(), BigDecimal.TEN).join().transactionSuccess());
        final var transfer = async.transfer("Test", alice.getUniqueId(), bob.getUniqueId(), new BigDecimal(4)).join();
        assertEquals(Optional.of(new BigDecimal(6)), transfer.balance(alice.getUniqueId()));
        assertEquals(Optional.of(new BigDecimal(4)), transfer.balance(bob.getUniqueId()));
        assertFalse(async.withdraw("Test", alice.getUniqueId(), BigDecimal.TEN).join().transactionSuccess());
        assertFalse(
                async.deposit("Test", alice.getUniqueId(), "world", "gems", BigDecimal.TEN).join().transactionSuccess()
        );
        assertTrue(async.canWithdraw("Test", alice.getUniqueId(), new BigDecimal(6)).join().transactionSuccess());
        assertFalse(offered.canWithdraw("Test", alice.getUniqueId(), BigDecimal.TEN).transactionSuccess());
        assertEquals(ResponseType.SUCCESS,
                offered.transfer("Test", bob.getUniqueId(), alice.getUniqueId(), new BigDecimal(4)).type());

        final var wrapped = new VaultUnlockedEconomyServiceWrapper(offered, plugin);
        final var account = wrapped.getAccount(alice.getUniqueId());
        assertTrue(await(account.exists()));
        assertEquals(BigDecimal.TEN, await(account.getBalance()));
        final var results = await(
                Effect.all(IntStream.range(0, 30).mapToObj(ignored -> account.withdraw(BigDecimal.ONE)).toList())
        );
        assertEquals(10, results.stream().filter(TransactionResult::successful).count());
        assertEquals(20, results.stream().filter(result -> result.status() == Status.INSUFFICIENT_FUNDS).count());
        assertEquals(0, await(account.getBalance()).signum());
        assertTrue(await(account.setBalance(BigDecimal.TWO)).successful());
        assertEquals(BigDecimal.TWO, await(account.getBalance()));
        assertEquals(
                Status.ACCOUNT_NOT_FOUND, await(wrapped.getAccount(UUID.randomUUID()).deposit(BigDecimal.ONE)).status()
        );
    }

    private static <T> T await(final Effect<T> effect) {
        return effect.await(Duration.ofSeconds(5));
    }

    private record Coin() implements Currency {
        @Override
        public String getName() {
            return "coins";
        }

        @Override
        public OptionalInt getFractionalDigits() {
            return OptionalInt.of(0);
        }

        @Override
        public Component format(final BigDecimal amount, final Locale locale) {
            return Component.text(amount + " coins");
        }
    }

    /**
     * An economy in memory that works on another thread.
     */
    private static final class Coins implements EconomyController, AccountCreation {
        private final Map<UUID, BigDecimal> balances = new ConcurrentHashMap<>();
        private final Plugin plugin;

        private Coins(final Plugin plugin) {
            this.plugin = plugin;
        }

        @Override
        public Plugin getPlugin() {
            return plugin;
        }

        @Override
        public String getName() {
            return "Coins";
        }

        @Override
        public Currency getDefaultCurrency() {
            return new Coin();
        }

        @Override
        public PlayerAccount getAccount(final UUID owner) {
            return new Account(owner);
        }

        @Override
        public Effect<Boolean> createAccount(final OfflinePlayer player) {
            return Effect.async(() -> balances.putIfAbsent(player.getUniqueId(), BigDecimal.ZERO) == null);
        }

        private final class Account extends AbstractAccount implements PlayerAccount {
            private final UUID owner;

            private Account(final UUID owner) {
                super(Coins.this);
                this.owner = owner;
            }

            @Override
            public UUID getOwner() {
                return owner;
            }

            @Override
            public Effect<Boolean> exists() {
                return Effect.async(() -> balances.containsKey(owner));
            }

            @Override
            protected Effect<BigDecimal> loadBalance(final Currency currency) {
                return Effect.async(() -> balances.getOrDefault(owner, BigDecimal.ZERO));
            }

            @Override
            protected Effect<TransactionResult> applyDeposit(final BigDecimal amount, final Currency currency) {
                return change(amount, amount, currency);
            }

            @Override
            protected Effect<TransactionResult> applyWithdraw(final BigDecimal amount, final Currency currency) {
                return change(amount, amount.negate(), currency);
            }

            @Override
            protected Effect<TransactionResult> applyBalance(final BigDecimal balance, final Currency currency) {
                return Effect.async(() -> balances.replace(owner, balance) != null
                        ? TransactionResult.success(currency, balance, balance)
                        : TransactionResult.refused(Status.ACCOUNT_NOT_FOUND, currency, balance));
            }

            private Effect<TransactionResult> change(
                    final BigDecimal amount, final BigDecimal difference, final Currency currency
            ) {
                return Effect.async(() -> {
                    synchronized (balances) {
                        final var before = balances.get(owner);
                        if (before == null)
                            return TransactionResult.refused(Status.ACCOUNT_NOT_FOUND, currency, amount);
                        final var after = before.add(difference);
                        if (after.signum() < 0)
                            return TransactionResult.refused(Status.INSUFFICIENT_FUNDS, currency, amount);
                        balances.put(owner, after);
                        return TransactionResult.success(currency, amount, after);
                    }
                });
            }
        }
    }
}
