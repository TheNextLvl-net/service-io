package net.thenextlvl.service.providers.superperms;

import net.thenextlvl.service.DoNotWrap;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.User;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;

import java.util.UUID;

/**
 * Bukkit's own permissions, for servers without a permission plugin.
 */
@DoNotWrap
@NullMarked
public final class SuperPermsPermissionController implements PermissionController {
    private final Plugin plugin;

    public SuperPermsPermissionController(final Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public User getUser(final UUID player) {
        return new SuperPermsUser(plugin, player);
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
