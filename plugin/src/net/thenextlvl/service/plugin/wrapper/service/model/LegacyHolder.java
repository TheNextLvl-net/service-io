package net.thenextlvl.service.plugin.wrapper.service.model;

import net.kyori.adventure.util.TriState;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.permission.PermissionHolder;
import net.thenextlvl.service.permission.feature.Metadata;
import org.bukkit.World;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Optional;

/**
 * A user or group of a permission and a chat provider on the Vault or VaultUnlocked API, which work the same way.
 * <p>
 * Vault cannot deny permissions and does not tell whether something changed, so prefixes, suffixes and metadata are
 * compared before and after a change. It reports missing ones as empty.
 */
@NullMarked
abstract class LegacyHolder implements PermissionHolder, Metadata {
    protected final @Nullable World world;

    protected LegacyHolder(@Nullable final World world) {
        this.world = world;
    }

    /**
     * Returns whether there is a chat provider for prefixes, suffixes and metadata.
     */
    protected abstract boolean hasChat();

    protected abstract boolean has(String permission);

    protected abstract boolean add(String permission);

    protected abstract boolean remove(String permission);

    protected abstract @Nullable String prefix();

    protected abstract void prefix(@Nullable String prefix);

    protected abstract @Nullable String suffix();

    protected abstract void suffix(@Nullable String suffix);

    protected abstract @Nullable String info(String key);

    protected abstract void info(String key, @Nullable String value);

    protected final @Nullable String worldName() {
        return world != null ? world.getName() : null;
    }

    @Override
    public <T extends Feature> Optional<T> getFeature(final Class<T> type) {
        if (type == Metadata.class && !hasChat()) return Optional.empty();
        return PermissionHolder.super.getFeature(type);
    }

    @Override
    public Optional<World> getWorld() {
        return Optional.ofNullable(world);
    }

    @Override
    public Effect<TriState> checkPermission(final String permission) {
        return Effect.of(() -> TriState.byBoolean(has(permission)));
    }

    @Override
    public Effect<Map<String, Boolean>> getPermissions() {
        return Effect.succeed(Map.of());
    }

    @Override
    public Effect<Boolean> setPermission(final String permission, final boolean value) {
        return Effect.of(() -> {
            if (!value) throw new UnsupportedOperationException("Vault cannot deny permissions");
            return add(permission);
        });
    }

    @Override
    public Effect<Boolean> removePermission(final String permission) {
        return Effect.of(() -> remove(permission));
    }

    @Override
    public Effect<Optional<String>> getPrefix() {
        return Effect.of(() -> hasChat() ? present(prefix()) : Optional.empty());
    }

    @Override
    public Effect<Boolean> setPrefix(@Nullable final String prefix) {
        return Effect.of(() -> {
            requireChat();
            final var before = present(prefix());
            prefix(prefix);
            return !before.equals(present(prefix()));
        });
    }

    @Override
    public Effect<Optional<String>> getSuffix() {
        return Effect.of(() -> hasChat() ? present(suffix()) : Optional.empty());
    }

    @Override
    public Effect<Boolean> setSuffix(@Nullable final String suffix) {
        return Effect.of(() -> {
            requireChat();
            final var before = present(suffix());
            suffix(suffix);
            return !before.equals(present(suffix()));
        });
    }

    @Override
    public Effect<Optional<String>> getMetadata(final String key) {
        return Effect.of(() -> hasChat() ? present(info(key)) : Optional.empty());
    }

    @Override
    public Effect<Boolean> setMetadata(final String key, @Nullable final String value) {
        return Effect.of(() -> {
            requireChat();
            final var before = present(info(key));
            info(key, value);
            return !before.equals(present(info(key)));
        });
    }

    protected static Optional<String> present(@Nullable final String value) {
        return Optional.ofNullable(value).filter(present -> !present.isEmpty());
    }

    private void requireChat() {
        if (!hasChat()) throw new UnsupportedOperationException("There is no chat provider on Vault");
    }
}
