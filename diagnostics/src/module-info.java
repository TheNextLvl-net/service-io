import org.jspecify.annotations.NullMarked;

/**
 * Scenarios that check services ahead of time, with deadlines, cleanup and structured reports, built on
 * {@code net.thenextlvl.effect}.
 */
@NullMarked
module net.thenextlvl.diagnostics {
    exports net.thenextlvl.diagnostics;

    requires transitive net.thenextlvl.effect;

    requires static org.jetbrains.annotations;
    requires static org.jspecify;
}
