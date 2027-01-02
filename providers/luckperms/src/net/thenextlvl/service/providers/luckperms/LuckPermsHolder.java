package net.thenextlvl.service.providers.luckperms;

import dev.nonswag.effect.Effect;
import net.kyori.adventure.util.TriState;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.cacheddata.CachedMetaData;
import net.luckperms.api.context.ImmutableContextSet;
import net.luckperms.api.node.Node;
import net.luckperms.api.node.NodeType;
import net.luckperms.api.node.types.InheritanceNode;
import net.luckperms.api.node.types.PermissionNode;
import net.luckperms.api.node.types.PrefixNode;
import net.luckperms.api.node.types.SuffixNode;
import net.luckperms.api.query.QueryOptions;
import net.thenextlvl.service.permission.PermissionHolder;
import net.thenextlvl.service.permission.feature.Metadata;
import net.thenextlvl.service.permission.feature.PrefixPriorities;
import net.thenextlvl.service.providers.temporary.TemporaryData;
import org.bukkit.World;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * A user or group of LuckPerms.
 * <p>
 * Changes of the same holder run one after another and complete once they are saved: LuckPerms stores each save as the
 * difference to the previous one and does not order overlapping saves. A holder that is in memory is not loaded again,
 * because that would replace it with what is stored.
 *
 * @param <H> the type of the holder in LuckPerms
 */
@NullMarked
abstract class LuckPermsHolder<H extends net.luckperms.api.model.PermissionHolder>
        implements PermissionHolder, Metadata, PrefixPriorities {
    private static final int PRIORITY_STEP = 10;

    protected final LuckPermsPermissionController controller;
    protected final LuckPerms luckPerms;
    protected final @Nullable World world;
    protected final boolean permanent;

    /**
     * Creates the holder.
     *
     * @param controller the controller
     * @param world      the world, or {@code null} for all of them
     * @param permanent  whether to leave out nodes that expire, see {@link TemporaryData#permanent()}
     */
    protected LuckPermsHolder(
            final LuckPermsPermissionController controller, @Nullable final World world, final boolean permanent
    ) {
        this.controller = controller;
        this.luckPerms = controller.luckPerms();
        this.world = world;
        this.permanent = permanent;
    }

    /**
     * Identifies the holder among all users and groups.
     */
    protected abstract Object key();

    protected abstract Optional<H> cached();

    @CheckReturnValue
    @Contract(pure = true)
    protected abstract Effect<Optional<H>> load();

    @CheckReturnValue
    @Contract(pure = true)
    protected abstract Effect<?> save(H holder);

    /**
     * Reads from the holder, which is loaded if it is not in memory.
     *
     * @return the value, or empty if the holder does not exist
     */
    @CheckReturnValue
    @Contract(pure = true)
    protected final <T> Effect<Optional<T>> read(final Function<? super H, ? extends T> reader) {
        return Effect.defer(() -> {
            final var cached = cached();
            return cached.isPresent() ? Effect.succeed(cached) : controller.locks().run(key(), load());
        }).map(holder -> holder.map(reader));
    }

    /**
     * Changes the holder and saves it if something changed.
     *
     * @param change changes the holder and returns whether something changed
     */
    @CheckReturnValue
    @Contract(pure = true)
    protected final Effect<Boolean> change(final Predicate<? super H> change) {
        return controller.locks().run(key(), Effect.defer(() -> {
            final var cached = cached();
            return cached.isPresent() ? Effect.succeed(cached) : load();
        }).flatMap(loaded -> {
            if (loaded.isEmpty() || !change.test(loaded.get())) return Effect.succeed(false);
            return save(loaded.get()).map(saved -> true);
        }).uninterruptible());
    }

    /**
     * Returns the context in which changes apply.
     */
    protected final ImmutableContextSet context() {
        // jpm-ignore lint/suspicious/ObsoleteApiUsage: see docs/adr/0001-legacy-world-identification.md
        return world != null ? ImmutableContextSet.of("world", world.getName()) : ImmutableContextSet.empty();
    }

    /**
     * Returns the options that select what applies to the holder: in the selected world, or right now.
     */
    protected final QueryOptions options(final H holder) {
        if (world == null) return holder.getQueryOptions();
        return QueryOptions.contextual(scope());
    }

    private ImmutableContextSet scope() {
        return ImmutableContextSet.builder()
                .addAll(luckPerms.getContextManager().getStaticContext())
                .addAll(context())
                .build();
    }

    /**
     * Returns the holder's own nodes of a type that apply on this server in the selected world, or in every world,
     * those with the most specific contexts first. Transient nodes are left out, because they are never saved: LuckPerms
     * adds one for each permission another plugin gives a player while they are online.
     */
    protected final <T extends Node> Stream<T> own(final H holder, final NodeType<T> type) {
        return own(holder)
                .filter(type::matches)
                .map(type::cast)
                .filter(node -> !permanent || !node.hasExpiry())
                .sorted(Comparator.comparingInt((T node) -> node.getContexts().size()).reversed());
    }

    private Stream<Node> own(final H holder) {
        final var scope = scope();
        return holder.data().toCollection().stream()
                .filter(node -> !node.hasExpired() && node.getContexts().isSatisfiedBy(scope));
    }

    protected final Effect<Set<String>> temporary() {
        return read(holder -> own(holder)
                .filter(Node::hasExpiry)
                .flatMap(node -> switch (node) {
                    case final PermissionNode permission -> Stream.of("Permission " + permission.getPermission());
                    case final InheritanceNode group -> Stream.of("Group '" + group.getGroupName() + "'");
                    case final PrefixNode prefix -> Stream.of("Prefix '" + prefix.getMetaValue() + "'");
                    case final SuffixNode suffix -> Stream.of("Suffix '" + suffix.getMetaValue() + "'");
                    default -> Stream.empty();
                })
                .collect(Collectors.toUnmodifiableSet()))
                .map(names -> names.orElseGet(Set::of));
    }

    protected final @Unmodifiable Set<String> groups(final H holder) {
        return own(holder, NodeType.INHERITANCE)
                .filter(Node::getValue)
                .map(InheritanceNode::getGroupName)
                .collect(Collectors.toUnmodifiableSet());
    }

    protected final Effect<Boolean> join(final String group) {
        return controller.getGroup(group).exists().flatMap(exists -> exists
                ? setPermission(InheritanceNode.builder(group).build().getKey(), true)
                : Effect.succeed(false));
    }

    protected final Effect<Boolean> leave(final String group) {
        return removePermission(InheritanceNode.builder(group).build().getKey());
    }

    private CachedMetaData meta(final H holder) {
        return holder.getCachedData().getMetaData(options(holder));
    }

    private TriState check(final H holder, final String permission) {
        return switch (holder.getCachedData().getPermissionData(options(holder)).checkPermission(permission)) {
            case TRUE -> TriState.TRUE;
            case FALSE -> TriState.FALSE;
            case UNDEFINED -> TriState.NOT_SET;
        };
    }

    @Override
    public Optional<World> getWorld() {
        return Optional.ofNullable(world);
    }

    @Override
    public Effect<TriState> checkPermission(final String permission) {
        return read(holder -> check(holder, permission)).map(state -> state.orElse(TriState.NOT_SET));
    }

    @Override
    public Optional<TriState> getCachedPermission(final String permission) {
        return cached().map(holder -> check(holder, permission));
    }

    @Override
    public Effect<Map<String, Boolean>> getPermissions() {
        return read(holder -> own(holder, NodeType.PERMISSION)
                .collect(Collectors.toUnmodifiableMap(Node::getKey, Node::getValue, (first, second) -> first)))
                .map(permissions -> permissions.orElseGet(Map::of));
    }

    @Override
    public Effect<Boolean> setPermission(final String permission, final boolean value) {
        return change(holder -> {
            final var filter = Nodes.permission(permission);
            if (Nodes.has(holder, context(), filter.and(node -> node.getValue() == value))) return false;
            return Nodes.replace(
                    holder, context(), filter, Node.builder(permission).value(value).context(context()).build()
            );
        });
    }

    @Override
    public Effect<Boolean> removePermission(final String permission) {
        return change(holder -> Nodes.remove(holder, context(), Nodes.permission(permission)));
    }

    @Override
    public Effect<Optional<String>> getPrefix() {
        return read(holder -> prefix(meta(holder).getPrefix())).map(prefix -> prefix.flatMap(Function.identity()));
    }

    @Override
    public Optional<String> getCachedPrefix() {
        return cached().flatMap(holder -> prefix(meta(holder).getPrefix()));
    }

    /**
     * {@inheritDoc}
     * <p>
     * The new prefix gets a higher priority than the inherited ones, so that it applies.
     */
    @Override
    public Effect<Boolean> setPrefix(@Nullable final String prefix) {
        return change(holder -> replaceAll(holder, NodeType.PREFIX::matches, prefix,
                () -> meta(holder).getPrefixes().keySet(), () -> meta(holder).getPrefix(),
                (value, priority) -> PrefixNode.builder(value, priority).context(context()).build()));
    }

    @Override
    public Effect<Optional<String>> getSuffix() {
        return read(holder -> prefix(meta(holder).getSuffix())).map(suffix -> suffix.flatMap(Function.identity()));
    }

    @Override
    public Optional<String> getCachedSuffix() {
        return cached().flatMap(holder -> prefix(meta(holder).getSuffix()));
    }

    /**
     * {@inheritDoc}
     * <p>
     * The new suffix gets a higher priority than the inherited ones, so that it applies.
     */
    @Override
    public Effect<Boolean> setSuffix(@Nullable final String suffix) {
        return change(holder -> replaceAll(holder, NodeType.SUFFIX::matches, suffix,
                () -> meta(holder).getSuffixes().keySet(), () -> meta(holder).getSuffix(),
                (value, priority) -> SuffixNode.builder(value, priority).context(context()).build()));
    }

    @Override
    public Effect<Map<Integer, String>> getPrefixes() {
        return read(holder -> own(holder, NodeType.PREFIX)
                .collect(Collectors.toUnmodifiableMap(
                        PrefixNode::getPriority, PrefixNode::getMetaValue, (first, second) -> first
                )))
                .map(prefixes -> prefixes.orElseGet(Map::of));
    }

    @Override
    public Effect<Boolean> setPrefix(@Nullable final String prefix, final int priority) {
        return change(holder -> set(holder, Nodes.prefix(priority),
                prefix != null ? PrefixNode.builder(prefix, priority).context(context()).build() : null));
    }

    @Override
    public Effect<Map<Integer, String>> getSuffixes() {
        return read(holder -> own(holder, NodeType.SUFFIX)
                .collect(Collectors.toUnmodifiableMap(
                        SuffixNode::getPriority, SuffixNode::getMetaValue, (first, second) -> first
                )))
                .map(suffixes -> suffixes.orElseGet(Map::of));
    }

    @Override
    public Effect<Boolean> setSuffix(@Nullable final String suffix, final int priority) {
        return change(holder -> set(holder, Nodes.suffix(priority),
                suffix != null ? SuffixNode.builder(suffix, priority).context(context()).build() : null));
    }

    @Override
    public Effect<Optional<String>> getMetadata(final String key) {
        return read(holder -> Optional.ofNullable(meta(holder).getMetaValue(key)))
                .map(value -> value.flatMap(Function.identity()));
    }

    @Override
    public Effect<Boolean> setMetadata(final String key, @Nullable final String value) {
        return change(holder -> set(holder, Nodes.meta(key), value != null ? Nodes.meta(key, value, context()) : null));
    }

    private static Optional<String> prefix(@Nullable final String prefix) {
        return Optional.ofNullable(prefix).filter(value -> !value.isEmpty());
    }

    /**
     * Replaces the nodes that match the filter with the given one, or removes them.
     *
     * @return whether something changed
     */
    protected final boolean set(final H holder, final Predicate<Node> filter, @Nullable final Node node) {
        if (node == null) return Nodes.remove(holder, context(), filter);
        if (Nodes.has(holder, context(), node::equals)) return false;
        return Nodes.replace(holder, context(), filter, node);
    }

    private boolean replaceAll(
            final H holder, final Predicate<Node> filter, @Nullable final String value,
            final Supplier<Collection<Integer>> priorities,
            final Supplier<@Nullable String> applied, final NodeFactory factory
    ) {
        final var own = Nodes.count(holder, context(), filter);
        if (value != null && own == 1 && value.equals(applied.get())) return false;
        final var removed = Nodes.remove(holder, context(), filter);
        if (value == null) return removed;
        final var highest = priorities.get().stream().mapToInt(Integer::intValue).max().orElse(0);
        return holder.data().add(factory.create(value, highest + PRIORITY_STEP)).wasSuccessful();
    }

    @FunctionalInterface
    private interface NodeFactory {
        Node create(String value, int priority);
    }
}
