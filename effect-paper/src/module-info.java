import org.jspecify.annotations.NullMarked;

/**
 * Paper and Folia contexts for {@code dev.nonswag.effect}.
 *
 * @since 3.0.0
 */
@NullMarked
module net.thenextlvl.effect.paper {
    exports net.thenextlvl.effect.paper;

    requires net.kyori.adventure.text.logger.slf4j;
    requires org.slf4j;
    requires paper.api;
    requires transitive dev.nonswag.effect;

    requires static org.jetbrains.annotations;
    requires static org.jspecify;
}
