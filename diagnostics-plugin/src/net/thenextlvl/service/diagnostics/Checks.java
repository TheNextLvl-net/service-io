package net.thenextlvl.service.diagnostics;

import dev.nonswag.effect.Effect;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.util.TriState;
import net.thenextlvl.diagnostics.Availability;
import net.thenextlvl.diagnostics.Expect;
import net.thenextlvl.diagnostics.Requirement;
import net.thenextlvl.diagnostics.Scope;
import net.thenextlvl.service.permission.PermissionHolder;
import net.thenextlvl.service.permission.feature.Metadata;
import net.thenextlvl.service.permission.feature.PrefixPriorities;
import net.thenextlvl.service.permission.feature.Prefixes;
import org.bukkit.Location;
import org.bukkit.World;
import org.jspecify.annotations.Nullable;

import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

/**
 * Checks and descriptions the built-in scenarios share.
 */
final class Checks {
    static final String PERMISSION = "service.io.test";
    static final String INFO_NODE = "service.io.test";
    static final String VALUE = "service-io-test";
    static final int PRIORITY = 73_519;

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

    /**
     * Returns a holder after checking that {@link #PERMISSION} is not set, so that a scenario never overwrites or
     * removes a real permission.
     */
    static <H extends PermissionHolder> Effect<H> unusedPermission(final H holder) {
        return permission(holder, TriState.NOT_SET, "before the test").map(ignored -> holder);
    }

    /**
     * Adds, denies and removes {@link #PERMISSION}; check first that it is unused with
     * {@link #unusedPermission(PermissionHolder)}. Vault cannot deny permissions, which is not a problem.
     */
    static Effect<?> permissions(final Scope scope, final PermissionHolder holder) {
        return changes(holder.addPermission(PERMISSION), "addPermission")
                .andThen(permission(holder, TriState.TRUE, "after adding"))
                .andThen(holder.addPermission(PERMISSION).tap(changed ->
                        Expect.that(!changed, "addPermission returned true for a permission that is set")))
                .andThen(holder.setPermission(PERMISSION, false).map(Optional::of)
                        .recover(UnsupportedOperationException.class, unsupported -> Optional.empty())
                        .flatMap(denied -> {
                            if (denied.isEmpty()) {
                                scope.note("cannot deny permissions");
                                return Effect.succeed(TriState.TRUE);
                            }
                            Expect.that(denied.get(), "setPermission(false) returned false");
                            return permission(holder, TriState.FALSE, "after denying");
                        }))
                .andThen(changes(holder.removePermission(PERMISSION), "removePermission"))
                .andThen(permission(holder, TriState.NOT_SET, "after removing"));
    }

    /**
     * Removes {@link #PERMISSION} if a failed run left it behind.
     */
    static Effect<?> removePermission(final PermissionHolder holder) {
        return holder.checkPermission(PERMISSION)
                .flatMap(
                        state -> state == TriState.NOT_SET ? Effect.succeed(true) : holder.removePermission(PERMISSION)
                )
                .andThen(permission(holder, TriState.NOT_SET, "after cleaning up"));
    }

    /**
     * Vault answers only yes or no, so a permission that is not set can read as denied.
     */
    private static Effect<TriState> permission(
            final PermissionHolder holder, final TriState expected, final String when
    ) {
        return holder.checkPermission(PERMISSION).tap(state -> Expect.that(
                expected == TriState.TRUE ? state == expected : state != TriState.TRUE,
                "checkPermission('" + PERMISSION + "') is " + state + " instead of " + expected + " " + when
        ));
    }

    /**
     * Returns the metadata after checking that {@link #INFO_NODE} is not set, so that a scenario never overwrites or
     * removes a real value.
     */
    static Effect<Metadata> unusedMetadata(final PermissionHolder holder) {
        final var metadata = holder.require(Metadata.class);
        return metadata(metadata, null, "before the test").map(ignored -> metadata);
    }

    /**
     * Sets, replaces and removes {@link #INFO_NODE}.
     */
    static Effect<?> metadata(final Metadata metadata) {
        return changes(metadata.setMetadata(INFO_NODE, "hello"), "setMetadata")
                .andThen(metadata(metadata, "hello", "after setting it"))
                .andThen(changes(metadata.setMetadata(INFO_NODE, "42"), "setMetadata"))
                .andThen(metadata(metadata, "42", "after replacing it"))
                .andThen(metadata.setMetadata(INFO_NODE, "42").tap(changed ->
                        Expect.that(!changed, "setMetadata returned true for a value that is set")))
                .andThen(changes(metadata.setMetadata(INFO_NODE, null), "setMetadata(null)"))
                .andThen(metadata(metadata, null, "after removing it"));
    }

    /**
     * Removes {@link #INFO_NODE} if a failed run left it behind.
     */
    static Effect<?> removeMetadata(final Metadata metadata) {
        return metadata.setMetadata(INFO_NODE, null).andThen(metadata(metadata, null, "after cleaning up"));
    }

    private static Effect<Optional<String>> metadata(
            final Metadata metadata, @Nullable final String expected, final String when
    ) {
        return metadata.getMetadata(INFO_NODE).tap(value ->
                Expect.equal(Optional.ofNullable(expected), value, "getMetadata('" + INFO_NODE + "') " + when));
    }

    /**
     * Sets the prefix and the suffix to {@link #VALUE} and checks what is read back.
     */
    static Effect<?> prefixes(final Scope scope, final Prefixes holder) {
        return changes(holder.setPrefix(VALUE), "setPrefix")
                .andThen(holder.getPrefix().tap(prefix -> Expect.equal(Optional.of(VALUE), prefix, "getPrefix")))
                .tap(ignored -> scope.note("cached prefix: " + describe(holder.getCachedPrefix().orElse(null))))
                .andThen(changes(holder.setSuffix(VALUE), "setSuffix"))
                .andThen(holder.getSuffix().tap(suffix -> Expect.equal(Optional.of(VALUE), suffix, "getSuffix")));
    }

    /**
     * Sets and removes a prefix and a suffix with a priority nobody uses.
     */
    static Effect<?> priorities(final PrefixPriorities priorities) {
        return changes(priorities.setPrefix(VALUE, PRIORITY), "setPrefix(priority)")
                .andThen(priorities.getPrefixes()
                        .tap(prefixes -> Expect.equal(VALUE, prefixes.get(PRIORITY), "getPrefixes")))
                .andThen(removePriorities(priorities))
                .andThen(changes(priorities.setSuffix(VALUE, PRIORITY), "setSuffix(priority)"))
                .andThen(priorities.getSuffixes()
                        .tap(suffixes -> Expect.equal(VALUE, suffixes.get(PRIORITY), "getSuffixes")))
                .andThen(removePriorities(priorities));
    }

    /**
     * Removes the prefix and the suffix that {@link #priorities(PrefixPriorities)} sets.
     */
    static Effect<?> removePriorities(final PrefixPriorities priorities) {
        return priorities.setPrefix(null, PRIORITY)
                .andThen(priorities.setSuffix(null, PRIORITY))
                .andThen(priorities.getPrefixes().zip(priorities.getSuffixes(), (prefixes, suffixes) ->
                        !prefixes.containsKey(PRIORITY) && !suffixes.containsKey(PRIORITY)))
                .tap(removed -> Expect.that(
                        removed, "the prefix or suffix with priority " + PRIORITY + " could not be removed"
                ));
    }

    /**
     * Checks that a change reports that something changed.
     */
    static Effect<Boolean> changes(final Effect<Boolean> change, final String what) {
        return change.tap(changed -> Expect.that(changed, what + " returned false"));
    }

    /**
     * Checks that a change reports that nothing changed.
     */
    static Effect<Boolean> unchanged(final Effect<Boolean> change, final String what) {
        return change.tap(changed -> Expect.that(!changed, what + " returned true"));
    }

    /**
     * Provides a location at the bottom of the first world, below its spawn point, where no player sees what is created there.
     */
    static Requirement<Location> hidden(final Supplier<? extends List<World>> worlds) {
        return hidden(worlds, 0);
    }

    /**
     * Provides a location some blocks above the bottom of the first world, below its spawn point.
     */
    static Requirement<Location> hidden(final Supplier<? extends List<World>> worlds, final int height) {
        return Requirement.of("hidden location", Effect.sync(() -> worlds.get().stream().findFirst()
                .map(world -> {
                    final var location = world.getSpawnLocation();
                    location.setY(world.getMinHeight() + height);
                    return Availability.available(location);
                })
                .orElseGet(() -> Availability.unavailable("no world is loaded"))));
    }
}
