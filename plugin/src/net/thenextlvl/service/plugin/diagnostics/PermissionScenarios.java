package net.thenextlvl.service.plugin.diagnostics;

import net.thenextlvl.diagnostics.Expect;
import net.thenextlvl.diagnostics.Key;
import net.thenextlvl.diagnostics.Scenario;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.model.MetadataHolder;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.PermissionHolder;

import java.util.List;

/**
 * The scenarios of a {@link PermissionController}. Permission holders are real players, so every scenario that
 * changes one is {@link net.thenextlvl.diagnostics.Impact#MUTATING mutating}.
 */
final class PermissionScenarios {
    private static final Key<PermissionHolder> HOLDER = Key.of("permission holder");
    private static final Key<PermissionHolder> TOUCHED = Key.of("permission holder with the test permission");
    private static final Key<MetadataHolder> METADATA = Key.of("metadata");

    private PermissionScenarios() {
    }

    static List<Scenario> create(final String subject, final PermissionController controller, final Players players) {
        return List.of(holder(subject, controller, players), changes(subject, controller, players));
    }

    private static Scenario holder(final String subject, final PermissionController controller, final Players players) {
        final var player = players.requirement();
        return Scenario.builder(subject, "permission holder")
                .description("Loads, looks up and reads the permission holder of an online player")
                .readOnly()
                .requires(player)
                .step("load permission holder", HOLDER, scope -> controller.loadPermissionHolder(scope.get(player)))
                .check("permission holder is cached", scope ->
                        Expect.present(controller.getPermissionHolder(scope.get(player)), "getPermissionHolder"))
                .step("resolve permission holder", scope -> controller.resolvePermissionHolder(scope.get(player)))
                .check("permissions", scope -> {
                    final var holder = scope.get(HOLDER);
                    scope.note(holder.getPermissions().size() + " permission(s)");
                    scope.note("checkPermission('" + Checks.PERMISSION + "'): " + holder.checkPermission(Checks.PERMISSION));
                    scope.note("metadata: " + (holder instanceof MetadataHolder ? "supported" : "not supported"));
                })
                .build();
    }

    private static Scenario changes(final String subject, final PermissionController controller, final Players players) {
        final var player = players.requirement();
        final var noMetadata = "the permission holders of " + controller.getName() + " have no metadata";
        return Scenario.builder(subject, "permission changes")
                .description("Adds, negates and removes a test permission and an info node of an online player")
                .mutating()
                .requires(player)
                .setup("load permission holder", HOLDER, scope -> controller.loadPermissionHolder(scope.get(player)))
                .step("test permission is unused", TOUCHED, scope -> Effect.of(() -> Checks.unusedPermission(scope.get(HOLDER))))
                .check("add, negate and remove the test permission", scope -> Checks.permissions(scope, scope.get(TOUCHED)))
                .step("info node is unused", METADATA, scope -> Effect.of(() -> Checks.unusedInfoNode(scope.get(HOLDER))))
                .onlyIf(scope -> scope.get(HOLDER) instanceof MetadataHolder, noMetadata)
                .check("info nodes", scope -> Checks.infoNodes(scope.get(METADATA)))
                .onlyIf(scope -> scope.find(METADATA).isPresent(), noMetadata)
                .cleanup("remove the test permission", TOUCHED, holder -> Effect.run(() -> Checks.removePermission(holder)))
                .cleanup("remove the info node", METADATA, holder -> Effect.run(() -> Checks.removeInfoNode(holder)))
                .build();
    }
}
