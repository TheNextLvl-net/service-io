package net.thenextlvl.service.providers.luckperms;

import net.kyori.adventure.util.TriState;
import net.luckperms.api.node.Node;
import net.luckperms.api.node.NodeType;
import net.luckperms.api.node.types.DisplayNameNode;
import net.luckperms.api.node.types.MetaNode;
import net.luckperms.api.node.types.PrefixNode;
import net.luckperms.api.node.types.SuffixNode;
import net.luckperms.api.node.types.WeightNode;
import net.luckperms.api.query.QueryOptions;
import net.luckperms.api.util.Tristate;
import net.thenextlvl.service.group.Group;
import net.thenextlvl.service.model.MetadataHolder;
import org.bukkit.World;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

@NullMarked
public record LuckPermsGroup(
        net.luckperms.api.model.group.Group group,
        QueryOptions options,
        @Nullable World world
) implements Group, MetadataHolder {
    @Override
    public Optional<String> getDisplayName() {
        return Optional.ofNullable(group().getDisplayName(options()));
    }

    @Override
    public Optional<String> getPrefix() {
        return Optional.ofNullable(group().getCachedData().getMetaData(options()).getPrefix());
    }

    @Override
    public Optional<String> getPrefix(final int priority) {
        return Optional.ofNullable(getPrefixes().get(priority));
    }

    @Override
    public @Unmodifiable Map<Integer, String> getPrefixes() {
        return group().getCachedData().getMetaData(options()).getPrefixes();
    }

    @Override
    public Optional<String> getSuffix() {
        return Optional.ofNullable(group().getCachedData().getMetaData(options()).getSuffix());
    }

    @Override
    public Optional<String> getSuffix(final int priority) {
        return Optional.ofNullable(getSuffixes().get(priority));
    }

    @Override
    public @Unmodifiable Map<Integer, String> getSuffixes() {
        return group().getCachedData().getMetaData(options()).getSuffixes();
    }

    @Override
    public Optional<Integer> getWeight() {
        final var weight = group().getWeight();
        return weight.isPresent() ? Optional.of(weight.getAsInt()) : Optional.empty();
    }

    @Override
    public String getName() {
        return group().getName();
    }

    @Override
    public Optional<World> getWorld() {
        return Optional.ofNullable(world());
    }

    @Override
    public boolean setDisplayName(@Nullable final String displayName) {
        final var result = displayName == null
                ? Nodes.remove(group(), options().context(), NodeType.DISPLAY_NAME::matches)
                : Nodes.replace(group(), options(), NodeType.DISPLAY_NAME::matches, DisplayNameNode.builder(displayName).context(options().context()).build());
        Saves.save(group());
        return result;
    }

    @Override
    public boolean setWeight(final int weight) {
        final var result = Nodes.replace(group(), options(), NodeType.WEIGHT::matches, WeightNode.builder(weight).context(options().context()).build());
        Saves.save(group());
        return result;
    }

    @Override
    public boolean setPrefix(@Nullable final String prefix, final int priority) {
        final var result = prefix == null
                ? Nodes.remove(group(), options().context(), Nodes.prefix(priority))
                : Nodes.replace(group(), options(), Nodes.prefix(priority), PrefixNode.builder(prefix, priority).context(options().context()).build());
        Saves.save(group());
        return result;
    }

    @Override
    public boolean setSuffix(@Nullable final String suffix, final int priority) {
        final var result = suffix == null
                ? Nodes.remove(group(), options().context(), Nodes.suffix(priority))
                : Nodes.replace(group(), options(), Nodes.suffix(priority), SuffixNode.builder(suffix, priority).context(options().context()).build());
        Saves.save(group());
        return result;
    }

    @Override
    public @Unmodifiable Map<String, Boolean> getPermissions() {
        return group().getCachedData().getPermissionData().getPermissionMap();
    }

    @Override
    public TriState checkPermission(final String permission) {
        return switch (group().getCachedData().getPermissionData(options()).checkPermission(permission)) {
            case Tristate.FALSE -> TriState.FALSE;
            case Tristate.TRUE -> TriState.TRUE;
            case Tristate.UNDEFINED -> TriState.NOT_SET;
        };
    }

    @Override
    public boolean addPermission(final String permission) {
        return setPermission(permission, true);
    }

    @Override
    public boolean removePermission(final String permission) {
        final var result = Nodes.remove(group(), options().context(), Nodes.permission(permission));
        Saves.save(group());
        return result;
    }

    @Override
    public boolean setPermission(final String permission, final boolean value) {
        if (Nodes.has(group(), options().context(), Nodes.permission(permission).and(node -> node.getValue() == value)))
            return false;
        final var result = Nodes.replace(group(), options(), Nodes.permission(permission), Node.builder(permission).value(value).context(options().context()).build());
        Saves.save(group());
        return result;
    }

    @Override
    public <T> Optional<T> getInfoNode(final String key, final Function<@Nullable String, @Nullable T> mapper) {
        return group().getCachedData().getMetaData(options()).getMetaValue(key, mapper);
    }

    @Override
    public boolean setInfoNode(final String key, final String value) {
        final var result = Nodes.setMeta(group(), options(), key, value);
        Saves.save(group());
        return result;
    }

    @Override
    public boolean removeInfoNode(final String key) {
        final var result = Nodes.removeMeta(group(), options(), key);
        Saves.save(group());
        return result;
    }

    @Override
    public boolean removeInfoNode(final String key, final String value) {
        final var result = group().data().remove(MetaNode.builder(key, value).context(options().context()).build());
        Saves.save(group());
        return result.wasSuccessful();
    }
}
