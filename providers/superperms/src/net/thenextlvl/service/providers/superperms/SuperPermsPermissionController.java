package net.thenextlvl.service.providers.superperms;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.DoNotWrap;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.PermissionHolder;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

@DoNotWrap
@NullMarked
public record SuperPermsPermissionController(Plugin plugin) implements PermissionController {
    @Override
    public Effect<PermissionHolder> loadPermissionHolder(final OfflinePlayer player) {
        return Effect.of(() -> getPermissionHolder(player).orElse(NoOpHolder.INSTANCE));
    }

    @Override
    public Effect<PermissionHolder> loadPermissionHolder(final OfflinePlayer player, final World world) {
        return loadPermissionHolder(player);
    }

    @Override
    public Optional<PermissionHolder> getPermissionHolder(final OfflinePlayer player) {
        final var onlinePlayer = player.getPlayer();
        return Optional.ofNullable(onlinePlayer).map(online -> new SuperPermsPermissionHolder(plugin, online));
    }

    @Override
    public Optional<PermissionHolder> getPermissionHolder(final OfflinePlayer player, final World world) {
        return getPermissionHolder(player);
    }

    private Optional<PermissionHolder> getPermissionHolder(@Nullable final Player player) {
        return Optional.ofNullable(player).map(online -> new SuperPermsPermissionHolder(plugin, online));
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "SuperPerms";
    }
}
