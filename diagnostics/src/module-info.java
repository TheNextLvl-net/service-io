import org.jspecify.annotations.NullMarked;

/**
 * Scenarios that check services ahead of time, with deadlines, cleanup and structured reports, built on
 * {@code dev.nonswag.effect}.
 *
 * @since 3.0.0
 */
@NullMarked
module net.thenextlvl.diagnostics {
    exports net.thenextlvl.diagnostics;

    requires transitive dev.nonswag.effect;

    requires static org.jetbrains.annotations;
    requires static org.jspecify;
}
