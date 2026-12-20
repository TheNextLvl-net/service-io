package net.thenextlvl.service.plugin.diagnostics;

import net.thenextlvl.diagnostics.Expect;
import net.thenextlvl.diagnostics.Key;
import net.thenextlvl.diagnostics.Scenario;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.chat.ChatController;
import net.thenextlvl.service.chat.ChatProfile;
import net.thenextlvl.service.model.MetadataHolder;

import java.util.List;

/**
 * The scenarios of a {@link ChatController}. Chat profiles belong to real players, so every scenario that changes
 * one is {@link net.thenextlvl.diagnostics.Impact#MUTATING mutating}.
 */
final class ChatScenarios {
    private static final Key<ChatProfile> PROFILE = Key.of("profile");
    private static final Key<Original> ORIGINAL = Key.of("original values");
    private static final Key<MetadataHolder> METADATA = Key.of("metadata");

    private ChatScenarios() {
    }

    static List<Scenario> create(final String subject, final ChatController controller, final Players players) {
        return List.of(profile(subject, controller, players), changes(subject, controller, players));
    }

    private static Scenario profile(final String subject, final ChatController controller, final Players players) {
        final var player = players.requirement();
        return Scenario.builder(subject, "profile")
                .description("Loads, looks up and reads the chat profile of an online player")
                .readOnly()
                .requires(player)
                .step("load profile", PROFILE, scope -> controller.loadProfile(scope.get(player)))
                .check("profile is cached", scope -> Expect.present(controller.getProfile(scope.get(player)), "getProfile"))
                .step("resolve profile", scope -> controller.resolveProfile(scope.get(player)))
                .check("profile details", scope -> {
                    final var profile = scope.get(PROFILE);
                    scope.note("name: " + Checks.describe(profile.getName().orElse(null)));
                    scope.note("primary group: " + Checks.describe(profile.getPrimaryGroup().orElse(null)));
                    scope.note("world: " + Checks.world(profile.getWorld().orElse(null), "(not set)"));
                    scope.note(profile.getGroups().size() + " group(s)");
                    Checks.describeDisplay(scope, profile);
                    scope.note("metadata: " + (profile instanceof MetadataHolder ? "supported" : "not supported"));
                })
                .build();
    }

    private static Scenario changes(final String subject, final ChatController controller, final Players players) {
        final var player = players.requirement();
        final var noMetadata = "the chat profiles of " + controller.getName() + " have no metadata";
        return Scenario.builder(subject, "profile changes")
                .description("Changes the display name, prefixes, suffixes and an info node of an online player and restores them")
                .mutating()
                .requires(player)
                .setup("load profile", PROFILE, scope -> controller.loadProfile(scope.get(player)))
                .setup("remember the current values", ORIGINAL, scope -> Effect.of(() -> {
                    final var profile = scope.get(PROFILE);
                    return new Original(profile, Checks.DisplayValues.of(profile));
                }))
                .check("display name, prefixes and suffixes", scope -> Checks.changeDisplay(scope, scope.get(PROFILE)))
                .step("info node is unused", METADATA, scope -> Effect.of(() -> Checks.unusedInfoNode(scope.get(PROFILE))))
                .onlyIf(scope -> scope.get(PROFILE) instanceof MetadataHolder, noMetadata)
                .check("info nodes", scope -> Checks.infoNodes(scope.get(METADATA)))
                .onlyIf(scope -> scope.find(METADATA).isPresent(), noMetadata)
                .cleanup("restore display name, prefixes and suffixes", ORIGINAL, original ->
                        Effect.run(() -> original.values().restore(original.profile())))
                .cleanup("remove the info node", METADATA, holder -> Effect.run(() -> Checks.removeInfoNode(holder)))
                .build();
    }

    private record Original(ChatProfile profile, Checks.DisplayValues values) {
    }
}
