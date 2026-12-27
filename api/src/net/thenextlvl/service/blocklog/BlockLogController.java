package net.thenextlvl.service.blocklog;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Controller;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.List;

/**
 * Finds out who changed which block or container.
 * <pre>{@code
 * Services.require(BlockLogController.class)
 *         .lookup(LogQuery.at(block.getLocation(), Duration.ofDays(7)))
 *         .tap(entries -> entries.forEach(entry -> player.sendMessage(entry.actor().name())))
 *         .fork();
 * }</pre>
 * Changes of players and of the world are logged by the plugin itself. Changes that a plugin makes can be added with
 * {@link net.thenextlvl.service.blocklog.feature.Recording Recording}, and
 * {@link net.thenextlvl.service.blocklog.feature.Rollback Rollback} undoes what a query finds.
 *
 * @since 3.0.0
 */
public interface BlockLogController extends Controller {
    /**
     * Looks up what was changed. Changes of the last seconds may be missing, because plugins write them with a delay.
     *
     * @param query what to look for
     * @return an effect with the entries, the latest at the beginning
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<@Unmodifiable List<LogEntry>> lookup(LogQuery query);
}
