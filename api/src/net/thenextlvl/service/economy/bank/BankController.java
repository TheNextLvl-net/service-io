package net.thenextlvl.service.economy.bank;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Controller;
import net.thenextlvl.service.capability.CapabilityException;
import net.thenextlvl.service.capability.CapabilityProvider;
import net.thenextlvl.service.economy.EconomyCapability;
import net.thenextlvl.service.economy.currency.CurrencyController;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Controller for managing bank accounts.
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
public interface BankController extends Controller, CapabilityProvider<EconomyCapability> {
    /**
     * Retrieves the currency controller for managing currencies.
     *
     * @return the currency controller
     * @since 3.0.0
     */
    @Contract(pure = true)
    CurrencyController getCurrencyController();

    /**
     * Retrieves all currently cached banks.
     *
     * @return an unmodifiable set of cached banks
     * @since 3.0.0
     */
    @Unmodifiable
    Set<Bank> getBanks();

    /**
     * Retrieves all currently cached banks in the specified world.
     *
     * @param world the world to filter by
     * @return an unmodifiable set of cached banks
     * @throws CapabilityException if multi-world is not supported
     * @since 3.0.0
     */
    @Unmodifiable
    Set<Bank> getBanks(World world);

    /**
     * Retrieves a cached bank with the specified name.
     *
     * @param name the name of the bank
     * @return an optional containing the bank, or empty if not cached
     * @since 3.0.0
     */
    Optional<Bank> getBank(String name);

    /**
     * Retrieves a cached bank for the specified player.
     *
     * @param player the player whose bank is being retrieved
     * @return an optional containing the bank, or empty if not cached
     * @since 3.0.0
     */
    Optional<Bank> getBank(OfflinePlayer player);

    /**
     * Retrieves a cached bank for the specified player in the given world.
     *
     * @param player the player whose bank is being retrieved
     * @param world  the world scope of the bank
     * @return an optional containing the bank, or empty if not cached
     * @throws CapabilityException if multi-world is not supported
     * @since 3.0.0
     */
    Optional<Bank> getBank(OfflinePlayer player, World world);

    /**
     * Retrieves a cached bank owned by the specified player.
     *
     * @param uuid the UUID of the bank owner
     * @return an optional containing the bank, or empty if not cached
     * @since 3.0.0
     */
    default Optional<Bank> getBank(final UUID uuid) {
        return getBank(getPlugin().getServer().getOfflinePlayer(uuid));
    }

    /**
     * Retrieves a cached bank owned by the specified player in the given world.
     *
     * @param uuid  the UUID of the bank owner
     * @param world the world scope of the bank
     * @return an optional containing the bank, or empty if not cached
     * @throws CapabilityException if multi-world is not supported
     * @since 3.0.0
     */
    default Optional<Bank> getBank(final UUID uuid, final World world) {
        return getBank(getPlugin().getServer().getOfflinePlayer(uuid), world);
    }

    /**
     * Loads all banks from the backing store.
     *
     * @return a lazy effect that produces an unmodifiable set of all banks
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<@Unmodifiable Set<Bank>> loadBanks();

    /**
     * Loads all banks in the specified world from the backing store.
     *
     * @param world the world from which to load banks
     * @return a lazy effect that produces an unmodifiable set of banks in the world
     * @throws CapabilityException if multi-world is not supported
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<@Unmodifiable Set<Bank>> loadBanks(World world);

    /**
     * Retrieves the bank with the specified name, loading from the backing store if not cached.
     *
     * @param name the name of the bank
     * @return a lazy effect that produces the bank, or empty if it does not exist
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Optional<Bank>> resolveBank(final String name) {
        return Effect.defer(() -> getBank(name)
                .map(bank -> Effect.succeed(Optional.of(bank)))
                .orElseGet(() -> loadBank(name)));
    }

    /**
     * Retrieves the bank for the specified player, loading if not cached.
     *
     * @param player the player whose bank is being resolved
     * @return a lazy effect that produces the bank, or empty if it does not exist
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Optional<Bank>> resolveBank(final OfflinePlayer player) {
        return Effect.defer(() -> getBank(player)
                .map(bank -> Effect.succeed(Optional.of(bank)))
                .orElseGet(() -> loadBank(player)));
    }

    /**
     * Retrieves the bank for the specified player in the given world, loading if not cached.
     *
     * @param player the player whose bank is being resolved
     * @param world  the world scope of the bank
     * @return a lazy effect that produces the bank, or empty if it does not exist
     * @throws CapabilityException if multi-world is not supported
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Optional<Bank>> resolveBank(final OfflinePlayer player, final World world) {
        return Effect.defer(() -> getBank(player, world)
                .map(bank -> Effect.succeed(Optional.of(bank)))
                .orElseGet(() -> loadBank(player, world)));
    }

    /**
     * Retrieves the bank owned by the specified player, loading if not cached.
     *
     * @param uuid the UUID of the bank owner
     * @return a lazy effect that produces the bank, or empty if it does not exist
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Optional<Bank>> resolveBank(final UUID uuid) {
        return Effect.defer(() -> resolveBank(getPlugin().getServer().getOfflinePlayer(uuid)));
    }

    /**
     * Retrieves the bank owned by the specified player in the given world, loading if not cached.
     *
     * @param uuid  the UUID of the bank owner
     * @param world the world scope of the bank
     * @return a lazy effect that produces the bank, or empty if it does not exist
     * @throws CapabilityException if multi-world is not supported
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Optional<Bank>> resolveBank(final UUID uuid, final World world) {
        return Effect.defer(() -> resolveBank(getPlugin().getServer().getOfflinePlayer(uuid), world));
    }

    /**
     * Loads the bank with the specified name from the backing store.
     *
     * @param name the name of the bank
     * @return a lazy effect that produces the bank, or empty if it does not exist
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Optional<Bank>> loadBank(String name);

    /**
     * Loads the bank for the specified player from the backing store.
     *
     * @param player the player whose bank is being loaded
     * @return a lazy effect that produces the bank, or empty if it does not exist
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Optional<Bank>> loadBank(OfflinePlayer player);

    /**
     * Loads the bank for the specified player in the given world from the backing store.
     *
     * @param player the player whose bank is being loaded
     * @param world  the world scope of the bank
     * @return a lazy effect that produces the bank, or empty if it does not exist
     * @throws CapabilityException if multi-world is not supported
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Optional<Bank>> loadBank(OfflinePlayer player, World world);

    /**
     * Loads the bank owned by the specified player from the backing store.
     *
     * @param uuid the UUID of the bank owner
     * @return a lazy effect that produces the bank, or empty if it does not exist
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Optional<Bank>> loadBank(final UUID uuid) {
        return Effect.defer(() -> loadBank(getPlugin().getServer().getOfflinePlayer(uuid)));
    }

    /**
     * Loads the bank owned by the specified player in the given world from the backing store.
     *
     * @param uuid  the UUID of the bank owner
     * @param world the world scope of the bank
     * @return a lazy effect that produces the bank, or empty if it does not exist
     * @throws CapabilityException if multi-world is not supported
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Optional<Bank>> loadBank(final UUID uuid, final World world) {
        return Effect.defer(() -> loadBank(getPlugin().getServer().getOfflinePlayer(uuid), world));
    }

    /**
     * Creates a bank for the specified player with the given name.
     *
     * @param player the owner of the bank
     * @param name   the unique name of the bank
     * @return a lazy effect that produces the created bank
     * @throws IllegalStateException if a bank with that owner or name already exists
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(value = "_, _ -> new", pure = true)
    Effect<Bank> createBank(OfflinePlayer player, String name);

    /**
     * Creates a bank for the specified player in the given world.
     *
     * @param player the owner of the bank
     * @param name   the unique name of the bank
     * @param world  the world scope of the bank
     * @return a lazy effect that produces the created bank
     * @throws IllegalStateException if a bank with that owner or name already exists
     * @throws CapabilityException   if multi-world is not supported
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(value = "_, _, _ -> new", pure = true)
    Effect<Bank> createBank(OfflinePlayer player, String name, World world);

    /**
     * Creates a bank for the specified owner with the given name.
     *
     * @param uuid the UUID of the bank owner
     * @param name the unique name of the bank
     * @return a lazy effect that produces the created bank
     * @throws IllegalStateException if a bank with that owner or name already exists
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(value = "_, _ -> new", pure = true)
    default Effect<Bank> createBank(final UUID uuid, final String name) {
        return Effect.defer(() -> createBank(getPlugin().getServer().getOfflinePlayer(uuid), name));
    }

    /**
     * Creates a bank for the specified owner with the given name in the given world.
     *
     * @param uuid  the UUID of the bank owner
     * @param name  the unique name of the bank
     * @param world the world scope of the bank
     * @return a lazy effect that produces the created bank
     * @throws IllegalStateException if a bank with that owner or name already exists
     * @throws CapabilityException   if multi-world is not supported
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(value = "_, _, _ -> new", pure = true)
    default Effect<Bank> createBank(final UUID uuid, final String name, final World world) {
        return Effect.defer(() -> createBank(getPlugin().getServer().getOfflinePlayer(uuid), name, world));
    }

    /**
     * Deletes the specified bank.
     *
     * @param bank the bank to delete
     * @return a lazy effect that produces {@code true} if the bank was deleted
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Boolean> deleteBank(final Bank bank) {
        return Effect.defer(() -> bank.getWorld()
                .map(world -> deleteBank(bank.getOwner(), world))
                .orElseGet(() -> deleteBank(bank.getOwner())));
    }

    /**
     * Deletes the bank of the specified player.
     *
     * @param player the player whose bank will be deleted
     * @return a lazy effect that produces {@code true} if the bank was deleted
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> deleteBank(OfflinePlayer player);

    /**
     * Deletes the bank of the specified player in the given world.
     *
     * @param player the player whose bank will be deleted
     * @param world  the world scope of the bank
     * @return a lazy effect that produces {@code true} if the bank was deleted
     * @throws CapabilityException if multi-world is not supported
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> deleteBank(OfflinePlayer player, World world);

    /**
     * Deletes the bank with the specified name.
     *
     * @param name the name of the bank to delete
     * @return a lazy effect that produces {@code true} if the bank was deleted
     * @since 1.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> deleteBank(String name);

    /**
     * Deletes the bank owned by the specified player.
     *
     * @param uuid the UUID of the bank owner
     * @return a lazy effect that produces {@code true} if the bank was deleted
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Boolean> deleteBank(final UUID uuid) {
        return Effect.defer(() -> deleteBank(getPlugin().getServer().getOfflinePlayer(uuid)));
    }

    /**
     * Deletes the bank owned by the specified player in the given world.
     *
     * @param uuid  the UUID of the bank owner
     * @param world the world scope of the bank
     * @return a lazy effect that produces {@code true} if the bank was deleted
     * @throws CapabilityException if multi-world is not supported
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    default Effect<Boolean> deleteBank(final UUID uuid, final World world) {
        return Effect.defer(() -> deleteBank(getPlugin().getServer().getOfflinePlayer(uuid), world));
    }
}
