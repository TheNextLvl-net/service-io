import org.jspecify.annotations.NullMarked;

/**
 * Lazy, composable descriptions of work with first-class thread contexts.
 */
@NullMarked
module net.thenextlvl.effect {
    exports net.thenextlvl.effect;

    requires static org.jetbrains.annotations;
    requires static org.jspecify;
}
