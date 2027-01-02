package net.thenextlvl.service.diagnostics;

import dev.nonswag.effect.Effect;
import net.thenextlvl.diagnostics.Expect;
import net.thenextlvl.diagnostics.Key;
import net.thenextlvl.diagnostics.Scenario;
import net.thenextlvl.diagnostics.StepCondition;
import net.thenextlvl.service.permission.Group;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.PermissionHolder;
import net.thenextlvl.service.permission.User;
import net.thenextlvl.service.permission.feature.GroupManagement;
import net.thenextlvl.service.permission.feature.GroupMember;
import net.thenextlvl.service.permission.feature.Groups;
import net.thenextlvl.service.permission.feature.Metadata;
import net.thenextlvl.service.permission.feature.PrefixPriorities;
import net.thenextlvl.service.permission.feature.Prefixes;
import net.thenextlvl.service.permission.feature.Weight;

import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * The scenarios of a {@link PermissionController}. Groups the scenarios create have random names and are deleted again;
 * users are real players, so scenarios that change one are {@link net.thenextlvl.diagnostics.Impact#MUTATING mutating}.
 */
final class PermissionScenarios {
    private static final Key<User> USER = Key.of("user");
    private static final Key<Group> GROUP = Key.of("group");
    private static final Key<PermissionHolder> PERMISSION = Key.of("holder with the test permission");
    private static final Key<Metadata> METADATA = Key.of("metadata");
    private static final Key<PrefixPriorities> PRIORITIES = Key.of("prefix priorities");
    private static final Key<Boolean> UNPREFIXED = Key.of("whether there is no prefix and suffix");
    private static final Key<Prefixes> PREFIXED = Key.of("user without a prefix and suffix");
    private static final Key<Membership> JOINED = Key.of("membership in the group");
    private static final Key<Primary> PRIMARY = Key.of("original primary group");

    private PermissionScenarios() {
    }

    static List<Scenario> create(final String subject, final PermissionController controller, final Players players) {
        final var user = List.of(user(subject, controller, players), changes(subject, controller, players));
        final var groups = controller.getFeature(Groups.class);
        if (groups.isEmpty()) return user;
        final var listing = groups(subject, groups.get());
        return controller.getFeature(GroupManagement.class)
                .map(management -> List.of(
                        user.getFirst(), user.getLast(), listing,
                        lifecycle(subject, controller, management), membership(subject, controller, management, players)
                ))
                .orElseGet(() -> List.of(user.getFirst(), user.getLast(), listing));
    }

    private static Scenario user(final String subject, final PermissionController controller, final Players players) {
        final var player = players.requirement();
        return Scenario.builder(subject, "user")
                .description("Reads the permissions, groups, prefix and suffix of an online player")
                .readOnly()
                .requires(player)
                .step("find user", USER, scope -> Effect.of(() -> {
                    final var user = controller.getUser(scope.get(player));
                    Expect.equal(scope.get(player).getUniqueId(), user.getUniqueId(), "getUniqueId");
                    return user;
                }))
                .step("permissions", scope -> scope.get(USER)
                        .getPermissions()
                        .tap(permissions -> scope.note(permissions.size() + " permission(s)")))
                .step("check a permission", scope -> scope.get(USER).checkPermission(Checks.PERMISSION).tap(state ->
                        scope.get(USER).getCachedPermission(Checks.PERMISSION).ifPresentOrElse(
                                cached -> Expect.equal(state, cached, "getCachedPermission"),
                                () -> scope.note("the permission is not in memory")
                        )))
                .step("groups", scope -> scope.get(USER)
                        .require(GroupMember.class)
                        .getGroups()
                        .zip(scope.get(USER).require(GroupMember.class).getPrimaryGroup(), (groups, primary) -> {
                            scope.note(groups.size() + " group(s), primary group: " + primary.orElse("none"));
                            return groups;
                        })
                        .flatMap(groups -> Effect.all(groups.stream()
                                .map(group -> scope.get(USER)
                                        .require(GroupMember.class)
                                        .inGroup(group)
                                        .tap(member -> Expect.that(member, "inGroup is false for a group of the user")))
                                .toList())))
                .onlyIf(scope -> scope.get(USER).hasFeature(GroupMember.class), "there are no groups")
                .step("prefix and suffix", scope -> scope.get(USER)
                        .require(Prefixes.class)
                        .getPrefix()
                        .zip(scope.get(USER).require(Prefixes.class).getSuffix(), (prefix, suffix) -> {
                            scope.note("prefix: " + Checks.describe(prefix.orElse(null))
                                    + ", suffix: " + Checks.describe(suffix.orElse(null)));
                            scope.get(USER)
                                    .require(Prefixes.class)
                                    .getCachedPrefix()
                                    .ifPresent(cached -> Expect.equal(prefix, Optional.of(cached), "getCachedPrefix"));
                            scope.get(USER)
                                    .require(Prefixes.class)
                                    .getCachedSuffix()
                                    .ifPresent(cached -> Expect.equal(suffix, Optional.of(cached), "getCachedSuffix"));
                            return true;
                        }))
                .onlyIf(scope -> scope.get(USER).hasFeature(Prefixes.class), "there are no prefixes and suffixes")
                .build();
    }

    /**
     * Changes a real player. Their prefix and suffix are only changed if they have none, so none can be lost.
     */
    private static Scenario changes(
            final String subject, final PermissionController controller, final Players players
    ) {
        final var player = players.requirement();
        return withHolder(
                Scenario.builder(subject, "user changes")
                        .description("Changes a test permission, a test value, the prefix and the suffix of an online player and undoes it all")
                        .mutating()
                        .requires(player)
                        .setup("find user", USER, scope -> Effect.of(() -> controller.getUser(scope.get(player)))),
                USER
        )
                .step("look for a prefix and suffix", UNPREFIXED,
                        scope -> scope.get(USER).require(Prefixes.class).getPrefix()
                                .zip(scope.get(USER).require(Prefixes.class).getSuffix(),
                                        (prefix, suffix) -> prefix.isEmpty() && suffix.isEmpty()))
                .onlyIf(scope -> scope.get(USER).hasFeature(Prefixes.class), "there are no prefixes and suffixes")
                .step("claim the prefix and suffix", PREFIXED,
                        scope -> Effect.of(() -> scope.get(USER).require(Prefixes.class)))
                .onlyIf(scope -> scope.find(UNPREFIXED).orElse(false),
                        "the player has a prefix or suffix, or cannot have one")
                .step("prefix and suffix", scope -> Checks.prefixes(scope, scope.get(PREFIXED)))
                .onlyIf(scope -> scope.find(PREFIXED).isPresent(),
                        "the player has a prefix or suffix, or cannot have one")
                .cleanup("remove the prefix and suffix", PREFIXED,
                        user -> user.setPrefix(null).andThen(user.setSuffix(null))
                                .andThen(user.getPrefix().zip(
                                        user.getSuffix(), (prefix, suffix) -> prefix.isEmpty() && suffix.isEmpty()
                                ))
                                .tap(removed -> Expect.that(removed, "the prefix or suffix could not be removed")))
                .build();
    }

    private static Scenario groups(final String subject, final Groups controller) {
        return Scenario.builder(subject, "groups")
                .description("Lists the groups and looks up one that does not exist")
                .readOnly()
                .step("list groups",
                        scope -> controller.getGroups().tap(groups -> scope.note(groups.size() + " group(s)")))
                .step("unknown group", scope -> controller.getGroup(Checks.disposableName("service-io-")).exists()
                        .tap(exists -> Expect.that(!exists, "a group with a random name exists")))
                .build();
    }

    private static Scenario lifecycle(
            final String subject, final PermissionController controller, final GroupManagement management
    ) {
        return withHolder(
                disposableGroup(
                        Scenario.builder(subject, "group lifecycle")
                                .description("Creates a disposable group, changes its weight, prefix, suffix, permissions and metadata and deletes it")
                                .selfCleaning(),
                        management
                )
                        .step("group exists", scope -> scope.get(GROUP).exists().tap(exists ->
                                Expect.that(exists, "exists() is false after creating the group")))
                        .step("group is listed", scope -> management.getGroups().tap(groups -> Expect.that(
                                groups.stream().anyMatch(
                                        group -> group.getName().equalsIgnoreCase(scope.get(GROUP).getName())
                                ),
                                "getGroups() does not contain the new group"
                        )))
                        .step("create group again", scope -> management.createGroup(scope.get(GROUP)).tap(created ->
                                Expect.that(!created, "createGroup returned true for an existing group")))
                        .step("weight", scope -> {
                            final var weight = scope.get(GROUP).require(Weight.class);
                            return Checks.changes(weight.setWeight(42), "setWeight").andThen(weight.getWeight())
                                    .tap(value -> Expect.equal(OptionalInt.of(42), value, "getWeight"));
                        })
                        .onlyIf(scope -> scope.get(GROUP).hasFeature(Weight.class), "groups have no weight")
                        .step("prefix and suffix",
                                scope -> Checks.prefixes(scope, scope.get(GROUP).require(Prefixes.class)))
                        .onlyIf(scope -> scope.get(GROUP).hasFeature(Prefixes.class),
                                "there are no prefixes and suffixes"),
                GROUP
        )
                .cleanup("delete group", GROUP, group -> deleteGroup(controller, management, group))
                .cleanup("group is gone", GROUP, group -> group.exists().tap(exists ->
                        Expect.that(!exists, "group '" + group.getName() + "' exists after deleting it")))
                .build();
    }

    private static Scenario membership(
            final String subject, final PermissionController controller,
            final GroupManagement management, final Players players
    ) {
        final var player = players.requirement();
        return disposableGroup(
                Scenario.builder(subject, "group membership")
                        .description("Puts an online player into a disposable group, makes it their primary group and undoes it all")
                        .mutating()
                        .requires(player),
                management
        )
                .setup("remember the primary group", PRIMARY, scope -> {
                    final var user = controller.getUser(scope.get(player));
                    final var member = user.require(GroupMember.class);
                    return member.getPrimaryGroup().map(group -> new Primary(user, member, group));
                })
                .step("join the group", JOINED, scope -> {
                    final var membership = new Membership(scope.get(PRIMARY).member(), scope.get(GROUP).getName());
                    return Checks.changes(membership.member().addGroup(membership.group()), "addGroup")
                            .andThen(membership.member().inGroup(membership.group()))
                            .tap(member -> Expect.that(member, "inGroup is false after addGroup"))
                            .andThen(membership.member().getGroups())
                            .tap(groups -> Expect.that(groups.stream().anyMatch(membership.group()::equalsIgnoreCase),
                                    "getGroups() does not contain the group"))
                            .map(ignored -> membership);
                })
                .step("inherit a permission", scope -> scope.get(GROUP).addPermission(Checks.PERMISSION)
                        .andThen(scope.get(PRIMARY).user().hasPermission(Checks.PERMISSION))
                        .tap(granted -> Expect.that(granted, "the user does not have a permission of their group")))
                .step("make it the primary group", scope -> {
                    final var membership = scope.get(JOINED);
                    return membership.member().setPrimaryGroup(membership.group())
                            .flatMap(changed -> membership.member().getPrimaryGroup().tap(primary -> {
                                if (!changed) scope.note("the provider picks the primary group on its own");
                                else Expect.that(primary.filter(membership.group()::equalsIgnoreCase).isPresent(),
                                        "setPrimaryGroup returned true, but the primary group is " + primary);
                            }));
                })
                .step("leave the group", scope -> restore(scope.get(PRIMARY)).andThen(leave(scope.get(JOINED))))
                .cleanup("restore the primary group", PRIMARY, PermissionScenarios::restore)
                .cleanup("leave the group", JOINED, PermissionScenarios::leave)
                .cleanup("delete group", GROUP, group -> deleteGroup(controller, management, group))
                .build();
    }

    /**
     * Adds the steps for what users and groups have in common, and those that undo them.
     */
    private static Scenario.Builder withHolder(
            final Scenario.Builder builder, final Key<? extends PermissionHolder> key
    ) {
        final StepCondition metadata = scope -> scope.get(key).hasFeature(Metadata.class);
        final StepCondition priorities = scope -> scope.get(key).hasFeature(PrefixPriorities.class);
        return builder
                .step("test permission is unused", PERMISSION,
                        scope -> Checks.<PermissionHolder>unusedPermission(scope.get(key)))
                .step("add, deny and remove the test permission",
                        scope -> Checks.permissions(scope, scope.get(PERMISSION)))
                .step("test value is unused", METADATA, scope -> Checks.unusedMetadata(scope.get(key)))
                .onlyIf(metadata, "there is no metadata")
                .step("set, replace and remove the test value", scope -> Checks.metadata(scope.get(METADATA)))
                .onlyIf(scope -> scope.find(METADATA).isPresent(), "there is no metadata")
                .step("test priority is unused", PRIORITIES, scope -> {
                    final var feature = scope.get(key).require(PrefixPriorities.class);
                    return feature.getPrefixes().zip(feature.getSuffixes(), (prefixes, suffixes) -> {
                        Expect.that(!prefixes.containsKey(Checks.PRIORITY) && !suffixes.containsKey(Checks.PRIORITY),
                                "there is a prefix or suffix with priority " + Checks.PRIORITY);
                        return feature;
                    });
                })
                .onlyIf(priorities, "prefixes have no priorities")
                .step("prefix and suffix with a priority", scope -> Checks.priorities(scope.get(PRIORITIES)))
                .onlyIf(scope -> scope.find(PRIORITIES).isPresent(), "prefixes have no priorities")
                .cleanup("remove the test permission", PERMISSION, Checks::removePermission)
                .cleanup("remove the test value", METADATA, Checks::removeMetadata)
                .cleanup("remove the prefix and suffix with a priority", PRIORITIES, Checks::removePriorities);
    }

    /**
     * Adds the setup that creates a group with a random name, so no real group is touched.
     */
    private static Scenario.Builder disposableGroup(
            final Scenario.Builder builder, final GroupManagement management
    ) {
        return builder.setup("create group", GROUP, scope -> {
            final var group = management.getGroup(Checks.disposableName("service-io-"));
            return Checks.changes(management.createGroup(group), "createGroup").map(ignored -> group);
        });
    }

    private static Effect<Boolean> deleteGroup(
            final PermissionController controller, final GroupManagement management, final Group group
    ) {
        return management.deleteGroup(group).tap(deleted -> Expect.that(deleted, "the disposable group '"
                + group.getName() + "' could not be deleted and remains in " + controller.getName()));
    }

    private static Effect<?> restore(final Primary original) {
        final var user = original.member();
        return user.getPrimaryGroup()
                .flatMap(primary -> primary.equals(original.group()) || original.group().isEmpty()
                        ? Effect.succeed(true)
                        : user.setPrimaryGroup(original.group().get()))
                .andThen(user.getPrimaryGroup())
                .tap(primary -> Expect.equal(original.group(), primary, "primary group after restoring it"));
    }

    private static Effect<?> leave(final Membership membership) {
        final var user = membership.member();
        return user.removeGroup(membership.group()).andThen(user.inGroup(membership.group())).tap(member ->
                Expect.that(!member, "inGroup('" + membership.group() + "') is still true after removeGroup"));
    }

    private record Primary(User user, GroupMember member, Optional<String> group) {
    }

    private record Membership(GroupMember member, String group) {
    }
}
