package net.thenextlvl.service.providers.luckperms;

import net.luckperms.api.LuckPerms;
import net.luckperms.api.LuckPermsProvider;
import net.luckperms.api.platform.PlayerAdapter;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.effect.KeyedLock;
import net.thenextlvl.service.DoNotWrap;
import net.thenextlvl.service.permission.Group;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.permission.User;
import net.thenextlvl.service.permission.feature.GroupManagement;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@DoNotWrap
@NullMarked
public final class LuckPermsPermissionController implements PermissionController, GroupManagement {
    private final LuckPerms luckPerms = LuckPermsProvider.get();
    private final PlayerAdapter<Player> players = luckPerms.getPlayerAdapter(Player.class);
    private final KeyedLock<Object> locks = new KeyedLock<>();
    private final Plugin plugin;

    public LuckPermsPermissionController(final Plugin plugin) {
        this.plugin = plugin;
    }

    LuckPerms luckPerms() {
        return luckPerms;
    }

    PlayerAdapter<Player> players() {
        return players;
    }

    KeyedLock<Object> locks() {
        return locks;
    }

    @Override
    public Plugin getPlugin() {
        return plugin;
    }

    @Override
    public String getName() {
        return "LuckPerms";
    }

    @Override
    public User getUser(final UUID player) {
        return new LuckPermsUser(this, player, null, false);
    }

    @Override
    public Group getGroup(final String name) {
        return new LuckPermsGroup(this, name, null, false);
    }

    @Override
    public Effect<Set<Group>> getGroups() {
        return Effect.of(() -> luckPerms.getGroupManager().getLoadedGroups().stream()
                .map(group -> getGroup(group.getName()))
                .collect(Collectors.toUnmodifiableSet()));
    }

    @Override
    public Effect<Boolean> createGroup(final Group group) {
        return new LuckPermsGroup(this, group.getName(), null, false).create();
    }

    @Override
    public Effect<Boolean> deleteGroup(final Group group) {
        return new LuckPermsGroup(this, group.getName(), null, false).delete();
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return type.isInstance(luckPerms) ? Optional.of(type.cast(luckPerms)) : Optional.empty();
    }
}
