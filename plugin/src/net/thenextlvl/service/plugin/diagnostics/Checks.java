package net.thenextlvl.service.plugin.diagnostics;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.util.TriState;
import net.thenextlvl.diagnostics.Expect;
import net.thenextlvl.diagnostics.Scope;
import net.thenextlvl.service.capability.Capability;
import net.thenextlvl.service.capability.CapabilityProvider;
import net.thenextlvl.service.economy.Account;
import net.thenextlvl.service.economy.TransactionResult;
import net.thenextlvl.service.economy.currency.Currency;
import net.thenextlvl.service.model.Display;
import net.thenextlvl.service.model.MetadataHolder;
import net.thenextlvl.service.permission.PermissionHolder;
import org.bukkit.World;
import org.jspecify.annotations.Nullable;

import java.math.BigDecimal;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;

/**
 * Checks and descriptions the built-in scenarios share.
 */
final class Checks {
    static final String PERMISSION = "service.io.test";
    static final String INFO_NODE = "service.io.test";
    static final String VALUE = "service-io-test";
    static final int PRIORITY = 10;

    private Checks() {
    }

    /**
     * Makes a name for disposable state that does not collide with real data or earlier runs, such as
     * {@code service-io-1a2b3c4d}.
     */
    static String disposableName(final String prefix) {
        final var bytes = new byte[4];
        ThreadLocalRandom.current().nextBytes(bytes);
        return prefix + HexFormat.of().formatHex(bytes);
    }

    static String describe(@Nullable final Object value) {
        return value == null ? "(not set)" : String.valueOf(value);
    }

    static String plain(final Component component) {
        return PlainTextComponentSerializer.plainText().serialize(component);
    }

    /**
     * Describes a world for people, by its key (see ADR 1).
     */
    static String world(@Nullable final World world, final String none) {
        return world == null ? none : world.key().asString();
    }

    static <C extends Capability> String capabilities(final CapabilityProvider<C> provider) {
        final var capabilities = provider.getCapabilities();
        if (capabilities.isEmpty()) return "none";
        return capabilities.stream().map(String::valueOf).sorted().collect(Collectors.joining(", "));
    }

    /**
     * Checks a setter against the value read back: if it reports a change, the value must be the expected one; if it
     * reports none, the value must be unchanged.
     */
    static <T> void changed(
            final Scope scope, final String what, final boolean result,
            @Nullable final T before, @Nullable final T after, @Nullable final T expected
    ) {
        if (result) {
            Expect.that(Objects.equals(after, expected), what + " returned true, but the value is "
                    + describe(after) + " instead of " + describe(expected));
            scope.note(what + ": " + describe(before) + " -> " + describe(after));
        } else {
            Expect.that(Objects.equals(after, before), what + " returned false, but the value changed from "
                    + describe(before) + " to " + describe(after));
            scope.note(what + ": returned false, value unchanged");
        }
    }

    /**
     * Checks a setter that must change the value.
     */
    static <T> void toggled(final Scope scope, final String what, @Nullable final T before, @Nullable final T after) {
        Expect.that(!Objects.equals(before, after), what + " did not change the value, it is still " + describe(after));
        scope.note(what + ": " + describe(before) + " -> " + describe(after));
    }

    static void transaction(final String what, final TransactionResult result, final Currency currency) {
        Expect.that(result.successful(), what + " failed with status " + result.status());
        Expect.equal(currency.getName(), result.currency().getName(), what + " currency");
    }

    static void deposit(final Scope scope, final Account account, final Currency currency, final int amount) {
        final var before = account.getBalance(currency);
        transaction("deposit(" + amount + ")", account.deposit(amount, currency), currency);
        Expect.equal(before.add(BigDecimal.valueOf(amount)), account.getBalance(currency), "balance after deposit(" + amount + ")");
        scope.note("balance: " + before.toPlainString() + " -> " + account.getBalance(currency).toPlainString());
    }

    static void withdraw(final Scope scope, final Account account, final Currency currency, final int amount) {
        final var before = account.getBalance(currency);
        transaction("withdraw(" + amount + ")", account.withdraw(amount, currency), currency);
        Expect.equal(before.subtract(BigDecimal.valueOf(amount)), account.getBalance(currency), "balance after withdraw(" + amount + ")");
        scope.note("balance: " + before.toPlainString() + " -> " + account.getBalance(currency).toPlainString());
    }

    static void setBalance(final Account account, final Currency currency, final int balance) {
        transaction("setBalance(" + balance + ")", account.setBalance(balance, currency), currency);
        Expect.equal(BigDecimal.valueOf(balance), account.getBalance(currency), "balance after setBalance(" + balance + ")");
    }

    static void overdraw(final Scope scope, final Account account, final Currency currency, final int amount) {
        final var before = account.getBalance(currency);
        final var result = account.withdraw(amount, currency);
        Expect.that(!result.successful(), "withdraw(" + amount + ") succeeded with a balance of "
                + before.toPlainString() + "; the balance is now " + result.balance());
        if (result.status() != TransactionResult.Status.INSUFFICIENT_FUNDS)
            scope.note("refused with " + result.status() + " instead of INSUFFICIENT_FUNDS");
        Expect.equal(before, account.getBalance(currency), "balance after the refused withdrawal");
    }

    /**
     * Adds, negates and removes {@link #PERMISSION}; check first that it is unused with
     * {@link #unusedPermission(PermissionHolder)}.
     */
    static void permissions(final Scope scope, final PermissionHolder holder) {
        scope.note(holder.getPermissions().size() + " permission(s)");
        Expect.that(holder.addPermission(PERMISSION), "addPermission('" + PERMISSION + "') returned false");
        Expect.equal(TriState.TRUE, holder.checkPermission(PERMISSION), "checkPermission('" + PERMISSION + "') after adding");
        Expect.that(holder.setPermission(PERMISSION, false), "setPermission('" + PERMISSION + "', false) returned false");
        Expect.equal(TriState.FALSE, holder.checkPermission(PERMISSION), "checkPermission('" + PERMISSION + "') after negating");
        Expect.that(holder.removePermission(PERMISSION), "removePermission('" + PERMISSION + "') returned false");
        Expect.equal(TriState.NOT_SET, holder.checkPermission(PERMISSION), "checkPermission('" + PERMISSION + "') after removing");
    }

    /**
     * Sets {@link #INFO_NODE} to values of every supported type, reads them back and removes it again.
     */
    static void infoNodes(final MetadataHolder holder) {
        Expect.that(holder.setInfoNode(INFO_NODE, "hello"), "setInfoNode('" + INFO_NODE + "', 'hello') returned false");
        Expect.that(holder.hasInfoNode(INFO_NODE), "hasInfoNode('" + INFO_NODE + "') is false after setting it");
        Expect.equal(Optional.of("hello"), holder.getInfoNode(INFO_NODE), "getInfoNode('" + INFO_NODE + "')");
        Expect.that(holder.setInfoNode(INFO_NODE, "true"), "setInfoNode('" + INFO_NODE + "', 'true') returned false");
        Expect.equal(Optional.of(true), holder.booleanInfoNode(INFO_NODE), "booleanInfoNode('" + INFO_NODE + "')");
        Expect.that(holder.setInfoNode(INFO_NODE, "42"), "setInfoNode('" + INFO_NODE + "', '42') returned false");
        Expect.equal(Optional.of(42), holder.intInfoNode(INFO_NODE), "intInfoNode('" + INFO_NODE + "')");
        Expect.that(holder.setInfoNode(INFO_NODE, "3.14"), "setInfoNode('" + INFO_NODE + "', '3.14') returned false");
        Expect.equal(Optional.of(3.14), holder.doubleInfoNode(INFO_NODE), "doubleInfoNode('" + INFO_NODE + "')");
        Expect.that(holder.removeInfoNode(INFO_NODE), "removeInfoNode('" + INFO_NODE + "') returned false");
        Expect.that(!holder.hasInfoNode(INFO_NODE), "hasInfoNode('" + INFO_NODE + "') is still true after removing it");
    }

    /**
     * Notes the display name, prefixes and suffixes.
     */
    static void describeDisplay(final Scope scope, final Display display) {
        scope.note("display name: " + describe(display.getDisplayName()));
        scope.note("prefix: " + describe(display.getPrefix()) + ", with priority " + PRIORITY + ": "
                + describe(display.getPrefix(PRIORITY)) + ", " + display.getPrefixes().size() + " prefix(es)");
        scope.note("suffix: " + describe(display.getSuffix()) + ", with priority " + PRIORITY + ": "
                + describe(display.getSuffix(PRIORITY)) + ", " + display.getSuffixes().size() + " suffix(es)");
    }

    /**
     * Sets the display name, prefixes and suffixes to {@link #VALUE} and checks what is read back. Restore them with
     * {@link DisplayValues#restore(Display)}.
     */
    static void changeDisplay(final Scope scope, final Display display) {
        final var name = display.getDisplayName().orElse(null);
        changed(scope, "setDisplayName", display.setDisplayName(VALUE), name, display.getDisplayName().orElse(null), VALUE);
        final var prefix = display.getPrefix().orElse(null);
        changed(scope, "setPrefix", display.setPrefix(VALUE), prefix, display.getPrefix().orElse(null), VALUE);
        final var prioritizedPrefix = display.getPrefix(PRIORITY).orElse(null);
        changed(scope, "setPrefix(priority)", display.setPrefix(VALUE, PRIORITY), prioritizedPrefix,
                display.getPrefix(PRIORITY).orElse(null), VALUE);
        final var suffix = display.getSuffix().orElse(null);
        changed(scope, "setSuffix", display.setSuffix(VALUE), suffix, display.getSuffix().orElse(null), VALUE);
        final var prioritizedSuffix = display.getSuffix(PRIORITY).orElse(null);
        changed(scope, "setSuffix(priority)", display.setSuffix(VALUE, PRIORITY), prioritizedSuffix,
                display.getSuffix(PRIORITY).orElse(null), VALUE);
    }

    /**
     * The display name, prefixes and suffixes of a {@link Display}, to restore them after a scenario changed them.
     */
    record DisplayValues(
            @Nullable String displayName, @Nullable String prefix, @Nullable String prioritizedPrefix,
            @Nullable String suffix, @Nullable String prioritizedSuffix
    ) {
        static DisplayValues of(final Display display) {
            return new DisplayValues(display.getDisplayName().orElse(null), display.getPrefix().orElse(null),
                    display.getPrefix(PRIORITY).orElse(null), display.getSuffix().orElse(null),
                    display.getSuffix(PRIORITY).orElse(null));
        }

        void restore(final Display display) {
            display.setDisplayName(displayName);
            display.setPrefix(prefix);
            display.setPrefix(prioritizedPrefix, PRIORITY);
            display.setSuffix(suffix);
            display.setSuffix(prioritizedSuffix, PRIORITY);
            Expect.that(equals(of(display)), "the display name, prefixes and suffixes could not be restored to "
                    + this + "; they are " + of(display));
        }
    }

    /**
     * Removes {@link #PERMISSION} if a failed run left it behind.
     */
    static void removePermission(final PermissionHolder holder) {
        if (holder.checkPermission(PERMISSION) != TriState.NOT_SET) holder.removePermission(PERMISSION);
        Expect.equal(TriState.NOT_SET, holder.checkPermission(PERMISSION), "checkPermission('" + PERMISSION + "') after cleaning up");
    }

    /**
     * Returns the holder of the metadata of an object, after checking that {@link #INFO_NODE} is not set, so that a
     * scenario never overwrites or removes a real info node.
     */
    static MetadataHolder unusedInfoNode(final Object object) {
        if (!(object instanceof final MetadataHolder holder)) throw Expect.fail("there is no metadata");
        Expect.that(!holder.hasInfoNode(INFO_NODE), "the info node '" + INFO_NODE + "' is already set");
        return holder;
    }

    /**
     * Returns a permission holder after checking that {@link #PERMISSION} is not set, so that a scenario never
     * overwrites or removes a real permission.
     */
    static <H extends PermissionHolder> H unusedPermission(final H holder) {
        Expect.equal(TriState.NOT_SET, holder.checkPermission(PERMISSION), "checkPermission('" + PERMISSION + "') before the test");
        return holder;
    }

    /**
     * Removes {@link #INFO_NODE} if a failed run left it behind.
     */
    static void removeInfoNode(final MetadataHolder holder) {
        if (holder.hasInfoNode(INFO_NODE)) holder.removeInfoNode(INFO_NODE);
        Expect.that(!holder.hasInfoNode(INFO_NODE), "the info node '" + INFO_NODE + "' could not be removed");
    }
}
