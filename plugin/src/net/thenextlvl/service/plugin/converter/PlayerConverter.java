package net.thenextlvl.service.plugin.converter;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Controller;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;

abstract class PlayerConverter<C extends Controller> extends Converter<C> {
    protected PlayerConverter(final Plugin plugin, final C source, final C target) {
        super(plugin, source, target);
    }

    @Override
    public Effect<@Nullable Void> convert() {
        return Effect.defer(() -> isolateAll(Arrays.asList(plugin.getServer().getOfflinePlayers()),
                player -> "player " + describe(player), this::convert));
    }

    /**
     * Converts the data of one player.
     *
     * @param player the player
     * @return a lazy effect that completes once the player's data is converted
     */
    @CheckReturnValue
    @Contract(pure = true)
    public abstract Effect<@Nullable Void> convert(OfflinePlayer player);
}
