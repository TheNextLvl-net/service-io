package net.thenextlvl.service.permission;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Controller;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

import java.util.Optional;
import java.util.UUID;

/**
 * The PermissionController interface represents a controller for managing permissions for players.
 *
 * @implSpec Implementations must be thread-safe. All methods may be called from any thread,
 * including the main server thread and asynchronous task threads concurrently.
 * Methods returning an {@link Effect} must not do any work when they are called: they only describe the
 * work, and loading, saving and every other side effect happen when the returned effect is run, again on
 * every run. This is what makes them {@code @Contract(pure = true)}, so that static analysis can warn about
 * effects that are created and never run.
 * Problems listed under {@code @throws} for such a method are either thrown when it is called or make the
 * effect fail when it runs, so callers must expect both.
 * @see PermissionHolder
 * @since 1.0.0
 */
public interface PermissionController extends Controller {
    /**
     * Loads the {@code PermissionHolder} for the specified {@code OfflinePlayer} asynchronously.
     *
     * @param player the player for whom to retrieve the permission holder
     * @return a lazy effect that produces the permission holder
     * @see PermissionHolder
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<PermissionHolder> loadPermissionHolder(final OfflinePlayer player);

    /**
     * Loads the {@code PermissionHolder} for the specified {@code OfflinePlayer} asynchronously.
     * and {@code World}.
     *
     * @param player the player for whom to retrieve the permission holder
     * @param world  the world in which the permission holder exists
     * @return a lazy effect that produces the permission holder
     * @see PermissionHolder
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<PermissionHolder> loadPermissionHolder(OfflinePlayer player, World world);

    /**
     * Loads the {@code PermissionHolder} for the specified {@code UUID} asynchronously.
     *
     * @param uuid the unique ID of the player for whom to retrieve the permission holder
     * @return a lazy effect that produces the permission holder
     * @see PermissionHolder
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<PermissionHolder> loadPermissionHolder(final UUID uuid) {
        return Effect.defer(() -> loadPermissionHolder(getPlugin().getServer().getOfflinePlayer(uuid)));
    }

    /**
     * Loads the {@code PermissionHolder} for the specified {@code UUID} and {@code World} asynchronously.
     *
     * @param uuid  the unique ID of the player for whom to retrieve the permission holder
     * @param world the world in which the permission holder exists
     * @return a lazy effect that produces the permission holder
     * @see PermissionHolder
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<PermissionHolder> loadPermissionHolder(final UUID uuid, final World world) {
        return Effect.defer(() -> loadPermissionHolder(getPlugin().getServer().getOfflinePlayer(uuid), world));
    }

    /**
     * Resolves the {@code PermissionHolder} for the specified {@code OfflinePlayer}, loading if not cached.
     *
     * @param player the player for whom to resolve the permission holder
     * @return a lazy effect that produces the permission holder
     * @see PermissionHolder
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<PermissionHolder> resolvePermissionHolder(final OfflinePlayer player) {
        return Effect.defer(() -> getPermissionHolder(player)
                .map(Effect::succeed)
                .orElseGet(() -> loadPermissionHolder(player)));
    }

    /**
     * Resolves the {@code PermissionHolder} for the specified {@code OfflinePlayer} and {@code World},
     * loading from the backing store if not cached.
     *
     * @param player the player for whom to resolve the permission holder
     * @param world  the world in which the permission holder exists
     * @return a lazy effect that produces the permission holder
     * @see PermissionHolder
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<PermissionHolder> resolvePermissionHolder(final OfflinePlayer player, final World world) {
        return Effect.defer(() -> getPermissionHolder(player, world)
                .map(Effect::succeed)
                .orElseGet(() -> loadPermissionHolder(player, world)));
    }

    /**
     * Resolves the {@code PermissionHolder} for the specified {@code UUID}, loading if not cached.
     *
     * @param uuid the unique ID of the player for whom to resolve the permission holder
     * @return a lazy effect that produces the permission holder
     * @see PermissionHolder
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<PermissionHolder> resolvePermissionHolder(final UUID uuid) {
        return Effect.defer(() -> getPermissionHolder(uuid)
                .map(Effect::succeed)
                .orElseGet(() -> loadPermissionHolder(uuid)));
    }

    /**
     * Resolves the {@code PermissionHolder} for the specified {@code UUID} and {@code World},
     * loading from the backing store if not cached.
     *
     * @param uuid  the unique ID of the player for whom to resolve the permission holder
     * @param world the world in which the permission holder exists
     * @return a lazy effect that produces the permission holder
     * @see PermissionHolder
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<PermissionHolder> resolvePermissionHolder(final UUID uuid, final World world) {
        return Effect.defer(() -> getPermissionHolder(uuid, world)
                .map(Effect::succeed)
                .orElseGet(() -> loadPermissionHolder(uuid, world)));
    }

    /**
     * Retrieves the {@code PermissionHolder} for the specified {@code OfflinePlayer}.
     *
     * @param player the player for whom to retrieve the permission holder
     * @return an optional containing the permission holder, or empty
     * @see PermissionHolder
     * @since 3.0.0
     */
    Optional<PermissionHolder> getPermissionHolder(OfflinePlayer player);

    /**
     * Retrieves the {@code PermissionHolder} for the specified {@code OfflinePlayer}
     * and {@code World}.
     *
     * @param player the player for whom to retrieve the permission holder
     * @param world  the world in which the permission holder exists
     * @return an optional containing the permission holder, or empty
     * @see PermissionHolder
     * @since 3.0.0
     */
    Optional<PermissionHolder> getPermissionHolder(OfflinePlayer player, World world);

    /**
     * Retrieves the {@code PermissionHolder} for the specified {@code UUID}.
     *
     * @param uuid the unique ID of the player for whom to retrieve the permission holder
     * @return an optional containing the permission holder, or empty
     * @see PermissionHolder
     * @since 3.0.0
     */
    default Optional<PermissionHolder> getPermissionHolder(final UUID uuid) {
        return getPermissionHolder(getPlugin().getServer().getOfflinePlayer(uuid));
    }

    /**
     * Retrieves the {@code PermissionHolder} for the specified {@code UUID} and {@code World}.
     *
     * @param uuid  the unique ID of the player for whom to retrieve the permission holder
     * @param world the world in which the permission holder exists
     * @return an optional containing the permission holder, or empty
     * @see PermissionHolder
     * @since 3.0.0
     */
    default Optional<PermissionHolder> getPermissionHolder(final UUID uuid, final World world) {
        return getPermissionHolder(getPlugin().getServer().getOfflinePlayer(uuid), world);
    }
}
