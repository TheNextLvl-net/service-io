package net.thenextlvl.service.permission.feature;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.Feature;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

import java.util.OptionalInt;

/**
 * Supported by {@link net.thenextlvl.service.permission.Group groups} that have a weight. What a user inherits from the
 * group with the highest weight takes precedence.
 *
 * @since 3.0.0
 */
public interface Weight extends Feature {
    /**
     * Returns the weight of the group.
     *
     * @return a lazy effect that produces the weight, or empty if it is not set
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<OptionalInt> getWeight();

    /**
     * Replaces the weight of the group.
     *
     * @param weight the weight
     * @return a lazy effect that produces whether something changed
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Boolean> setWeight(int weight);
}
