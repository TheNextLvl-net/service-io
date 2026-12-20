package net.thenextlvl.service.providers.luckperms;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.context.ImmutableContextSet;
import net.luckperms.api.query.QueryOptions;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.DoNotWrap;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.PermissionHolder;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;

import java.util.Optional;

@DoNotWrap
@NullMarked
public final class LuckPermsPermissionController implements PermissionController {
    private final LuckPerms luckPerms = LuckPermsProvider.get();
    private final Plugin plugin;

    public LuckPermsPermissionController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Effect<PermissionHolder> loadPermissionHolder(final OfflinePlayer player) {
        return Effect.fromFuture(() -> luckPerms.getUserManager().loadUser(player.getUniqueId())).map(user ->
                new LuckPermsPermissionHolder(user, QueryOptions.defaultContextualOptions()));
    }

    @Override
    public Effect<PermissionHolder> loadPermissionHolder(final OfflinePlayer player, final World world) {
        return Effect.fromFuture(() -> luckPerms.getUserManager().loadUser(player.getUniqueId())).map(user -> {
            final var context = QueryOptions.contextual(ImmutableContextSet.of("world", world.getName()));
            return new LuckPermsPermissionHolder(user, context);
        });
    }

    @Override
    public Optional<PermissionHolder> getPermissionHolder(final OfflinePlayer player) {
        return Optional.ofNullable(luckPerms.getUserManager().getUser(player.getUniqueId()))
                .map(user -> new LuckPermsPermissionHolder(user, QueryOptions.defaultContextualOptions()));
    }

    @Override
    public Optional<PermissionHolder> getPermissionHolder(final OfflinePlayer player, final World world) {
        return Optional.ofNullable(luckPerms.getUserManager().getUser(player.getUniqueId())).map(user -> {
            final var context = QueryOptions.contextual(ImmutableContextSet.of("world", world.getName()));
            return new LuckPermsPermissionHolder(user, context);
        });
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "LuckPerms";
    }
}
