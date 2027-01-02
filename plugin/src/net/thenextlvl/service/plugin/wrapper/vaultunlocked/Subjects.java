package net.thenextlvl.service.plugin.wrapper.vaultunlocked;

import dev.nonswag.effect.Effect;
import net.milkbowl.vault2.helper.context.Context;
import net.milkbowl.vault2.helper.subject.Subject;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.PermissionHolder;
import net.thenextlvl.service.permission.feature.Groups;
import org.bukkit.Server;
import org.bukkit.World;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.NullMarked;

import java.util.Optional;

/**
 * Finds the user or group that VaultUnlocked means with a subject and a context.
 * <p>
 * The world is the only context ServiceIO knows. An unknown world selects the global scope, see
 * {@code docs/adr/0006-multi-world-fallback.md}.
 *
 * @param controller the permission provider
 * @param server     the server
 */
@NullMarked
record Subjects(PermissionController controller, Server server) {
    /**
     * Returns a user, which does not have to be looked up.
     *
     * @return the user, or empty if the subject is not a player
     */
    Optional<PermissionHolder> user(final Context context, final Subject subject) {
        if (!subject.isPlayer()) return Optional.empty();
        return subject.uuid().map(controller::getUser).map(user -> world(context).map(user::in).orElse(user));
    }

    /**
     * Finds a user or group.
     *
     * @return an effect that produces the holder, or empty if the provider has no such thing
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Optional<PermissionHolder>> find(final Context context, final Subject subject) {
        return subject.isGroup() ? group(context, subject.identifier()) : Effect.of(() -> user(context, subject));
    }

    /**
     * Finds the group of a world, or the global one if the world does not have the group.
     *
     * @return an effect that produces the group, or empty if the provider has no groups
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Optional<PermissionHolder>> group(final Context context, final String name) {
        return Effect.defer(() -> {
            final var groups = controller.getFeature(Groups.class).orElse(null);
            if (groups == null) return Effect.succeed(Optional.empty());
            final var group = groups.getGroup(name);
            final var scoped = world(context).map(group::in).orElse(null);
            if (scoped == null) return Effect.succeed(Optional.of(group));
            return scoped.exists().map(exists -> Optional.of(exists ? scoped : group));
        });
    }

    private Optional<World> world(final Context context) {
        // jpm-ignore lint/suspicious/ObsoleteApiUsage: see docs/adr/0001-legacy-world-identification.md
        return context.world().map(server::getWorld);
    }
}
