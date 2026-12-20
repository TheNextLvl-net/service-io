package net.thenextlvl.service.group;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Controller;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The GroupController interface provides methods for managing groups and group holders.
 * It allows creating, loading, deleting, and retrieving groups and group holders.
 * Operations that load or change data return lazy {@link Effect effects}.
 *
 * @implSpec Implementations must be thread-safe. All methods may be called from any thread,
 * including the main server thread and asynchronous task threads concurrently.
 * Methods returning an {@link Effect} must not do any work when they are called: they only describe the
 * work, and loading, saving and every other side effect happen when the returned effect is run, again on
 * every run. This is what makes them {@code @Contract(pure = true)}, so that static analysis can warn about
 * effects that are created and never run.
 * Problems listed under {@code @throws} for such a method are either thrown when it is called or make the
 * effect fail when it runs, so callers must expect both.
 * @since 1.0.0
 */
public interface GroupController extends Controller {
    /**
     * Creates a new group with the given name.
     *
     * @param name the name of the group to create
     * @return a lazy effect that produces the created Group object
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Group> createGroup(String name);

    /**
     * Creates a new group with the given name.
     *
     * @param name  the name of the group to create
     * @param world the world the group should be created for
     * @return a lazy effect that produces the created Group object
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Group> createGroup(String name, World world);

    /**
     * Loads the group with the given name asynchronously.
     *
     * @param name the name of the group to load
     * @return a lazy effect that produces the loaded Group object
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Group> loadGroup(String name);

    /**
     * Loads a group asynchronously by its name and world.
     *
     * @param name  the name of the group to load
     * @param world the world the group should be loaded from
     * @return a lazy effect that produces the loaded Group object
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Group> loadGroup(String name, World world);

    /**
     * Loads the GroupHolder asynchronously associated with the specified player.
     *
     * @param player the player for whom to load the GroupHolder
     * @return a lazy effect that produces the retrieved GroupHolder object
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<GroupHolder> loadGroupHolder(OfflinePlayer player);

    /**
     * Loads the GroupHolder asynchronously associated with the specified player and world.
     *
     * @param player the player for whom to load the GroupHolder
     * @param world  the world from which to load the GroupHolder
     * @return a lazy effect that produces the loaded GroupHolder object
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<GroupHolder> loadGroupHolder(OfflinePlayer player, World world);

    /**
     * Loads the GroupHolder asynchronously associated with the specified player's UUID.
     *
     * @param uuid the UUID of the player for whom to load the GroupHolder
     * @return a lazy effect that produces the retrieved GroupHolder object
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<GroupHolder> loadGroupHolder(final UUID uuid) {
        return Effect.defer(() -> loadGroupHolder(getPlugin().getServer().getOfflinePlayer(uuid)));
    }

    /**
     * Loads the GroupHolder asynchronously associated with the specified player's UUID and world.
     *
     * @param uuid  the UUID of the player for whom to load the GroupHolder
     * @param world the world from which to load the GroupHolder
     * @return a lazy effect that produces the retrieved GroupHolder object
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<GroupHolder> loadGroupHolder(final UUID uuid, final World world) {
        return Effect.defer(() -> loadGroupHolder(getPlugin().getServer().getOfflinePlayer(uuid), world));
    }

    /**
     * Resolves the group with the given name, loading from the backing store if not cached.
     *
     * @param name the name of the group to resolve
     * @return a lazy effect that produces the resolved Group object
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Group> resolveGroup(final String name) {
        return Effect.defer(() -> getGroup(name)
                .map(Effect::succeed)
                .orElseGet(() -> loadGroup(name)));
    }

    /**
     * Resolves the group with the given name and world, loading from the backing store if not cached.
     *
     * @param name  the name of the group to resolve
     * @param world the world the group should be resolved from
     * @return a lazy effect that produces the resolved Group object
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Group> resolveGroup(final String name, final World world) {
        return Effect.defer(() -> getGroup(name, world)
                .map(Effect::succeed)
                .orElseGet(() -> loadGroup(name, world)));
    }

    /**
     * Resolves the GroupHolder associated with the specified player, loading if not cached.
     *
     * @param player the player for whom to resolve the GroupHolder
     * @return a lazy effect that produces the resolved GroupHolder object
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<GroupHolder> resolveGroupHolder(final OfflinePlayer player) {
        return Effect.defer(() -> getGroupHolder(player)
                .map(Effect::succeed)
                .orElseGet(() -> loadGroupHolder(player)));
    }

    /**
     * Resolves the GroupHolder associated with the specified player and world, loading if not cached.
     *
     * @param player the player for whom to resolve the GroupHolder
     * @param world  the world from which to resolve the GroupHolder
     * @return a lazy effect that produces the resolved GroupHolder object
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<GroupHolder> resolveGroupHolder(final OfflinePlayer player, final World world) {
        return Effect.defer(() -> getGroupHolder(player, world)
                .map(Effect::succeed)
                .orElseGet(() -> loadGroupHolder(player, world)));
    }

    /**
     * Resolves the GroupHolder associated with the specified player's UUID, loading if not cached.
     *
     * @param uuid the UUID of the player for whom to resolve the GroupHolder
     * @return a lazy effect that produces the resolved GroupHolder object
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<GroupHolder> resolveGroupHolder(final UUID uuid) {
        return Effect.defer(() -> getGroupHolder(uuid)
                .map(Effect::succeed)
                .orElseGet(() -> loadGroupHolder(uuid)));
    }

    /**
     * Resolves the GroupHolder associated with the specified player's UUID and world, loading if not cached.
     *
     * @param uuid  the UUID of the player for whom to resolve the GroupHolder
     * @param world the world from which to resolve the GroupHolder
     * @return a lazy effect that produces the resolved GroupHolder object
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<GroupHolder> resolveGroupHolder(final UUID uuid, final World world) {
        return Effect.defer(() -> getGroupHolder(uuid, world)
                .map(Effect::succeed)
                .orElseGet(() -> loadGroupHolder(uuid, world)));
    }

    /**
     * Loads all groups from the backing store.
     *
     * @return a lazy effect that produces a set of groups
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<@Unmodifiable Set<Group>> loadGroups();

    /**
     * Loads all groups from the backing store for the given world.
     *
     * @param world the world for which to load the groups
     * @return a lazy effect that produces a set of groups
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<@Unmodifiable Set<Group>> loadGroups(World world);

    /**
     * Deletes the given group.
     *
     * @param group the group to delete
     * @return a lazy effect that completes when the group has been deleted
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Boolean> deleteGroup(final Group group) {
        return Effect.defer(() -> group.getWorld()
                .map(world -> deleteGroup(group.getName(), world))
                .orElseGet(() -> deleteGroup(group.getName())));
    }

    /**
     * Deletes the group with the given name.
     *
     * @param name the name of the group to delete
     * @return a lazy effect that completes when the group has been deleted
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> deleteGroup(String name);

    /**
     * Deletes the group with the given name.
     *
     * @param name  the name of the group to delete
     * @param world the world the group should be deleted from
     * @return a lazy effect that completes when the group has been deleted
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> deleteGroup(String name, World world);

    /**
     * Retrieves the group with the given name.
     *
     * @param name the name of the group to retrieve
     * @return an optional containing the Group, or empty
     * @since 3.0.0
     */
    Optional<Group> getGroup(String name);

    /**
     * Retrieves the group with the given name.
     *
     * @param name  the name of the group to retrieve
     * @param world the world the group should be received from
     * @return an optional containing the Group, or empty
     * @since 3.0.0
     */
    Optional<Group> getGroup(String name, World world);

    /**
     * Retrieves the GroupHolder associated with the given player.
     *
     * @param player the player for which to retrieve the GroupHolder
     * @return an optional containing the GroupHolder, or empty
     * @since 3.0.0
     */
    Optional<GroupHolder> getGroupHolder(OfflinePlayer player);

    /**
     * Retrieves the GroupHolder associated with the given player.
     *
     * @param player the player for which to retrieve the GroupHolder
     * @param world  the world the group holder should be received from
     * @return an optional containing the GroupHolder, or empty
     * @since 3.0.0
     */
    Optional<GroupHolder> getGroupHolder(OfflinePlayer player, World world);

    /**
     * Retrieves the GroupHolder associated with the given UUID.
     *
     * @param uuid the UUID of the player for which to retrieve the GroupHolder
     * @return an optional containing the GroupHolder, or empty
     * @since 3.0.0
     */
    default Optional<GroupHolder> getGroupHolder(final UUID uuid) {
        return getGroupHolder(getPlugin().getServer().getOfflinePlayer(uuid));
    }

    /**
     * Retrieves the GroupHolder associated with the given UUID.
     *
     * @param uuid  the UUID of the player for which to retrieve the GroupHolder
     * @param world the world the group holder should be received from
     * @return an optional containing the GroupHolder, or empty
     * @since 3.0.0
     */
    default Optional<GroupHolder> getGroupHolder(final UUID uuid, final World world) {
        return getGroupHolder(getPlugin().getServer().getOfflinePlayer(uuid), world);
    }

    /**
     * Retrieves all groups.
     *
     * @return a set of all the groups.
     * @since 3.0.0
     */
    @Unmodifiable
    Set<Group> getGroups();

    /**
     * Retrieves all groups in the specified world.
     *
     * @param world the world the groups should be received from
     * @return a set of all the groups in the specified world.
     * @since 3.0.0
     */
    @Unmodifiable
    Set<Group> getGroups(World world);
}
