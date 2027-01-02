package net.thenextlvl.service.plugin.wrapper.vaultunlocked;

import dev.nonswag.effect.Effect;
import net.milkbowl.vault2.chat.ChatUnlocked;
import net.milkbowl.vault2.chat.InfoKey;
import net.milkbowl.vault2.helper.context.Context;
import net.milkbowl.vault2.helper.subject.Subject;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.PermissionHolder;
import net.thenextlvl.service.permission.feature.Groups;
import net.thenextlvl.service.permission.feature.Metadata;
import net.thenextlvl.service.permission.feature.Prefixes;
import net.thenextlvl.service.plugin.wrapper.Blocking;
import net.thenextlvl.service.plugin.wrapper.Wrapper;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/**
 * Prefixes, suffixes and metadata on the current API of VaultUnlocked.
 * <p>
 * Metadata is text, and an {@link InfoKey} does not know the type of its value. {@link #get} can therefore only
 * answer keys for text, while {@link #getOrDefault} converts to the type of the default value.
 */
@NullMarked
public final class ChatUnlockedServiceWrapper implements ChatUnlocked, Wrapper {
    private final PermissionController controller;
    private final Subjects subjects;

    public ChatUnlockedServiceWrapper(final PermissionController controller, final Plugin plugin) {
        this.controller = controller;
        this.subjects = new Subjects(controller, plugin.getServer());
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public String getName() {
        return controller.getName();
    }

    @Override
    public boolean hasGroupSupport() {
        return controller.hasFeature(Groups.class);
    }

    @Override
    public Optional<String> getPrefix(final Context context, final Subject subject) {
        return cached(context, subject, Prefixes::getCachedPrefix)
                .or(() -> await(prefixes(context, subject, Prefixes::getPrefix, Optional.empty()), Optional.empty()));
    }

    @Override
    public CompletableFuture<Optional<String>> getPrefixAsync(final Context context, final Subject subject) {
        final var cached = cached(context, subject, Prefixes::getCachedPrefix);
        if (cached.isPresent()) return CompletableFuture.completedFuture(cached);
        return prefixes(context, subject, Prefixes::getPrefix, Optional.empty()).toFuture();
    }

    @Override
    public Optional<String> getSuffix(final Context context, final Subject subject) {
        return cached(context, subject, Prefixes::getCachedSuffix)
                .or(() -> await(prefixes(context, subject, Prefixes::getSuffix, Optional.empty()), Optional.empty()));
    }

    @Override
    public CompletableFuture<Optional<String>> getSuffixAsync(final Context context, final Subject subject) {
        final var cached = cached(context, subject, Prefixes::getCachedSuffix);
        if (cached.isPresent()) return CompletableFuture.completedFuture(cached);
        return prefixes(context, subject, Prefixes::getSuffix, Optional.empty()).toFuture();
    }

    @Override
    public boolean setPrefix(final Context context, final Subject subject, final String prefix) {
        return await(prefix(context, subject, prefix), false);
    }

    @Override
    public CompletableFuture<Boolean> setPrefixAsync(
            final Context context, final Subject subject, final String prefix
    ) {
        return prefix(context, subject, prefix).toFuture();
    }

    @Override
    public boolean copyPrefix(final Context context, final Subject from, final Subject to) {
        return await(copiedPrefix(context, from, to), false);
    }

    @Override
    public CompletableFuture<Boolean> copyPrefixAsync(final Context context, final Subject from, final Subject to) {
        return copiedPrefix(context, from, to).toFuture();
    }

    @Override
    public boolean setSuffix(final Context context, final Subject subject, final String suffix) {
        return await(suffix(context, subject, suffix), false);
    }

    @Override
    public CompletableFuture<Boolean> setSuffixAsync(
            final Context context, final Subject subject, final String suffix
    ) {
        return suffix(context, subject, suffix).toFuture();
    }

    @Override
    public boolean copySuffix(final Context context, final Subject from, final Subject to) {
        return await(copiedSuffix(context, from, to), false);
    }

    @Override
    public CompletableFuture<Boolean> copySuffixAsync(final Context context, final Subject from, final Subject to) {
        return copiedSuffix(context, from, to).toFuture();
    }

    @Override
    public <T> Optional<T> get(final Context context, final Subject subject, final InfoKey<T> key) {
        return text(await(metadata(context, subject, key), Optional.empty()));
    }

    @Override
    public <T> CompletableFuture<Optional<T>> getAsync(
            final Context context, final Subject subject, final InfoKey<T> key
    ) {
        return metadata(context, subject, key).map(ChatUnlockedServiceWrapper::<T>text).toFuture();
    }

    @Override
    public <T> @Nullable T getOrDefault(
            final Context context, final Subject subject, final InfoKey<T> key, @Nullable final T defaultValue
    ) {
        final var value = await(metadata(context, subject, key), Optional.empty());
        if (value.isEmpty()) return defaultValue;
        try {
            @SuppressWarnings("unchecked") final var converted = (T) switch (defaultValue) {
                case final Integer ignored -> Integer.valueOf(value.get());
                case final Double ignored -> Double.valueOf(value.get());
                case final Boolean ignored -> Boolean.valueOf(value.get());
                case null, default -> value.get();
            };
            return converted;
        } catch (final NumberFormatException e) {
            return defaultValue;
        }
    }

    @Override
    public <T> boolean set(
            final Context context, final Subject subject, final InfoKey<T> key, @Nullable final T value
    ) {
        return await(metadata(context, subject, key, value), false);
    }

    @Override
    public <T> CompletableFuture<Boolean> setAsync(
            final Context context, final Subject subject, final InfoKey<T> key, @Nullable final T value
    ) {
        return metadata(context, subject, key, value).toFuture();
    }

    @SuppressWarnings("unchecked")
    private static <T> Optional<T> text(final Optional<String> value) {
        return (Optional<T>) value;
    }

    private Optional<String> cached(
            final Context context, final Subject subject, final Function<Prefixes, Optional<String>> reader
    ) {
        return subjects.user(context, subject).flatMap(user -> user.getFeature(Prefixes.class)).flatMap(reader);
    }

    @CheckReturnValue
    @Contract(pure = true)
    private Effect<Boolean> prefix(final Context context, final Subject subject, final String prefix) {
        return prefixes(context, subject, found -> found.setPrefix(value(prefix)), false);
    }

    @CheckReturnValue
    @Contract(pure = true)
    private Effect<Boolean> suffix(final Context context, final Subject subject, final String suffix) {
        return prefixes(context, subject, found -> found.setSuffix(value(suffix)), false);
    }

    @CheckReturnValue
    @Contract(pure = true)
    private Effect<Boolean> copiedPrefix(final Context context, final Subject from, final Subject to) {
        return prefixes(context, from, Prefixes::getPrefix, Optional.empty()).flatMap(prefix -> prefix
                .map(present -> prefix(context, to, present)).orElseGet(() -> Effect.succeed(false)));
    }

    @CheckReturnValue
    @Contract(pure = true)
    private Effect<Boolean> copiedSuffix(final Context context, final Subject from, final Subject to) {
        return prefixes(context, from, Prefixes::getSuffix, Optional.empty()).flatMap(suffix -> suffix
                .map(present -> suffix(context, to, present)).orElseGet(() -> Effect.succeed(false)));
    }

    @CheckReturnValue
    @Contract(pure = true)
    private Effect<Optional<String>> metadata(final Context context, final Subject subject, final InfoKey<?> key) {
        return feature(
                context, subject, Metadata.class, metadata -> metadata.getMetadata(key.node()), Optional.empty()
        );
    }

    @CheckReturnValue
    @Contract(pure = true)
    private Effect<Boolean> metadata(
            final Context context, final Subject subject, final InfoKey<?> key, @Nullable final Object value
    ) {
        return feature(context, subject, Metadata.class,
                metadata -> metadata.setMetadata(key.node(), value != null ? value.toString() : null), false);
    }

    @CheckReturnValue
    @Contract(pure = true)
    private <T> Effect<T> prefixes(
            final Context context, final Subject subject, final Function<Prefixes, Effect<T>> action, final T missing
    ) {
        return feature(context, subject, Prefixes.class, action, missing);
    }

    @CheckReturnValue
    @Contract(pure = true)
    private <F extends Feature, T> Effect<T> feature(
            final Context context, final Subject subject, final Class<F> type,
            final Function<F, Effect<T>> action, final T missing
    ) {
        return subjects.find(context, subject).flatMap(found -> found
                .flatMap((final PermissionHolder holder) -> holder.getFeature(type))
                .map(action)
                .orElseGet(() -> Effect.succeed(missing)));
    }

    private static @Nullable String value(final String value) {
        return value.isEmpty() ? null : value;
    }

    private <T> T await(final Effect<T> effect, final T fallback) {
        return Blocking.await(effect, fallback, controller.getName());
    }
}
