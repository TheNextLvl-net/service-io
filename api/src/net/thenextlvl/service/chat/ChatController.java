package net.thenextlvl.service.chat;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Controller;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

import java.util.Optional;
import java.util.UUID;

/**
 * The ChatController interface provides methods to retrieve a chat profile of a player.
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
public interface ChatController extends Controller {
    /**
     * Loads the chat profile for the given OfflinePlayer.
     *
     * @param player The OfflinePlayer whose ChatProfile is to be retrieved.
     * @return a lazy effect that produces the chat profile
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<ChatProfile> loadProfile(OfflinePlayer player);

    /**
     * Loads the chat profile for the given OfflinePlayer in the specified world.
     *
     * @param player The OfflinePlayer whose chat profile is to be retrieved.
     * @param world  The world for which the chat profile is requested.
     * @return a lazy effect that produces the chat profile.
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<ChatProfile> loadProfile(OfflinePlayer player, World world);

    /**
     * Loads the chat profile for the given UUID.
     *
     * @param uuid The UUID of the player whose ChatProfile is to be retrieved.
     * @return a lazy effect that produces the chat profile.
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<ChatProfile> loadProfile(final UUID uuid) {
        return Effect.defer(() -> loadProfile(getPlugin().getServer().getOfflinePlayer(uuid)));
    }

    /**
     * Loads the chat profile for the given UUID in the specified world.
     *
     * @param uuid  The UUID of the player whose ChatProfile is to be retrieved.
     * @param world The world for which the ChatProfile is requested.
     * @return a lazy effect that produces the chat profile.
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<ChatProfile> loadProfile(final UUID uuid, final World world) {
        return Effect.defer(() -> loadProfile(getPlugin().getServer().getOfflinePlayer(uuid), world));
    }

    /**
     * Resolves the chat profile for the given OfflinePlayer, loading from the backing store if not cached.
     *
     * @param player The OfflinePlayer whose ChatProfile is to be resolved.
     * @return a lazy effect that produces the chat profile
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<ChatProfile> resolveProfile(final OfflinePlayer player) {
        return Effect.defer(() -> getProfile(player)
                .map(Effect::succeed)
                .orElseGet(() -> loadProfile(player)));
    }

    /**
     * Resolves the chat profile for the given OfflinePlayer in the specified world, loading if not cached.
     *
     * @param player The OfflinePlayer whose chat profile is to be resolved.
     * @param world  The world for which the chat profile is requested.
     * @return a lazy effect that produces the chat profile.
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<ChatProfile> resolveProfile(final OfflinePlayer player, final World world) {
        return Effect.defer(() -> getProfile(player, world)
                .map(Effect::succeed)
                .orElseGet(() -> loadProfile(player, world)));
    }

    /**
     * Resolves the chat profile for the given UUID, loading from the backing store if not cached.
     *
     * @param uuid The UUID of the player whose ChatProfile is to be resolved.
     * @return a lazy effect that produces the chat profile.
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<ChatProfile> resolveProfile(final UUID uuid) {
        return Effect.defer(() -> getProfile(uuid)
                .map(Effect::succeed)
                .orElseGet(() -> loadProfile(uuid)));
    }

    /**
     * Resolves the chat profile for the given UUID in the specified world, loading if not cached.
     *
     * @param uuid  The UUID of the player whose ChatProfile is to be resolved.
     * @param world The world for which the ChatProfile is requested.
     * @return a lazy effect that produces the chat profile.
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<ChatProfile> resolveProfile(final UUID uuid, final World world) {
        return Effect.defer(() -> getProfile(uuid, world)
                .map(Effect::succeed)
                .orElseGet(() -> loadProfile(uuid, world)));
    }

    /**
     * Retrieves the chat profile for the given OfflinePlayer.
     *
     * @param player The OfflinePlayer whose ChatProfile is to be retrieved.
     * @return an optional containing the chat profile, or empty.
     * @since 3.0.0
     */
    Optional<ChatProfile> getProfile(OfflinePlayer player);

    /**
     * Retrieves the chat profile for the given OfflinePlayer in the specified world.
     *
     * @param player The OfflinePlayer whose chat profile is to be retrieved.
     * @param world  The world for which the chat profile is requested.
     * @return an optional containing the chat profile, or empty.
     * @since 3.0.0
     */
    Optional<ChatProfile> getProfile(OfflinePlayer player, World world);

    /**
     * Retrieves the chat profile for the given UUID.
     *
     * @param uuid The UUID of the player whose ChatProfile is to be retrieved.
     * @return an optional containing the chat profile, or empty.
     * @since 3.0.0
     */
    default Optional<ChatProfile> getProfile(final UUID uuid) {
        return getProfile(getPlugin().getServer().getOfflinePlayer(uuid));
    }

    /**
     * Retrieves the chat profile for the given UUID in the specified world.
     *
     * @param uuid  The UUID of the player whose ChatProfile is to be retrieved.
     * @param world The world for which the ChatProfile is requested.
     * @return an optional containing the chat profile, or empty.
     * @since 3.0.0
     */
    default Optional<ChatProfile> getProfile(final UUID uuid, final World world) {
        return getProfile(getPlugin().getServer().getOfflinePlayer(uuid), world);
    }
}
