package net.thenextlvl.service.plugin.wrapper.service.model;

import dev.nonswag.effect.Effect;
import net.milkbowl.vault2.chat.ChatUnlocked;
import net.milkbowl.vault2.helper.subject.Subject;
import net.milkbowl.vault2.permission.PermissionUnlocked;
import net.thenextlvl.service.permission.Group;
import net.thenextlvl.service.permission.feature.Inheritance;
import org.bukkit.World;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Set;

/**
 * A group on the current API of VaultUnlocked. The groups of a group are its parents.
 */
@NullMarked
public final class UnlockedGroup extends UnlockedHolder implements Group, Inheritance {
    private final String name;

    public UnlockedGroup(
            final PermissionUnlocked permission, @Nullable final ChatUnlocked chat,
            final String name, @Nullable final World world
    ) {
        super(permission, chat, Subject.group(name), world);
        this.name = name;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public Group in(final World world) {
        return new UnlockedGroup(permission, chat, name, world);
    }

    @Override
    public Effect<Boolean> exists() {
        return Effect.of(() -> Arrays.stream(permission.groups()).anyMatch(name::equalsIgnoreCase));
    }

    @Override
    public Effect<Set<String>> getParents() {
        return Effect.fromFuture(() -> permission.getGroupsAsync(context, subject))
                .map(groups -> Set.copyOf(Arrays.asList(groups)));
    }

    @Override
    public Effect<Boolean> addParent(final String group) {
        return Effect.fromFuture(() -> permission.addGroupAsync(context, subject, group));
    }

    @Override
    public Effect<Boolean> removeParent(final String group) {
        return Effect.fromFuture(() -> permission.removeGroupAsync(context, subject, group));
    }
}
