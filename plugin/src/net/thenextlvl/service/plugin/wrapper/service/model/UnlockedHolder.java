package net.thenextlvl.service.plugin.wrapper.service.model;

import dev.nonswag.effect.Effect;
import net.kyori.adventure.util.TriState;
import net.milkbowl.vault2.chat.ChatUnlocked;
import net.milkbowl.vault2.chat.InfoKey;
import net.milkbowl.vault2.helper.context.Context;
import net.milkbowl.vault2.helper.subject.Subject;
import net.milkbowl.vault2.permission.PermissionUnlocked;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.permission.PermissionHolder;
import net.thenextlvl.service.permission.feature.Metadata;
import net.thenextlvl.service.permission.feature.Prefixes;
import org.bukkit.World;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.Optional;

/**
 * A user or group of a permission and a chat provider on the current API of VaultUnlocked, which are only asked
 * through their asynchronous methods.
 */
@NullMarked
abstract class UnlockedHolder implements PermissionHolder, Prefixes, Metadata {
    protected final PermissionUnlocked permission;
    protected final @Nullable ChatUnlocked chat;
    protected final @Nullable World world;
    protected final Context context;
    protected final Subject subject;

    protected UnlockedHolder(
            final PermissionUnlocked permission, @Nullable final ChatUnlocked chat,
            final Subject subject, @Nullable final World world
    ) {
        this.permission = permission;
        this.chat = chat;
        this.subject = subject;
        this.world = world;
        // jpm-ignore lint/suspicious/ObsoleteApiUsage: see docs/adr/0001-legacy-world-identification.md
        this.context = world != null ? new Context(world.getName()) : new Context();
    }

    private ChatUnlocked chat() {
        if (chat == null) throw new IllegalStateException("There is no chat provider");
        return chat;
    }

    protected static Optional<String> present(@Nullable final Object value) {
        return Optional.ofNullable(value).map(Object::toString).filter(text -> !text.isEmpty());
    }

    @Override
    public <T extends Feature> Optional<T> getFeature(final Class<T> type) {
        if ((type == Prefixes.class || type == Metadata.class) && chat == null) return Optional.empty();
        return PermissionHolder.super.getFeature(type);
    }

    @Override
    public Optional<World> getWorld() {
        return Optional.ofNullable(world);
    }

    @Override
    public Effect<TriState> checkPermission(final String permission) {
        return Effect.fromFuture(() -> this.permission.hasAsync(context, subject, permission))
                .map(state -> switch (state) {
                    case TRUE -> TriState.TRUE;
                    case FALSE -> TriState.FALSE;
                    case UNDEFINED -> TriState.NOT_SET;
                });
    }

    @Override
    public Effect<Map<String, Boolean>> getPermissions() {
        return Effect.succeed(Map.of());
    }

    @Override
    public Effect<Boolean> setPermission(final String permission, final boolean value) {
        return Effect.fromFuture(() -> this.permission.setPermissionAsync(context, subject, permission,
                value ? net.milkbowl.vault2.helper.TriState.TRUE : net.milkbowl.vault2.helper.TriState.FALSE));
    }

    @Override
    public Effect<Boolean> removePermission(final String permission) {
        return Effect.fromFuture(() -> this.permission.setPermissionAsync(
                context, subject, permission, net.milkbowl.vault2.helper.TriState.UNDEFINED
        ));
    }

    @Override
    public Effect<Optional<String>> getPrefix() {
        return Effect.fromFuture(() -> chat().getPrefixAsync(context, subject))
                .map(prefix -> present(prefix.orElse(null)));
    }

    /**
     * {@inheritDoc}
     * <p>
     * VaultUnlocked cannot remove a prefix, so it becomes empty instead.
     */
    @Override
    public Effect<Boolean> setPrefix(@Nullable final String prefix) {
        return Effect.fromFuture(() -> chat().setPrefixAsync(context, subject, prefix != null ? prefix : ""));
    }

    @Override
    public Effect<Optional<String>> getSuffix() {
        return Effect.fromFuture(() -> chat().getSuffixAsync(context, subject))
                .map(suffix -> present(suffix.orElse(null)));
    }

    /**
     * {@inheritDoc}
     * <p>
     * VaultUnlocked cannot remove a suffix, so it becomes empty instead.
     */
    @Override
    public Effect<Boolean> setSuffix(@Nullable final String suffix) {
        return Effect.fromFuture(() -> chat().setSuffixAsync(context, subject, suffix != null ? suffix : ""));
    }

    @Override
    public Effect<Optional<String>> getMetadata(final String key) {
        final InfoKey<Object> any = new InfoKey<>(key);
        return Effect.fromFuture(() -> chat().getAsync(context, subject, any))
                .map(value -> present(value.orElse(null)));
    }

    /**
     * {@inheritDoc}
     * <p>
     * VaultUnlocked cannot remove metadata, so it becomes empty instead.
     */
    @Override
    public Effect<Boolean> setMetadata(final String key, @Nullable final String value) {
        return Effect.fromFuture(
                () -> chat().setAsync(context, subject, InfoKey.stringKey(key), value != null ? value : "")
        );
    }
}
