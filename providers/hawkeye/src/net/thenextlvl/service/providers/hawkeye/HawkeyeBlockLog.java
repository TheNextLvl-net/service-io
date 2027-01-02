package net.thenextlvl.service.providers.hawkeye;

import dev.nonswag.effect.Effect;
import gg.moonrise.hawkeye.api.HawkeyeApi;
import gg.moonrise.hawkeye.entity.action.Action;
import gg.moonrise.hawkeye.entity.event.StoredEvent;
import gg.moonrise.hawkeye.entity.query.Area;
import gg.moonrise.hawkeye.entity.query.LookupQuery;
import gg.moonrise.hawkeye.entity.query.RollbackState;
import gg.moonrise.hawkeye.entity.query.ServerScope;
import gg.moonrise.hawkeye.entity.query.TimeWindow;
import net.thenextlvl.service.Services;
import net.thenextlvl.service.blocklog.Actor;
import net.thenextlvl.service.blocklog.BlockLogController;
import net.thenextlvl.service.blocklog.EntityActor;
import net.thenextlvl.service.blocklog.LogAction;
import net.thenextlvl.service.blocklog.LogEntry;
import net.thenextlvl.service.blocklog.LogQuery;
import net.thenextlvl.service.blocklog.NamedActor;
import net.thenextlvl.service.blocklog.PlayerActor;
import net.thenextlvl.service.blocklog.PluginActor;
import net.thenextlvl.service.blocklog.feature.ContainerRecording;
import net.thenextlvl.service.blocklog.feature.Recording;
import net.thenextlvl.service.providers.playernames.PlayerNames;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.BlockState;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Has no {@link net.thenextlvl.service.blocklog.feature.Rollback Rollback}, because Hawkeye only offers that as a
 * command.
 */
@NullMarked
public final class HawkeyeBlockLog implements BlockLogController, Recording, ContainerRecording {
    private final Plugin plugin;
    private final HawkeyeApi api;

    public HawkeyeBlockLog(final Plugin plugin) {
        this.plugin = plugin;
        this.api = Services.find(HawkeyeApi.class).orElseThrow(() ->
                new IllegalStateException("Hawkeye did not register its API"));
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "Hawkeye";
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(api) ? Optional.of(type.cast(api)) : Optional.empty();
    }

    @Override
    public Effect<List<LogEntry>> lookup(final LogQuery query) {
        return Effect.fromFuture(() -> api.lookup(toQuery(query), 0, query.limit()))
                .map(events -> events.stream().flatMap(event -> toEntry(event).stream()).toList());
    }

    private static LookupQuery toQuery(final LogQuery query) {
        final var players = query.player() != null
                ? Set.of(PlayerNames.of(query.player()).toLowerCase(Locale.ROOT))
                : Set.<String>of();
        return new LookupQuery(new ServerScope.Local(), toArea(query),
                TimeWindow.last(System.currentTimeMillis(), query.age().toMillis()), players, Set.of(),
                query.actions().stream().map(HawkeyeBlockLog::toAction).collect(Collectors.toSet()),
                Set.of(), Set.of(), RollbackState.ANY);
    }

    private static Area toArea(final LogQuery query) {
        final var center = query.center();
        if (center == null) return new Area.Everywhere();
        final var world = center.getWorld();
        final var radius = query.radius();
        if (radius == 0)
            // jpm-ignore lint/suspicious/ObsoleteApiUsage: see docs/adr/0001-legacy-world-identification.md
            return new Area.Block(world.getName(), center.getBlockX(), center.getBlockY(), center.getBlockZ());
        // jpm-ignore lint/suspicious/ObsoleteApiUsage: see docs/adr/0001-legacy-world-identification.md
        return new Area.Box(world.getName(), center.getBlockX() - radius, world.getMinHeight(),
                center.getBlockZ() - radius, center.getBlockX() + radius, world.getMaxHeight(),
                center.getBlockZ() + radius);
    }

    private static Action toAction(final LogAction action) {
        return switch (action) {
            case PLACE -> Action.BLOCK_PLACE;
            case DESTROY -> Action.BLOCK_BREAK;
            case DEPOSIT -> Action.CONTAINER_DEPOSIT;
            case WITHDRAW -> Action.CONTAINER_WITHDRAW;
        };
    }

    private static Optional<LogEntry> toEntry(final StoredEvent event) {
        // jpm-ignore lint/suspicious/ObsoleteApiUsage: see docs/adr/0001-legacy-world-identification.md
        final var world = Bukkit.getWorld(event.world());
        if (world == null) return Optional.empty();
        final var time = Instant.ofEpochMilli(event.epochMillis());
        final var location = new Location(world, event.x(), event.y(), event.z());
        final var actor = toActor(event.actor());
        return switch (event.action()) {
            case BLOCK_PLACE -> toEntry(event, time, actor, LogAction.PLACE, location);
            case BLOCK_BREAK -> toEntry(event, time, actor, LogAction.DESTROY, location);
            case CONTAINER_DEPOSIT -> toItemEntry(event, time, actor, LogAction.DEPOSIT, location);
            case CONTAINER_WITHDRAW -> toItemEntry(event, time, actor, LogAction.WITHDRAW, location);
            default -> Optional.empty();
        };
    }

    /**
     * Blocks that no longer exist in this version of Minecraft are left out.
     */
    private static Optional<LogEntry> toEntry(
            final StoredEvent event, final Instant time, final Actor actor,
            final LogAction action, final Location location
    ) {
        try {
            return Optional.of(new LogEntry.Block(
                    time, actor, action, location, event.rolledBack(), Bukkit.createBlockData(event.subject())
            ));
        } catch (final IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static Optional<LogEntry> toItemEntry(
            final StoredEvent event, final Instant time, final Actor actor,
            final LogAction action, final Location location
    ) {
        return Optional.ofNullable(Material.matchMaterial(event.subject()))
                .map(item -> new LogEntry.Item(
                        time, actor, action, location, event.rolledBack(), item, event.amount()
                ));
    }

    private static Actor toActor(final gg.moonrise.hawkeye.entity.actor.Actor actor) {
        final var player = actor.uuid();
        if (player.isPresent()) return new PlayerActor(player.get());
        return Actor.named(actor.name().startsWith("#") ? actor.name().substring(1) : actor.name());
    }

    private static gg.moonrise.hawkeye.entity.actor.Actor toActor(final Actor actor) {
        return switch (actor) {
            case final PlayerActor player ->
                    gg.moonrise.hawkeye.entity.actor.Actor.player(player.uniqueId(), PlayerNames.of(player.uniqueId()));
            case final EntityActor entity ->
                    gg.moonrise.hawkeye.entity.actor.Actor.source(entity.type().getKey().value());
            case final PluginActor plugin -> gg.moonrise.hawkeye.entity.actor.Actor.source(plugin.plugin().getName());
            case final NamedActor named -> gg.moonrise.hawkeye.entity.actor.Actor.source(named.name());
        };
    }

    @Override
    public boolean logPlace(final Actor actor, final BlockState placed, final BlockState replaced) {
        api.logPlacement(toActor(actor), replaced, placed.getBlockData());
        return true;
    }

    @Override
    public boolean logDestroy(final Actor actor, final BlockState destroyed) {
        api.logRemoval(toActor(actor), destroyed);
        return true;
    }

    @Override
    public boolean logDeposit(final Actor actor, final Location container, final ItemStack item) {
        api.logContainer(Action.CONTAINER_DEPOSIT, toActor(actor), container, item, item.getAmount());
        return true;
    }

    @Override
    public boolean logWithdraw(final Actor actor, final Location container, final ItemStack item) {
        api.logContainer(Action.CONTAINER_WITHDRAW, toActor(actor), container, item, item.getAmount());
        return true;
    }
}
