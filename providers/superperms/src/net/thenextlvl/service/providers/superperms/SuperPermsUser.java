package net.thenextlvl.service.providers.superperms;

import net.kyori.adventure.util.TriState;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.permission.User;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The permissions of a player as Bukkit resolves them. Changes are made through a permission attachment of the plugin
 * and last until the player leaves. Players who are offline have no permissions and cannot be changed.
 */
@NullMarked
final class SuperPermsUser implements User {
    private final Plugin plugin;
    private final UUID uuid;

    SuperPermsUser(final Plugin plugin, final UUID uuid) {
        this.plugin = plugin;
        this.uuid = uuid;
    }

    private Optional<Player> player() {
        return Optional.ofNullable(plugin.getServer().getPlayer(uuid));
    }

    private Effect<Boolean> change(final Predicate<Player> change) {
        return Effect.defer(() -> player()
                .map(player -> Effect.on(PaperEffects.entity(player), () -> change.test(player)))
                .orElseGet(() -> Effect.succeed(false)));
    }

    @Override
    public UUID getUniqueId() {
        return uuid;
    }

    @Override
    public Optional<World> getWorld() {
        return Optional.empty();
    }

    @Override
    public User in(final World world) {
        return this;
    }

    @Override
    public Effect<TriState> checkPermission(final String permission) {
        return Effect.of(() -> getCachedPermission(permission).orElse(TriState.NOT_SET));
    }

    @Override
    public Optional<TriState> getCachedPermission(final String permission) {
        return player().map(player -> player.permissionValue(permission));
    }

    @Override
    public Effect<Map<String, Boolean>> getPermissions() {
        return Effect.of(() -> player().map(TransientPermissions::get).orElseGet(Map::of));
    }

    @Override
    public Effect<Boolean> setPermission(final String permission, final boolean value) {
        return change(player -> TransientPermissions.set(plugin, player, permission, value));
    }

    @Override
    public Effect<Boolean> removePermission(final String permission) {
        return change(player -> TransientPermissions.unset(player, permission));
    }
}
