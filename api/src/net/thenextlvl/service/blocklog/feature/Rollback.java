package net.thenextlvl.service.blocklog.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.blocklog.LogAction;
import net.thenextlvl.service.blocklog.LogQuery;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.util.Set;

/**
 * Block logs that can undo changes.
 * <p>
 * The {@link LogQuery#limit() limit} of the query is ignored, everything that matches is undone. Actions that are not
 * among {@link #getActions()} are left out. Some plugins log a block that was replaced as destroyed, so ask for both
 * {@link LogAction#PLACE} and {@link LogAction#DESTROY} to get it back.
 *
 * @since 3.0.0
 */
public interface Rollback extends Feature {
    /**
     * Returns what can be undone.
     *
     * @return the actions
     * @since 3.0.0
     */
    @Unmodifiable
    @Contract(pure = true)
    Set<LogAction> getActions();

    /**
     * Undoes changes.
     *
     * @param query which changes to undo
     * @return an effect with the number of changes that were undone. It fails with an
     * {@link UnsupportedOperationException} if the plugin cannot undo changes by such a query
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Integer> rollback(LogQuery query);

    /**
     * Makes changes again that were undone.
     *
     * @param query which changes to make again
     * @return an effect with the number of changes that were made again. It fails with an
     * {@link UnsupportedOperationException} if the plugin cannot restore changes by such a query
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Integer> restore(LogQuery query);
}
