package net.thenextlvl.service.providers.luckperms;

import dev.nonswag.effect.Effect;
import net.luckperms.api.model.group.Group;
import net.luckperms.api.node.NodeType;
import net.luckperms.api.node.types.WeightNode;
import net.thenextlvl.service.permission.feature.Inheritance;
import net.thenextlvl.service.permission.feature.Weight;
import net.thenextlvl.service.providers.temporary.TemporaryData;
import org.bukkit.World;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

@NullMarked
final class LuckPermsGroup extends LuckPermsHolder<Group>
        implements net.thenextlvl.service.permission.Group, Inheritance, Weight, TemporaryData<LuckPermsGroup> {
    private final String name;

    LuckPermsGroup(
            final LuckPermsPermissionController controller, final String name,
            @Nullable final World world, final boolean permanent
    ) {
        super(controller, world, permanent);
        this.name = name.toLowerCase(Locale.ROOT);
    }

    @Override
    protected Object key() {
        return name;
    }

    @Override
    protected Optional<Group> cached() {
        return Optional.ofNullable(luckPerms.getGroupManager().getGroup(name));
    }

    @Override
    protected Effect<Optional<Group>> load() {
        return Effect.fromFuture(() -> luckPerms.getGroupManager().loadGroup(name));
    }

    @Override
    protected Effect<?> save(final Group group) {
        return Effect.fromFuture(() -> luckPerms.getGroupManager().saveGroup(group));
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public LuckPermsGroup in(final World world) {
        return new LuckPermsGroup(controller, name, world, permanent);
    }

    @Override
    public LuckPermsGroup permanent() {
        return new LuckPermsGroup(controller, name, world, true);
    }

    @Override
    public Effect<Set<String>> getTemporary() {
        return temporary();
    }

    @Override
    public Effect<Boolean> exists() {
        return read(group -> true).map(exists -> exists.orElse(false));
    }

    Effect<Boolean> create() {
        return controller.locks().run(name, load()
                .flatMap(group -> group.isPresent() ? Effect.succeed(false)
                        : Effect.fromFuture(() -> luckPerms.getGroupManager().createAndLoadGroup(name))
                                .map(created -> true))
                .uninterruptible());
    }

    Effect<Boolean> delete() {
        return controller.locks().run(name, load()
                .flatMap(group -> group.isEmpty() ? Effect.succeed(false)
                        : Effect.fromFuture(() -> luckPerms.getGroupManager().deleteGroup(group.get()))
                                .map(deleted -> true))
                .uninterruptible());
    }

    @Override
    public Effect<Set<String>> getParents() {
        return read(this::groups).map(groups -> groups.orElseGet(Set::of));
    }

    @Override
    public Effect<Boolean> addParent(final String group) {
        return join(group);
    }

    @Override
    public Effect<Boolean> removeParent(final String group) {
        return leave(group);
    }

    @Override
    public Effect<OptionalInt> getWeight() {
        return read(Group::getWeight).map(weight -> weight.orElseGet(OptionalInt::empty));
    }

    @Override
    public Effect<Boolean> setWeight(final int weight) {
        return change(
                group -> set(group, NodeType.WEIGHT::matches, WeightNode.builder(weight).context(context()).build())
        );
    }
}
