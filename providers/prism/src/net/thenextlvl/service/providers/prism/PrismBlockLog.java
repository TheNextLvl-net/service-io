package net.thenextlvl.service.providers.prism;

import dev.nonswag.effect.Effect;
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
import net.thenextlvl.service.blocklog.feature.Rollback;
import net.thenextlvl.service.providers.playernames.PlayerNames;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.prism_mc.prism.api.actions.Action;
import org.prism_mc.prism.api.actions.BlockAction;
import org.prism_mc.prism.api.actions.ItemAction;
import org.prism_mc.prism.api.actions.types.ActionType;
import org.prism_mc.prism.api.activities.Activity;
import org.prism_mc.prism.api.activities.Cause;
import org.prism_mc.prism.api.containers.BlockContainer;
import org.prism_mc.prism.api.containers.Container;
import org.prism_mc.prism.api.containers.EntityContainer;
import org.prism_mc.prism.api.containers.PlayerContainer;
import org.prism_mc.prism.api.containers.StringContainer;
import org.prism_mc.prism.api.containers.TranslatableContainer;
import org.prism_mc.prism.api.services.modifications.ModificationQueueResult;
import org.prism_mc.prism.api.util.Coordinate;
import org.prism_mc.prism.paper.api.PrismPaperApi;
import org.prism_mc.prism.paper.api.activities.PaperActivity;
import org.prism_mc.prism.paper.api.activities.PaperActivityQuery;
import org.prism_mc.prism.paper.api.containers.PaperEntityContainer;

import java.time.Instant;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@NullMarked
public final class PrismBlockLog implements BlockLogController, Recording, ContainerRecording, Rollback {
    private final Plugin plugin;
    private final PrismPaperApi api;

    public PrismBlockLog(final Plugin plugin) {
        this.plugin = plugin;
        this.api = Services.find(PrismPaperApi.class).orElseThrow(() ->
                new IllegalStateException("Prism did not register its API"));
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "Prism";
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(api) ? Optional.of(type.cast(api)) : Optional.empty();
    }

    @Override
    public Effect<List<LogEntry>> lookup(final LogQuery query) {
        return Effect.fromFuture(() -> api.lookup(
                        toQuery(query, keys(query.actions())).grouped(false).limit(query.limit()).build()
                ))
                .map(activities -> activities.stream().flatMap(activity -> toEntry(activity).stream()).toList());
    }

    private static List<String> keys(final Collection<LogAction> actions) {
        return actions.stream().flatMap(action -> keys(action).stream()).toList();
    }

    private static List<String> keys(final LogAction action) {
        return switch (action) {
            case PLACE -> List.of("block-place");
            case DESTROY -> List.of("block-break");
            case DEPOSIT -> List.of("item-insert", "hopper-insert");
            case WITHDRAW -> List.of("item-remove", "hopper-remove");
        };
    }

    private static PaperActivityQuery.PaperActivityQueryBuilder<?, ?> toQuery(
            final LogQuery query, final List<String> keys
    ) {
        final var builder = PaperActivityQuery.builder();
        builder.actionTypeKeys(keys).after(Instant.now().minus(query.age()).getEpochSecond());
        if (query.player() != null) builder.causePlayerNames(List.of(PlayerNames.of(query.player())));
        final var center = query.center();
        if (center == null) return builder;
        if (query.radius() == 0) return builder.location(center);
        final var world = center.getWorld();
        builder.worldUuid(world.getUID());
        builder.boundingCoordinates(
                new Coordinate(
                        center.getBlockX() - query.radius(), world.getMinHeight(), center.getBlockZ() - query.radius()
                ),
                new Coordinate(
                        center.getBlockX() + query.radius(), world.getMaxHeight(), center.getBlockZ() + query.radius()
                )
        );
        return builder;
    }

    private static Optional<LogEntry> toEntry(final Activity activity) {
        final var world = Bukkit.getWorld(activity.worldUuid());
        if (world == null) return Optional.empty();
        final var time = Instant.ofEpochMilli(activity.timestamp());
        final var actor = toActor(activity.cause());
        final var at = activity.coordinate();
        final var location = new Location(world, at.intX(), at.intY(), at.intZ());
        final var action = toAction(activity.action().type());
        return switch (activity.action()) {
            case final BlockAction block -> blockData(block.blockContainer()).map(data ->
                    new LogEntry.Block(time, actor, action, location, activity.reversed(), data));
            case final ItemAction item ->
                    Optional.ofNullable(Material.matchMaterial(item.serializeMaterial())).map(type -> new LogEntry.Item(
                            time, actor, action, location, activity.reversed(), type, item.quantity()
                    ));
            default -> Optional.empty();
        };
    }

    private static LogAction toAction(final ActionType type) {
        for (final var action : LogAction.values()) if (keys(action).contains(type.key())) return action;
        throw new IllegalArgumentException("Prism returned an action nobody asked for: " + type.key());
    }

    /**
     * Blocks that no longer exist in this version of Minecraft are left out.
     */
    private static Optional<BlockData> blockData(final BlockContainer block) {
        try {
            final var data = block.serializeBlockData();
            final var type = block.blockNamespace() + ":" + block.blockName();
            return Optional.of(Bukkit.createBlockData(data != null && data.startsWith("[") ? type + data : type));
        } catch (final IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static Actor toActor(final Cause cause) {
        return switch (cause.container()) {
            case final PlayerContainer player -> new PlayerActor(player.uuid());
            case final StringContainer string -> Actor.named(string.value());
            case final BlockContainer block -> new NamedActor(block.blockName());
            case final EntityContainer entity -> new NamedActor(entity.serializeEntityType());
            case final TranslatableContainer translatable -> new NamedActor(name(translatable.translationKey()));
            default -> new NamedActor("unknown");
        };
    }

    /**
     * Prism only returns the translation keys of entities and blocks, such as {@code entity.minecraft.creeper}.
     */
    private static String name(final String translationKey) {
        return translationKey.substring(translationKey.lastIndexOf('.') + 1);
    }

    private static Container toContainer(final Actor actor) {
        return switch (actor) {
            case final PlayerActor player -> new PlayerContainer(PlayerNames.of(player.uniqueId()), player.uniqueId());
            case final EntityActor entity -> new PaperEntityContainer(entity.type());
            case final PluginActor plugin -> new StringContainer(plugin.plugin().getName());
            case final NamedActor named -> new StringContainer(named.name());
        };
    }

    private boolean log(final Actor actor, final Location location, final Action action) {
        return api.recordingService().addToQueue(PaperActivity.builder().action(action).location(location)
                .cause(new Cause(toContainer(actor)))
                .build());
    }

    private ActionType type(final String key) {
        return api.actionTypeRegistry()
                .actionType(key)
                .orElseThrow(() -> new IllegalStateException("Prism has no action " + key));
    }

    @Override
    public boolean logPlace(final Actor actor, final BlockState placed, final BlockState replaced) {
        return log(actor, placed.getLocation(),
                api.actionFactory().createBlockAction(type("block-place"), placed, replaced));
    }

    @Override
    public boolean logDestroy(final Actor actor, final BlockState destroyed) {
        return log(
                actor, destroyed.getLocation(), api.actionFactory().createBlockAction(type("block-break"), destroyed)
        );
    }

    @Override
    public boolean logDeposit(final Actor actor, final Location container, final ItemStack item) {
        return log(actor, container, api.actionFactory().createItemAction(type("item-insert"), item));
    }

    @Override
    public boolean logWithdraw(final Actor actor, final Location container, final ItemStack item) {
        return log(actor, container, api.actionFactory().createItemAction(type("item-remove"), item));
    }

    @Override
    public @Unmodifiable Set<LogAction> getActions() {
        return Set.of(LogAction.PLACE, LogAction.DESTROY, LogAction.WITHDRAW);
    }

    @Override
    public Effect<Integer> rollback(final LogQuery query) {
        return undoable(query).isEmpty()
                ? Effect.succeed(0)
                : Effect.fromFuture(() -> api.rollback(
                                Bukkit.getConsoleSender(), toQuery(query, undoable(query)).rollback().build()
                        ))
                        .map(PrismBlockLog::changes);
    }

    @Override
    public Effect<Integer> restore(final LogQuery query) {
        return undoable(query).isEmpty()
                ? Effect.succeed(0)
                : Effect.fromFuture(() -> api.restore(
                                Bukkit.getConsoleSender(), toQuery(query, undoable(query)).restore().build()
                        ))
                        .map(PrismBlockLog::changes);
    }

    /**
     * Prism counts changes as partial if it replaced a block with air because it must not place it, such as bedrock.
     */
    private static int changes(final ModificationQueueResult result) {
        return result.applied() + result.partial();
    }

    private List<String> undoable(final LogQuery query) {
        final var actions = EnumSet.copyOf(query.actions());
        actions.retainAll(getActions());
        return keys(actions);
    }
}
