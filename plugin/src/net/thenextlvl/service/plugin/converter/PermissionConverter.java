package net.thenextlvl.service.plugin.converter;

import dev.nonswag.effect.Effect;
import net.thenextlvl.service.permission.Group;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.PermissionHolder;
import net.thenextlvl.service.permission.User;
import net.thenextlvl.service.permission.feature.GroupManagement;
import net.thenextlvl.service.permission.feature.GroupMember;
import net.thenextlvl.service.permission.feature.Groups;
import net.thenextlvl.service.permission.feature.Inheritance;
import net.thenextlvl.service.permission.feature.PrefixPriorities;
import net.thenextlvl.service.permission.feature.Prefixes;
import net.thenextlvl.service.permission.feature.Weight;
import net.thenextlvl.service.plugin.wrapper.Holders;
import net.thenextlvl.service.providers.temporary.TemporaryData;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Creates the groups first, then fills them, then converts the players, because a group has to exist before another
 * group inherits it or a player joins it.
 */
final class PermissionConverter extends PlayerConverter<PermissionController> {
    public PermissionConverter(
            final Plugin plugin, final PermissionController source, final PermissionController target
    ) {
        super(plugin, source, target);
    }

    @Override
    public Effect<@Nullable Void> convert() {
        return groups(source).flatMap(groups -> {
            if (!groups.isEmpty() && !target.hasFeature(Groups.class))
                report.block(target.getName() + " does not support groups, but there are " + groups.size());
            if (Holders.hasPrefixes(source) && !Holders.hasPrefixes(target))
                report.block(target.getName() + " does not support prefixes and suffixes");
            if (report.isBlocked()) return Effect.succeed(null);
            return isolateAll(groups, group -> "group " + describe(group), this::create)
                    .flatMap(ignored -> isolateAll(groups, group -> "group " + describe(group), this::convert))
                    .flatMap(ignored -> super.convert());
        });
    }

    @CheckReturnValue
    @Contract(pure = true)
    private Effect<?> create(final Group group) {
        final var created = counterpart(group);
        return created.exists().flatMap(exists -> exists
                ? Effect.succeed(false)
                : target.getFeature(GroupManagement.class)
                        .map(management -> management.createGroup(created))
                        .orElseGet(() -> Effect.fail(
                                new UnsupportedOperationException(target.getName() + " cannot create groups")
                        )));
    }

    @CheckReturnValue
    @Contract(pure = true)
    private Effect<?> convert(final Group group) {
        final var which = " of group " + describe(group);
        final var weight = group.getFeature(Weight.class).map(Weight::getWeight)
                .orElseGet(() -> Effect.succeed(OptionalInt.empty()))
                .flatMap(value -> value.isEmpty()
                        ? Effect.succeed(true)
                        : counterpart(group).getFeature(Weight.class)
                                .map(feature -> set("Weight " + value.getAsInt() + which,
                                        feature.setWeight(value.getAsInt()), feature.getWeight().map(value::equals)))
                                .orElseGet(() -> lost("Weight " + value.getAsInt() + which)));
        final var permanent = group instanceof final TemporaryData<?> temporary
                && temporary.permanent() instanceof final Group without
                ? without
                : group;
        return scopes(permanent, Group::in, Group::getWorld, this::groupData)
                .flatMap(data -> sequence(data.stream()
                        .map(entry -> write(
                                counterpart(entry.holder()), entry.data(), " of group " + describe(entry.holder())
                        ))
                        .toList()))
                .flatMap(ignored -> weight)
                .flatMap(ignored -> reportTemporary(group, Group::in, Group::getWorld, which));
    }

    @Override
    public Effect<@Nullable Void> convert(final OfflinePlayer player) {
        final var user = source.getUser(player);
        final var from = user instanceof final TemporaryData<?> temporary
                && temporary.permanent() instanceof final User without
                ? without
                : user;
        final var to = target.getUser(player);
        return scopes(from, User::in, User::getWorld, this::userData)
                .flatMap(data -> sequence(data.stream().map(entry -> {
                    final var scoped = entry.holder().getWorld().map(to::in).orElse(to);
                    final var who = " of player " + describe(player)
                            + entry.holder().getWorld().map(world -> " in world " + world.key()).orElse("");
                    return write(scoped, entry.data(), who);
                }).toList()))
                .flatMap(ignored -> from.getFeature(GroupMember.class).map(GroupMember::getPrimaryGroup)
                        .orElseGet(() -> Effect.succeed(Optional.empty())))
                .flatMap(primary -> primary.map(group -> primaryGroup(to, group, player))
                        .orElseGet(() -> Effect.succeed(true)))
                .flatMap(ignored -> reportTemporary(user, User::in, User::getWorld, " of player " + describe(player)))
                .map(ignored -> null);
    }

    /**
     * Records a warning for everything of a holder that expires. It is not converted, because it would become permanent.
     */
    @CheckReturnValue
    @Contract(pure = true)
    private <H extends PermissionHolder> Effect<?> reportTemporary(
            final H holder, final BiFunction<H, World, H> in,
            final Function<H, Optional<World>> world, final String which
    ) {
        final var holders = Stream.concat(Stream.of(holder), world.apply(holder).isPresent() ? Stream.empty()
                : plugin.getServer().getWorlds().stream().map(loaded -> in.apply(holder, loaded)));
        return Effect.all(holders.<Effect<Set<String>>>mapMulti((scoped, effects) -> {
            if (scoped instanceof final TemporaryData<?> temporary) effects.accept(temporary.getTemporary());
        }).toList())
                .tap(found -> found.stream().flatMap(Set::stream).distinct().sorted()
                        .forEach(name -> report.warn(name + which + " is temporary and was not converted")));
    }

    @CheckReturnValue
    @Contract(pure = true)
    private Effect<Boolean> primaryGroup(final User user, final String group, final OfflinePlayer player) {
        final var what = "Primary group '" + group + "' of player " + describe(player);
        return user.getFeature(GroupMember.class).map(member -> {
            final var present = member.getPrimaryGroup().map(current -> same(group, current));
            return present.flatMap(
                    held -> held ? Effect.succeed(true) : set(what, member.setPrimaryGroup(group), present)
            );
        }).orElseGet(() -> lost(what));
    }

    @CheckReturnValue
    @Contract(pure = true)
    private static Effect<Set<Group>> groups(final PermissionController controller) {
        return controller.getFeature(Groups.class).map(Groups::getGroups).orElseGet(() -> Effect.succeed(Set.of()));
    }

    private static boolean same(final String group, final Optional<String> other) {
        return other.filter(group::equalsIgnoreCase).isPresent();
    }

    private Group counterpart(final Group group) {
        final var counterpart = target.require(Groups.class).getGroup(group.getName());
        return group.getWorld().map(counterpart::in).orElse(counterpart);
    }

    @CheckReturnValue
    @Contract(pure = true)
    private Effect<Data> groupData(final Group group) {
        return data(group,
                group.getFeature(Inheritance.class)
                        .map(Inheritance::getParents)
                        .orElseGet(() -> Effect.succeed(Set.of())),
                Effect.succeed(Set.of()), Effect.succeed(Set.of()));
    }

    /**
     * Reads the data of a user. A provider without prefix priorities does not tell whether a prefix is inherited, so
     * one that a group of the user has too is not copied.
     */
    @CheckReturnValue
    @Contract(pure = true)
    private Effect<Data> userData(final User user) {
        final var member = user.getFeature(GroupMember.class);
        if (member.isEmpty())
            return data(user, Effect.succeed(Set.of()), Effect.succeed(Set.of()), Effect.succeed(Set.of()));
        return member.get().getGroups().flatMap(names -> {
            final var groups = names.stream().map(source.require(Groups.class)::getGroup)
                    .map(group -> user.getWorld().map(group::in).orElse(group))
                    .toList();
            return data(user, Effect.succeed(names),
                    Effect.all(groups.stream().map(group -> prefix(group, Prefixes::getPrefix)).toList())
                            .map(PermissionConverter::values),
                    Effect.all(groups.stream().map(group -> prefix(group, Prefixes::getSuffix)).toList())
                            .map(PermissionConverter::values));
        });
    }

    @CheckReturnValue
    @Contract(pure = true)
    private static Effect<Optional<String>> prefix(
            final PermissionHolder holder, final Function<Prefixes, Effect<Optional<String>>> value
    ) {
        return holder.getFeature(Prefixes.class).map(value).orElseGet(() -> Effect.succeed(Optional.empty()));
    }

    private static Set<String> values(final Collection<Optional<String>> values) {
        return values.stream().flatMap(Optional::stream).collect(Collectors.toUnmodifiableSet());
    }

    @CheckReturnValue
    @Contract(pure = true)
    private static Effect<Data> data(
            final PermissionHolder holder, final Effect<Set<String>> groups,
            final Effect<Set<String>> inheritedPrefixes, final Effect<Set<String>> inheritedSuffixes
    ) {
        final var priorities = holder.getFeature(PrefixPriorities.class);
        final var prefixes = priorities.map(PrefixPriorities::getPrefixes)
                .orElseGet(() -> single(prefix(holder, Prefixes::getPrefix), inheritedPrefixes));
        final var suffixes = priorities.map(PrefixPriorities::getSuffixes)
                .orElseGet(() -> single(prefix(holder, Prefixes::getSuffix), inheritedSuffixes));
        return groups.flatMap(names -> holder.getPermissions().flatMap(permissions ->
                prefixes.flatMap(prefix -> suffixes.map(suffix -> new Data(names, permissions, prefix, suffix)))));
    }

    @CheckReturnValue
    @Contract(pure = true)
    private static Effect<Map<Integer, String>> single(
            final Effect<Optional<String>> value, final Effect<Set<String>> inherited
    ) {
        return value.zip(inherited, (own, others) -> own.filter(found -> !others.contains(found))
                .map(found -> Map.of(0, found)).orElseGet(Map::of));
    }

    /**
     * Reads the data of a holder without a world, and for each world what is different there. A holder that is limited
     * to a world already is only read there.
     */
    @CheckReturnValue
    @Contract(pure = true)
    private <H extends PermissionHolder> Effect<List<Scoped<H>>> scopes(
            final H holder, final BiFunction<H, World, H> in,
            final Function<H, Optional<World>> world, final Function<H, Effect<Data>> reader
    ) {
        return reader.apply(holder).flatMap(global -> {
            final var worlds = world.apply(holder).isPresent()
                    ? List.<H>of()
                    : plugin.getServer().getWorlds().stream()
                            .map(loaded -> in.apply(holder, loaded))
                            .filter(scoped -> world.apply(scoped).isPresent())
                            .toList();
            return Effect.all(worlds.stream().map(reader).toList()).map(data -> {
                final var scopes = new ArrayList<Scoped<H>>();
                scopes.add(new Scoped<>(holder, global));
                for (var i = 0; i < worlds.size(); i++)
                    scopes.add(new Scoped<>(worlds.get(i), data.get(i).without(global)));
                return List.copyOf(scopes);
            });
        });
    }

    @CheckReturnValue
    @Contract(pure = true)
    private Effect<?> write(final PermissionHolder holder, final Data data, final String which) {
        final var changes = new ArrayList<Effect<Boolean>>();
        data.groups().forEach(group -> changes.add(join(holder, group, which)));
        data.permissions().forEach((permission, value) -> changes.add(set(
                "Permission " + permission + "=" + value + which,
                holder.setPermission(permission, value),
                holder.getPermissions().map(permissions -> value.equals(permissions.get(permission)))
        )));
        final var priorities = holder.getFeature(PrefixPriorities.class);
        priorities.ifPresentOrElse(feature -> {
            data.prefixes().forEach((priority, prefix) -> changes.add(set("Prefix '" + prefix + "'" + which,
                    feature.setPrefix(prefix, priority),
                    feature.getPrefixes().map(prefixes -> prefix.equals(prefixes.get(priority))))));
            data.suffixes().forEach((priority, suffix) -> changes.add(set("Suffix '" + suffix + "'" + which,
                    feature.setSuffix(suffix, priority),
                    feature.getSuffixes().map(suffixes -> suffix.equals(suffixes.get(priority))))));
        }, () -> holder.getFeature(Prefixes.class).ifPresent(feature -> {
            highest(data.prefixes(), "Prefix", which).ifPresent(prefix -> changes.add(set(
                    "Prefix '" + prefix + "'" + which,
                    feature.setPrefix(prefix), feature.getPrefix().map(Optional.of(prefix)::equals)
            )));
            highest(data.suffixes(), "Suffix", which).ifPresent(suffix -> changes.add(set(
                    "Suffix '" + suffix + "'" + which,
                    feature.setSuffix(suffix), feature.getSuffix().map(Optional.of(suffix)::equals)
            )));
        }));
        return sequence(changes);
    }

    @CheckReturnValue
    @Contract(pure = true)
    private Effect<Boolean> join(final PermissionHolder holder, final String group, final String which) {
        return switch (holder) {
            case final User user -> {
                final var member = user.require(GroupMember.class);
                yield set("Group membership '" + group + "'" + which, member.addGroup(group), member.inGroup(group));
            }
            default -> holder.getFeature(Inheritance.class)
                    .map(inheritance -> set("Parent group '" + group + "'" + which, inheritance.addParent(group),
                            inheritance.getParents()
                                    .map(parents -> parents.stream().anyMatch(group::equalsIgnoreCase))))
                    .orElseGet(() -> lost("Parent group '" + group + "'" + which));
        };
    }

    /**
     * Returns the value with the highest priority for a target that holds only one, and reports the others.
     */
    private Optional<String> highest(final Map<Integer, String> values, final String what, final String which) {
        final var highest = values.keySet().stream().max(Integer::compare);
        values.forEach((priority, value) -> report.expect(Objects.equals(priority, highest.orElse(null)),
                what + " '" + value + "' (priority " + priority + ")" + which + " was not set"));
        return highest.map(values::get);
    }

    /**
     * Runs a change and records a warning if it changed nothing and the target does not hold the value already.
     */
    @CheckReturnValue
    @Contract(pure = true)
    private Effect<Boolean> set(final String what, final Effect<Boolean> change, final Effect<Boolean> present) {
        return change.flatMap(changed -> changed ? Effect.succeed(true) : present)
                .recover(UnsupportedOperationException.class, unsupported -> false)
                .tap(held -> report.expect(held, what + " was not set"));
    }

    @CheckReturnValue
    @Contract(pure = true)
    private Effect<Boolean> lost(final String what) {
        return Effect.of(() -> {
            report.expect(false, what + " was not set");
            return false;
        });
    }

    @CheckReturnValue
    @Contract(pure = true)
    private static Effect<Boolean> sequence(final List<? extends Effect<?>> effects) {
        Effect<Boolean> all = Effect.succeed(true);
        for (final var effect : effects) all = all.flatMap(ignored -> effect.map(done -> true));
        return all;
    }

    private static String describe(final Group group) {
        return "'" + group.getName() + "'" + group.getWorld().map(world -> " in world " + world.key()).orElse("");
    }

    private record Scoped<H>(H holder, Data data) {
    }

    /**
     * What a user or a group has of its own.
     *
     * @param groups      the groups a user is in, or the parents of a group
     * @param permissions the permissions, {@code false} for denied ones
     * @param prefixes    the prefixes by their priority
     * @param suffixes    the suffixes by their priority
     */
    private record Data(
            Set<String> groups, Map<String, Boolean> permissions, Map<Integer, String> prefixes,
            Map<Integer, String> suffixes
    ) {
        private Data without(final Data other) {
            return new Data(
                    groups.stream()
                            .filter(group -> !other.groups.contains(group))
                            .collect(Collectors.toUnmodifiableSet()),
                    without(permissions, other.permissions), without(prefixes, other.prefixes),
                    without(suffixes, other.suffixes)
            );
        }

        private static <K, V> Map<K, V> without(final Map<K, V> values, final Map<K, V> others) {
            return values.entrySet().stream().filter(entry -> !entry.getValue().equals(others.get(entry.getKey())))
                    .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
        }
    }
}
