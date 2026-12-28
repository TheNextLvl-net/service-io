import org.jspecify.annotations.NullMarked;

/**
 * Paper and Folia contexts for {@code net.thenextlvl.effect}.
 */
@NullMarked
module net.thenextlvl.effect.paper {
    exports net.thenextlvl.effect.paper;

    requires net.kyori.adventure.text.logger.slf4j;
    requires org.slf4j;
    requires paper.api;
    requires transitive net.thenextlvl.effect;

    requires static org.jetbrains.annotations;
    requires static org.jspecify;
}
