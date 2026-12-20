package net.thenextlvl.service.plugin.diagnostics;

import net.thenextlvl.diagnostics.Expect;
import net.thenextlvl.diagnostics.Key;
import net.thenextlvl.diagnostics.Scenario;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.group.Group;
import net.thenextlvl.service.group.GroupController;
import net.thenextlvl.service.group.GroupHolder;
import net.thenextlvl.service.model.MetadataHolder;

import java.util.List;
import java.util.Objects;

/**
 * The scenarios of a {@link GroupController}. Groups the scenarios create have random names and are deleted again;
 * group holders are real players, so scenarios that change one are
 * {@link net.thenextlvl.diagnostics.Impact#MUTATING mutating}.
 */
final class GroupScenarios {
    private static final Key<String> NAME = Key.of("unused group name");
    private static final Key<Group> GROUP = Key.of("group");
    private static final Key<MetadataHolder> METADATA = Key.of("metadata");
    private static final Key<GroupHolder> HOLDER = Key.of("group holder");
    private static final Key<Original> ORIGINAL = Key.of("original primary group");
    private static final Key<Membership> JOINED = Key.of("membership in the group");
    private static final Key<GroupHolder> TOUCHED = Key.of("group holder with the test permission");

    private GroupScenarios() {
    }

    static List<Scenario> create(final String subject, final GroupController controller, final Players players) {
        return List.of(groups(subject, controller), lifecycle(subject, controller),
                holder(subject, controller, players), membership(subject, controller, players));
    }

    private static Scenario groups(final String subject, final GroupController controller) {
        return Scenario.builder(subject, "groups")
                .description("Counts the cached groups and loads every group")
                .readOnly()
                .check("cached groups", scope -> scope.note(controller.getGroups().size() + " group(s) cached"))
                .step("load groups", scope -> controller.loadGroups()
                        .tap(groups -> scope.note(groups.size() + " group(s) loaded")))
                .build();
    }

    private static Scenario lifecycle(final String subject, final GroupController controller) {
        return disposableGroup(Scenario.builder(subject, "group lifecycle")
                .description("Creates a disposable group, changes its weight, display, permissions and metadata and deletes it")
                .selfCleaning(), controller)
                .check("group is cached", scope -> {
                    final var name = scope.get(NAME);
                    Expect.present(controller.getGroup(name), "getGroup(name)");
                    Expect.that(controller.getGroups().stream().anyMatch(group -> group.getName().equals(name)),
                            "getGroups() does not contain the new group");
                })
                .check("name and world", scope -> {
                    final var group = scope.get(GROUP);
                    Expect.that(group.getName().equals(scope.get(NAME)), "getName() is not the name the group was created with");
                    scope.note("world: " + Checks.world(group.getWorld().orElse(null), "(not set)"));
                })
                .check("weight", scope -> {
                    final var group = scope.get(GROUP);
                    final var before = group.getWeight().orElse(null);
                    Checks.changed(scope, "setWeight", group.setWeight(42), before, group.getWeight().orElse(null), 42);
                })
                .check("display name, prefixes and suffixes", scope -> {
                    final var group = scope.get(GROUP);
                    Checks.describeDisplay(scope, group);
                    Checks.changeDisplay(scope, group);
                })
                .check("permissions", scope -> Checks.permissions(scope, Checks.unusedPermission(scope.get(GROUP))))
                .step("info node is unused", METADATA, scope -> Effect.of(() -> Checks.unusedInfoNode(scope.get(GROUP))))
                .onlyIf(scope -> scope.get(GROUP) instanceof MetadataHolder, "the groups of " + controller.getName() + " have no metadata")
                .check("info nodes", scope -> Checks.infoNodes(scope.get(METADATA)))
                .onlyIf(scope -> scope.find(METADATA).isPresent(), "the groups of " + controller.getName() + " have no metadata")
                .step("load group", scope -> loaded(controller.loadGroup(scope.get(NAME)), "loadGroup(name)"))
                .step("resolve group", scope -> loaded(controller.resolveGroup(scope.get(NAME)), "resolveGroup(name)"))
                .cleanup("delete group", GROUP, group -> deleteGroup(controller, group))
                .cleanup("group is gone", GROUP, group -> Effect.run(() ->
                        Expect.absent(controller.getGroup(group.getName()), "group '" + group.getName() + "' after deleting it")))
                .build();
    }

    private static Scenario holder(final String subject, final GroupController controller, final Players players) {
        final var player = players.requirement();
        return Scenario.builder(subject, "group holder")
                .description("Loads, looks up and reads the group holder of an online player")
                .readOnly()
                .requires(player)
                .step("load group holder", HOLDER, scope -> controller.loadGroupHolder(scope.get(player)))
                .check("group holder is cached", scope -> Expect.present(controller.getGroupHolder(scope.get(player)), "getGroupHolder"))
                .step("resolve group holder", scope -> controller.resolveGroupHolder(scope.get(player)))
                .check("groups and permissions", scope -> {
                    final var holder = scope.get(HOLDER);
                    final var groups = holder.getGroups();
                    scope.note(groups.size() + " group(s)");
                    scope.note("primary group: " + (groups.isEmpty() ? "no groups assigned" : holder.getPrimaryGroup()));
                    scope.note(holder.getPermissions().size() + " permission(s)");
                    scope.note("metadata: " + (holder instanceof MetadataHolder ? "supported" : "not supported"));
                })
                .build();
    }

    private static Scenario membership(final String subject, final GroupController controller, final Players players) {
        final var player = players.requirement();
        final var noMetadata = "the group holders of " + controller.getName() + " have no metadata";
        return disposableGroup(Scenario.builder(subject, "group membership")
                .description("Puts an online player into a disposable group, makes it their primary group, "
                        + "changes a test permission and an info node of theirs and undoes it all")
                .mutating()
                .requires(player), controller)
                .setup("load group holder", HOLDER, scope -> controller.loadGroupHolder(scope.get(player)))
                .setup("remember the primary group", ORIGINAL, scope -> Effect.of(() -> {
                    final var holder = scope.get(HOLDER);
                    return new Original(holder, holder.getPrimaryGroup());
                }))
                .step("join the group", JOINED, scope -> Effect.of(() -> {
                    final var holder = scope.get(HOLDER);
                    final var name = scope.get(NAME);
                    Expect.that(holder.addGroup(name), "addGroup returned false");
                    Expect.that(holder.inGroup(name), "inGroup is false after addGroup");
                    return new Membership(holder, name);
                }))
                .check("make it the primary group", scope -> {
                    final var holder = scope.get(HOLDER);
                    final var before = holder.getPrimaryGroup();
                    final var name = scope.get(NAME);
                    Checks.changed(scope, "setPrimaryGroup", holder.setPrimaryGroup(name), before, holder.getPrimaryGroup(), name);
                })
                .check("restore the primary group", scope -> restorePrimaryGroup(scope.get(ORIGINAL)))
                .check("leave the group", scope -> leaveGroup(scope.get(HOLDER), scope.get(NAME)))
                .step("test permission is unused", TOUCHED, scope -> Effect.of(() -> Checks.unusedPermission(scope.get(HOLDER))))
                .check("add, negate and remove the test permission", scope -> Checks.permissions(scope, scope.get(TOUCHED)))
                .step("info node is unused", METADATA, scope -> Effect.of(() -> Checks.unusedInfoNode(scope.get(HOLDER))))
                .onlyIf(scope -> scope.get(HOLDER) instanceof MetadataHolder, noMetadata)
                .check("info nodes", scope -> Checks.infoNodes(scope.get(METADATA)))
                .onlyIf(scope -> scope.find(METADATA).isPresent(), noMetadata)
                .cleanup("restore the primary group", ORIGINAL, original -> Effect.run(() -> restorePrimaryGroup(original)))
                .cleanup("leave the group", JOINED, membership -> Effect.run(() -> {
                    if (membership.holder().inGroup(membership.group()))
                        leaveGroup(membership.holder(), membership.group());
                }))
                .cleanup("remove the test permission", TOUCHED, holder -> Effect.run(() -> Checks.removePermission(holder)))
                .cleanup("remove the info node", METADATA, holder -> Effect.run(() -> Checks.removeInfoNode(holder)))
                .cleanup("delete group", GROUP, group -> deleteGroup(controller, group))
                .build();
    }

    /**
     * Adds the setup and the step that create a group with a random name, so no real group is touched.
     */
    private static Scenario.Builder disposableGroup(final Scenario.Builder builder, final GroupController controller) {
        return builder
                .setup("pick an unused name", NAME, scope -> Effect.of(() -> {
                    final var name = Checks.disposableName("service-io-");
                    Expect.absent(controller.getGroup(name), "group with a random name");
                    return name;
                }))
                .setup("create group", GROUP, scope -> controller.createGroup(scope.get(NAME)));
    }

    private static Effect<Group> loaded(final Effect<Group> group, final String what) {
        return group.tap(found -> Expect.that(found != null, what + " found no group"));
    }

    private static Effect<Boolean> deleteGroup(final GroupController controller, final Group group) {
        return controller.deleteGroup(group).tap(deleted -> Expect.that(deleted, "the disposable group '"
                + group.getName() + "' could not be deleted and remains in " + controller.getName()));
    }

    private static void restorePrimaryGroup(final Original original) {
        final var holder = original.holder();
        if (!Objects.equals(holder.getPrimaryGroup(), original.primaryGroup()))
            holder.setPrimaryGroup(original.primaryGroup());
        Expect.equal(original.primaryGroup(), holder.getPrimaryGroup(), "primary group after restoring it");
    }

    private static void leaveGroup(final GroupHolder holder, final String name) {
        Expect.that(holder.removeGroup(name), "removeGroup('" + name + "') returned false");
        Expect.that(!holder.inGroup(name), "inGroup('" + name + "') is still true after removeGroup");
    }

    private record Original(GroupHolder holder, String primaryGroup) {
    }

    private record Membership(GroupHolder holder, String group) {
    }
}
