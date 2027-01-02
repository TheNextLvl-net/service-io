package net.thenextlvl.service.providers.coreprotect;

import dev.nonswag.effect.Effect;
import net.coreprotect.CoreProtect;
import net.coreprotect.CoreProtectAPI;
import net.coreprotect.api.BlockAction;
import net.coreprotect.api.ContainerAction;
import net.coreprotect.api.LookupOptions;
import net.coreprotect.api.result.BlockResult;
import net.coreprotect.api.result.ContainerResult;
import net.coreprotect.api.result.CoreProtectResult;
import net.thenextlvl.service.blocklog.Actor;
import net.thenextlvl.service.blocklog.BlockLogController;
import net.thenextlvl.service.blocklog.EntityActor;
import net.thenextlvl.service.blocklog.LogAction;
import net.thenextlvl.service.blocklog.LogEntry;
import net.thenextlvl.service.blocklog.LogQuery;
import net.thenextlvl.service.blocklog.NamedActor;
import net.thenextlvl.service.blocklog.PlayerActor;
import net.thenextlvl.service.blocklog.PluginActor;
import net.thenextlvl.service.blocklog.feature.Recording;
import net.thenextlvl.service.blocklog.feature.Rollback;
import net.thenextlvl.service.providers.playernames.PlayerNames;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.BlockState;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@NullMarked
public final class CoreProtectBlockLog implements BlockLogController, Recording, Rollback {
    private final Plugin plugin;

    public CoreProtectBlockLog(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "CoreProtect";
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type == CoreProtectAPI.class ? Optional.of(type.cast(api())) : Optional.empty();
    }

    private CoreProtectAPI api() {
        final var api = ((CoreProtect) plugin).getAPI();
        if (!api.isEnabled()) throw new IllegalStateException("The API of CoreProtect is disabled");
        return api;
    }

    @Override
    public Effect<List<LogEntry>> lookup(final LogQuery query) {
        return Effect.async(() -> {
            final var entries = new ArrayList<LogEntry>();
            final var blocks = blockActions(query);
            if (!blocks.isEmpty())
                for (final var result : api().blockLookup(options(query).blockActions(blocks).build()))
                    toEntry(result, query).ifPresent(entries::add);
            final var containers = containerActions(query);
            if (!containers.isEmpty())
                for (final var result : api().containerLookup(options(query).containerActions(containers).build()))
                    toEntry(result, query).ifPresent(entries::add);
            return entries.stream()
                    .sorted(Comparator.comparing(LogEntry::time).reversed())
                    .limit(query.limit())
                    .toList();
        });
    }

    private static List<BlockAction> blockActions(final LogQuery query) {
        final var actions = new ArrayList<BlockAction>();
        if (query.actions().contains(LogAction.PLACE)) actions.add(BlockAction.PLACE);
        if (query.actions().contains(LogAction.DESTROY)) actions.add(BlockAction.BREAK);
        return actions;
    }

    private static List<ContainerAction> containerActions(final LogQuery query) {
        final var actions = new ArrayList<ContainerAction>();
        if (query.actions().contains(LogAction.DEPOSIT)) actions.add(ContainerAction.ADD);
        if (query.actions().contains(LogAction.WITHDRAW)) actions.add(ContainerAction.REMOVE);
        return actions;
    }

    private static LookupOptions.Builder options(final LogQuery query) {
        final var options = LookupOptions.builder().time(seconds(query)).limit(0, query.limit());
        final var center = query.center();
        if (center != null) options.radius(center, query.radius());
        if (query.player() != null) options.user(PlayerNames.of(query.player()));
        return options;
    }

    private static int seconds(final LogQuery query) {
        return Math.clamp(query.age().toSeconds(), 1, Integer.MAX_VALUE);
    }

    private static Optional<LogEntry> toEntry(final BlockResult result, final LogQuery query) {
        // jpm-ignore lint/suspicious/ObsoleteApiUsage: see docs/adr/0001-legacy-world-identification.md
        final var world = Bukkit.getWorld(result.worldName());
        final var block = result.getBlockData();
        if (world == null || block == null) return Optional.empty();
        final var action = result.getActionId() == BlockAction.PLACE.id() ? LogAction.PLACE : LogAction.DESTROY;
        return Optional.of(new LogEntry.Block(Instant.ofEpochMilli(result.getTimestamp()), actor(result, query), action,
                new Location(world, result.getX(), result.getY(), result.getZ()), result.isRolledBack(), block));
    }

    private static Optional<LogEntry> toEntry(final ContainerResult result, final LogQuery query) {
        // jpm-ignore lint/suspicious/ObsoleteApiUsage: see docs/adr/0001-legacy-world-identification.md
        final var world = Bukkit.getWorld(result.worldName());
        final var item = result.getType();
        if (world == null || item == null) return Optional.empty();
        final var action = result.getActionId() == ContainerAction.ADD.id() ? LogAction.DEPOSIT : LogAction.WITHDRAW;
        return Optional.of(new LogEntry.Item(Instant.ofEpochMilli(result.getTimestamp()), actor(result, query), action,
                new Location(world, result.getX(), result.getY(), result.getZ()), result.isRolledBack(), item,
                result.getAmount()));
    }

    private static Actor actor(final CoreProtectResult result, final LogQuery query) {
        if (query.player() != null) return Actor.of(query.player());
        final var name = result.getPlayer();
        if (name.startsWith("#")) return Actor.named(name.substring(1));
        final var player = Bukkit.getOfflinePlayerIfCached(name);
        return player != null ? Actor.of(player) : new NamedActor(name);
    }

    /**
     * CoreProtect marks everything that is not a player with a hash.
     */
    private static String user(final Actor actor) {
        return switch (actor) {
            case final PlayerActor player -> PlayerNames.of(player.uniqueId());
            case final EntityActor entity -> "#" + entity.type().getKey().value();
            case final PluginActor plugin -> "#" + plugin.plugin().getName();
            case final NamedActor named -> "#" + named.name();
        };
    }

    /**
     * CoreProtect logs a replaced block as destroyed, right before the placed one.
     */
    @Override
    public boolean logPlace(final Actor actor, final BlockState placed, final BlockState replaced) {
        if (!replaced.getType().isAir()) logDestroy(actor, replaced);
        return api().logPlacement(user(actor), placed);
    }

    @Override
    public boolean logDestroy(final Actor actor, final BlockState destroyed) {
        return api().logRemoval(user(actor), destroyed);
    }

    @Override
    public @Unmodifiable Set<LogAction> getActions() {
        return Set.of(LogAction.PLACE, LogAction.DESTROY);
    }

    @Override
    public Effect<Integer> rollback(final LogQuery query) {
        return change(query, CoreProtectAPI::performRollback);
    }

    @Override
    public Effect<Integer> restore(final LogQuery query) {
        return change(query, CoreProtectAPI::performRestore);
    }

    /**
     * CoreProtect applies a query with a location but without a radius to the whole world.
     */
    private Effect<Integer> change(final LogQuery query, final Change change) {
        if (query.center() != null && query.radius() == 0) return Effect.fail(
                new UnsupportedOperationException("CoreProtect needs a radius of at least one block")
        );
        final var actions = blockActions(query).stream().map(BlockAction::id).toList();
        if (actions.isEmpty()) return Effect.succeed(0);
        return Effect.async(() -> {
            final var users = query.player() != null ? List.of(PlayerNames.of(query.player())) : List.<String>of();
            final var changes = change.apply(api(), seconds(query), users, List.of(), List.of(), List.of(), actions,
                    query.radius(), query.center());
            if (changes == null) throw new IllegalStateException("CoreProtect refused the query");
            return changes.size();
        });
    }

    @FunctionalInterface
    private interface Change {
        @Nullable List<String[]> apply(
                CoreProtectAPI api, int time, List<String> users, List<String> excludedUsers,
                List<Object> blocks, List<Object> excludedBlocks, List<Integer> actions, int radius,
                @Nullable Location location
        );
    }
}
