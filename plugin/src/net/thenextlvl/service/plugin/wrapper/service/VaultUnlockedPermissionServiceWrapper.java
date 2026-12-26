package net.thenextlvl.service.plugin.wrapper.service;

import net.milkbowl.vault2.chat.Chat;
import net.milkbowl.vault2.permission.Permission;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.permission.Group;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.User;
import net.thenextlvl.service.plugin.wrapper.Wrapper;
import net.thenextlvl.service.plugin.wrapper.service.model.VaultUnlockedGroup;
import net.thenextlvl.service.plugin.wrapper.service.model.VaultUnlockedUser;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The permissions and the prefixes of a plugin, which are two services on VaultUnlocked. They are looked up on each call,
 * because the plugin can register them in any order.
 */
@NullMarked
public final class VaultUnlockedPermissionServiceWrapper implements PermissionController, Wrapper {
    private final Supplier<@Nullable Permission> permission;
    private final Supplier<@Nullable Chat> chat;
    private final Plugin provider;
    private final String name;

    /**
     * Creates the wrapper.
     *
     * @param name       the name of the provider on VaultUnlocked
     * @param permission looks up the permission provider
     * @param chat       looks up the chat provider, {@code null} if there is none
     * @param provider   the plugin
     */
    public VaultUnlockedPermissionServiceWrapper(
            final String name, final Supplier<@Nullable Permission> permission,
            final Supplier<@Nullable Chat> chat, final Plugin provider
    ) {
        this.permission = permission;
        this.chat = chat;
        this.provider = provider;
        this.name = name + " (VaultUnlocked)";
    }

    private Permission permission() {
        return Objects.requireNonNull(permission.get(), "There is no permission provider on VaultUnlocked");
    }

    @Override
    public User getUser(final UUID player) {
        return getUser(provider.getServer().getOfflinePlayer(player));
    }

    @Override
    public User getUser(final OfflinePlayer player) {
        return new VaultUnlockedUser(permission(), chat.get(), player, null);
    }

    @Override
    public boolean supportsGroups() {
        return permission().hasGroupSupport();
    }

    @Override
    public boolean supportsPrefixes() {
        return chat.get() != null;
    }

    @Override
    public Group getGroup(final String name) {
        if (!supportsGroups()) return PermissionController.super.getGroup(name);
        return new VaultUnlockedGroup(permission(), chat.get(), name, null);
    }

    @Override
    public Effect<Set<Group>> getGroups() {
        return Effect.of(() -> supportsGroups()
                ? Arrays.stream(permission().getGroups()).distinct().map(this::getGroup).collect(Collectors.toUnmodifiableSet())
                : Set.of());
    }

    @Override
    public Plugin getPlugin() {
        return provider;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Stream.of(permission, chat).map(Supplier::get).filter(type::isInstance).map(type::cast).findFirst();
    }
}
