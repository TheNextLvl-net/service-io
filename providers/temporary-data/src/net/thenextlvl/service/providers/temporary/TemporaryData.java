package net.thenextlvl.service.providers.temporary;

import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.permission.PermissionHolder;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.NullMarked;

import java.util.Set;

/**
 * A user or group whose permissions and groups can expire.
 * <p>
 * The API cannot tell when something expires, so a conversion must not copy it: a temporary rank would never end.
 *
 * @param <H> the type of the holder
 */
@NullMarked
public interface TemporaryData<H extends PermissionHolder> {
    /**
     * Returns the same holder, which leaves out what expires when it lists what it has of its own.
     *
     * @return the holder without temporary data
     */
    @Contract(pure = true)
    H permanent();

    /**
     * Describes what the holder has of its own and will lose in the future.
     *
     * @return an effect that produces descriptions such as {@code Permission fly}
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Set<String>> getTemporary();
}
