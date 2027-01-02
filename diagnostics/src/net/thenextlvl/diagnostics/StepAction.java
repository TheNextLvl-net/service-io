package net.thenextlvl.diagnostics;

import dev.nonswag.effect.Effect;
import org.jspecify.annotations.Nullable;

/**
 * The work of a step: makes the effect to run from the scenario's {@link Scope}. The step passes if the effect
 * succeeds within the step's deadline.
 * <p>
 * Every step starts on a fresh async worker task, so a step that blocks cannot delay its own timeout. Use
 * {@link Effect#sync} or {@link Effect#on} for work that must run on the server thread or another context.
 *
 * @param <T> the type of the value the effect produces
 * @since 3.0.0
 */
@FunctionalInterface
public interface StepAction<T extends @Nullable Object> {
    /**
     * Makes the effect of this step. Throwing fails the step like a failing effect.
     *
     * @param scope the state of this scenario run
     * @return the effect to run
     * @throws Exception if the step cannot even start
     * @since 3.0.0
     */
    Effect<? extends T> run(Scope scope) throws Exception;
}
