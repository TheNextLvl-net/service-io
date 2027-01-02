package net.thenextlvl.service.diagnostics;

import dev.nonswag.effect.Effect;
import net.thenextlvl.diagnostics.Expect;
import net.thenextlvl.diagnostics.Key;
import net.thenextlvl.diagnostics.Requirement;
import net.thenextlvl.diagnostics.Scenario;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.blocklog.Actor;
import net.thenextlvl.service.blocklog.BlockLogController;
import net.thenextlvl.service.blocklog.LogAction;
import net.thenextlvl.service.blocklog.LogEntry;
import net.thenextlvl.service.blocklog.LogQuery;
import net.thenextlvl.service.blocklog.NamedActor;
import net.thenextlvl.service.blocklog.PluginActor;
import net.thenextlvl.service.blocklog.feature.ContainerRecording;
import net.thenextlvl.service.blocklog.feature.Recording;
import net.thenextlvl.service.blocklog.feature.Rollback;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

final class BlockLogScenarios {
    private static final Key<BlockState> BEFORE = Key.of("block before the test");
    private static final Key<Location> LOCATION = Key.of("location");
    private static final int ABOVE_BEDROCK = 8;
    private static final int ROLLBACK_DISTANCE = 4;
    private static final Duration AGE = Duration.ofSeconds(30);
    private static final Duration POLL = Duration.ofMillis(250);
    private static final Actor ACTOR = new NamedActor(Checks.VALUE);

    private BlockLogScenarios() {
    }

    static @Unmodifiable List<Scenario> create(
            final String subject, final BlockLogController controller, final Supplier<? extends List<World>> worlds
    ) {
        final var hidden = Checks.hidden(worlds, ABOVE_BEDROCK);
        final var scenarios = new ArrayList<Scenario>();
        scenarios.add(lookup(subject, controller, hidden));
        controller.getFeature(Recording.class).ifPresent(recording ->
                scenarios.add(recording(subject, controller, recording, hidden)));
        controller.getFeature(ContainerRecording.class).ifPresent(recording ->
                scenarios.add(containerRecording(subject, controller, recording, hidden)));
        controller.getFeature(Recording.class).ifPresent(recording -> controller.getFeature(Rollback.class)
                .ifPresent(rollback ->
                        scenarios.add(rollback(subject, controller, recording, rollback, hidden))));
        return List.copyOf(scenarios);
    }

    private static Scenario lookup(
            final String subject, final BlockLogController controller, final Requirement<Location> hidden
    ) {
        return Scenario.builder(subject, "lookup")
                .description("Looks for changes around the spawn point of the first world")
                .readOnly()
                .requires(hidden)
                .step("look up", scope -> {
                    final var query = LogQuery.around(scope.get(hidden), 5, Duration.ofDays(1)).withLimit(20);
                    return controller.lookup(query).tap(entries -> {
                        Expect.that(
                                entries.size() <= query.limit(), entries.size() + " entries are more than the limit"
                        );
                        for (var i = 1; i < entries.size(); i++)
                            Expect.that(!entries.get(i).time().isAfter(entries.get(i - 1).time()),
                                    "the entries are not sorted, newest first");
                        scope.note(entries.size() + " entries");
                    });
                })
                .build();
    }

    private static Scenario recording(
            final String subject, final BlockLogController controller,
            final Recording recording, final Requirement<Location> hidden
    ) {
        return Scenario.builder(subject, "log blocks")
                .description(
                        "Logs blocks that were never placed below the spawn point of the first world and looks them up"
                )
                .mutating()
                .requires(hidden)
                .step("log", scope -> Effect.on(PaperEffects.region(scope.get(hidden)), () -> {
                    final var block = state(scope.get(hidden), Material.OAK_LOG);
                    Expect.that(recording.logPlace(ACTOR, block, state(scope.get(hidden), Material.AIR)),
                            "logPlace returned false");
                    Expect.that(recording.logDestroy(ACTOR, block), "logDestroy returned false");
                    return true;
                }))
                .step("placed block is logged", scope -> logged(controller, scope.get(hidden), LogAction.PLACE,
                        entry -> isBlock(entry, Material.OAK_LOG)))
                .step("destroyed block is logged", scope -> logged(controller, scope.get(hidden), LogAction.DESTROY,
                        entry -> isBlock(entry, Material.OAK_LOG)))
                .build();
    }

    private static Scenario containerRecording(
            final String subject, final BlockLogController controller,
            final ContainerRecording recording, final Requirement<Location> hidden
    ) {
        return Scenario.builder(subject, "log items")
                .description(
                        "Logs items that were never moved below the spawn point of the first world and looks them up"
                )
                .mutating()
                .requires(hidden)
                .step("log", scope -> Effect.on(PaperEffects.region(scope.get(hidden)), () -> {
                    final var item = ItemStack.of(Material.DIAMOND, 3);
                    Expect.that(recording.logDeposit(ACTOR, scope.get(hidden), item), "logDeposit returned false");
                    Expect.that(recording.logWithdraw(ACTOR, scope.get(hidden), item), "logWithdraw returned false");
                    return true;
                }))
                .step("deposited item is logged",
                        scope -> logged(controller, scope.get(hidden), LogAction.DEPOSIT, BlockLogScenarios::isItem))
                .step("withdrawn item is logged",
                        scope -> logged(controller, scope.get(hidden), LogAction.WITHDRAW, BlockLogScenarios::isItem))
                .build();
    }

    private static Scenario rollback(
            final String subject, final BlockLogController controller, final Recording recording,
            final Rollback rollback, final Requirement<Location> hidden
    ) {
        final var actor = new PluginActor(controller.getPlugin());
        return Scenario.builder(subject, "rollback")
                .description("Places a block below the spawn point of the first world, and rolls back and restores it "
                        + "if nobody else changed something around it in the last " + AGE.toSeconds() + " seconds")
                .mutating()
                .requires(hidden)
                .setup("find a location", LOCATION,
                        scope -> Effect.succeed(scope.get(hidden).clone().add(ROLLBACK_DISTANCE, 0, 0)))
                .setup("remember the block", BEFORE, scope -> Effect.on(PaperEffects.region(scope.get(LOCATION)),
                        () -> scope.get(LOCATION).getBlock().getState()))
                .step("place and log a block", scope -> Effect.on(PaperEffects.region(scope.get(LOCATION)), () -> {
                    final var block = scope.get(LOCATION).getBlock();
                    block.setType(Material.STONE, false);
                    final var replaced = block.getState();
                    block.setType(Material.GOLD_BLOCK, false);
                    return recording.logPlace(actor, block.getState(), replaced);
                }))
                .step("wait until it is logged", scope -> logged(controller, scope.get(LOCATION), LogAction.PLACE,
                        entry -> isBlock(entry, Material.GOLD_BLOCK) && !entry.rolledBack()))
                .step("nobody else changed something", scope -> controller.lookup(query(scope.get(LOCATION)))
                        .tap(entries -> Expect.that(entries.stream().allMatch(entry -> entry.actor().equals(actor)),
                                "a rollback would undo changes of others")))
                .step("rollback", scope -> rollback.rollback(query(scope.get(LOCATION)))
                        .tap(changes -> Expect.that(changes > 0, "nothing was rolled back"))
                        .andThen(type(scope.get(LOCATION), Material.STONE)))
                .step("entry is rolled back", scope -> logged(controller, scope.get(LOCATION), LogAction.PLACE,
                        entry -> isBlock(entry, Material.GOLD_BLOCK) && entry.rolledBack()))
                .step("restore", scope -> rollback.restore(query(scope.get(LOCATION)))
                        .tap(changes -> Expect.that(changes > 0, "nothing was restored"))
                        .andThen(type(scope.get(LOCATION), Material.GOLD_BLOCK)))
                .cleanup("put the block back", BEFORE, before -> Effect.on(PaperEffects.region(before.getLocation()),
                        () -> before.update(true, false)))
                .build();
    }

    private static LogQuery query(final Location location) {
        return LogQuery.around(location, 1, AGE).withActions(LogAction.PLACE, LogAction.DESTROY);
    }

    private static BlockState state(final Location location, final Material type) {
        return type.createBlockData().createBlockState().copy(location);
    }

    private static boolean isBlock(final LogEntry entry, final Material type) {
        return entry instanceof final LogEntry.Block block && block.block().getMaterial() == type;
    }

    private static boolean isItem(final LogEntry entry) {
        return entry instanceof final LogEntry.Item item && item.item() == Material.DIAMOND && item.amount() == 3
                && entry.actor().equals(ACTOR);
    }

    /**
     * Block logs write in the background, so this looks until the entry is there or the step times out.
     */
    private static Effect<LogEntry> logged(
            final BlockLogController controller, final Location location,
            final LogAction action, final Predicate<LogEntry> expected
    ) {
        return until(controller.lookup(LogQuery.at(location, AGE).withActions(action)), entries -> entries.stream()
                .filter(entry -> entry.action() == action && entry.location().equals(location.toBlockLocation()))
                .filter(expected).findFirst().orElse(null));
    }

    private static Effect<Material> type(final Location location, final Material expected) {
        return until(Effect.on(PaperEffects.region(location), () -> location.getBlock().getType()),
                type -> type == expected ? type : null);
    }

    private static <T, R> Effect<R> until(final Effect<T> effect, final Function<T, @Nullable R> result) {
        return effect.flatMap(value -> {
            final var found = result.apply(value);
            return found != null
                    ? Effect.succeed(found)
                    : Effect.sleep(POLL).andThen(Effect.defer(() -> until(effect, result)));
        });
    }
}
