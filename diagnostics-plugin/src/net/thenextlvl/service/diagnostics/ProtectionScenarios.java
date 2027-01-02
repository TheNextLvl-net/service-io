package net.thenextlvl.service.diagnostics;

import dev.nonswag.effect.Effect;
import net.thenextlvl.diagnostics.Expect;
import net.thenextlvl.diagnostics.Scenario;
import net.thenextlvl.diagnostics.Scope;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.protection.Area;
import net.thenextlvl.service.protection.ProtectionController;
import net.thenextlvl.service.protection.feature.Areas;
import net.thenextlvl.service.protection.feature.Movement;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.Nullable;

import java.util.Collections;
import java.util.List;
import java.util.StringJoiner;
import java.util.function.Supplier;

final class ProtectionScenarios {
    private ProtectionScenarios() {
    }

    static @Unmodifiable List<Scenario> create(
            final String subject, final ProtectionController controller, final Players players,
            final Supplier<? extends List<World>> worlds
    ) {
        return List.of(nobody(subject, controller, worlds), player(subject, controller, players));
    }

    private static Scenario nobody(
            final String subject, final ProtectionController controller, final Supplier<? extends List<World>> worlds
    ) {
        final var hidden = Checks.hidden(worlds);
        return Scenario.builder(subject, "answers for nobody")
                .description("Asks what everyone may do below the spawn point of the first world")
                .readOnly()
                .requires(hidden)
                .step("ask everything", scope -> Effect.on(PaperEffects.region(scope.get(hidden)), () -> {
                    ask(scope, controller, null, scope.get(hidden));
                    return true;
                }))
                .build();
    }

    private static Scenario player(final String subject, final ProtectionController controller, final Players players) {
        final var requirement = players.requirement();
        return Scenario.builder(subject, "answers for a player")
                .description("Asks what an online player may do where they are")
                .readOnly()
                .requires(requirement)
                .step("ask everything", scope -> {
                    final var player = scope.get(requirement);
                    return Effect.on(PaperEffects.entity(player), () -> {
                        ask(scope, controller, player, player.getLocation());
                        scope.note("with themselves: interact: " + controller.canInteract(player, player)
                                + ", shear: " + controller.canShear(player, player)
                                + ", attack: " + controller.canAttack(player, player)
                                + ", knock back: " + controller.canKnockback(player, player));
                        return true;
                    });
                })
                .build();
    }

    private static void ask(
            final Scope scope, final ProtectionController controller,
            final @Nullable Entity entity, final Location location
    ) {
        final var answers = new StringJoiner(", ");
        final var place = controller.canPlace(entity, location);
        final var destroy = controller.canDestroy(entity, location);
        answers.add("place: " + place).add("destroy: " + destroy);
        Expect.equal(place && destroy, controller.canEdit(entity, location), "canEdit");
        answers.add("interact: " + controller.canInteract(entity, location));
        answers.add("step: " + controller.canInteractPhysical(entity, location));
        answers.add("trample: " + controller.canTrample(entity, location));
        controller.getFeature(Movement.class).ifPresent(movement -> answers
                .add("enter: " + movement.canEnter(entity, location))
                .add("leave: " + movement.canLeave(entity, location)));
        scope.note(answers.toString());
        controller.getFeature(Areas.class).ifPresent(areas -> check(scope, areas.getAreas(location)));
    }

    private static void check(final Scope scope, final List<Area> areas) {
        for (final var area : areas)
            Expect.that(Collections.disjoint(area.getOwners(), area.getMembers()),
                    "an owner of the area '" + area.getId() + "' is a member as well");
        Expect.equal(
                areas.size(), (int) areas.stream().map(Area::getId).distinct().count(), "number of different area IDs"
        );
        scope.note(areas.size() + " area(s)");
    }
}
