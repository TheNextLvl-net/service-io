package net.thenextlvl.service.permission;

import net.thenextlvl.effect.Effect;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;

/**
 * The answer of the default implementations to a change the provider does not support.
 */
final class Unsupported {
    private Unsupported() {
    }

    @CheckReturnValue
    @Contract(pure = true)
    static Effect<Boolean> change(final String what) {
        return Effect.defer(() -> Effect.fail(new UnsupportedOperationException(what + " not supported by this provider")));
    }
}
