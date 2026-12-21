package net.thenextlvl.service.providers.luckperms;

import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.model.group.Group;
import net.luckperms.api.model.user.User;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Saves users and groups one after another, and loads them only after their pending saves.
 * <p>
 * LuckPerms writes each save as the difference to the previous one and does not order saves of the same holder, so
 * two saves that overlap can store the changes in the wrong order. Loading a user who is online also replaces the
 * data in memory with the stored data, which loses the changes whose saves have not finished, and brings back what
 * other plugins' unordered saves left behind; a user who is already loaded is therefore not loaded again.
 */
@NullMarked
final class Saves {
    private static final Map<Object, CompletableFuture<?>> PENDING = new ConcurrentHashMap<>();

    private Saves() {
    }

    /**
     * Saves the user after its pending saves.
     */
    static void save(final User user) {
        chain(user.getUniqueId(), () -> LuckPermsProvider.get().getUserManager().saveUser(user));
    }

    /**
     * Saves the group after its pending saves.
     */
    static void save(final Group group) {
        chain(key(group.getName()), () -> LuckPermsProvider.get().getGroupManager().saveGroup(group));
    }

    /**
     * Loads the user after its pending saves. A user who is already loaded, such as an online player, is returned as
     * they are in memory, without reading their stored data again.
     */
    static CompletableFuture<User> loadUser(final UUID uuid, final @Nullable String name) {
        return after(uuid).thenCompose(ignored -> {
            final var manager = LuckPermsProvider.get().getUserManager();
            final var loaded = manager.getUser(uuid);
            return loaded != null ? CompletableFuture.completedFuture(loaded) : manager.loadUser(uuid, name);
        });
    }

    /**
     * Loads the group after its pending saves.
     */
    static CompletableFuture<Optional<Group>> loadGroup(final String name) {
        return after(key(name)).thenCompose(ignored -> LuckPermsProvider.get().getGroupManager().loadGroup(name));
    }

    private static Object key(final String group) {
        return "group:" + group.toLowerCase(Locale.ROOT);
    }

    private static CompletableFuture<?> after(final Object key) {
        final var pending = PENDING.get(key);
        return pending != null ? pending.handle((value, failure) -> null) : CompletableFuture.completedFuture(null);
    }

    private static void chain(final Object key, final Supplier<CompletableFuture<?>> save) {
        final var next = PENDING.compute(key, (ignored, previous) -> previous == null ? save.get()
                : previous.handle((value, failure) -> null).thenCompose(value -> save.get()));
        next.whenComplete((value, failure) -> PENDING.remove(key, next));
    }
}
