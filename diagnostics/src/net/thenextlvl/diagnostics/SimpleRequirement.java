package net.thenextlvl.diagnostics;

import net.thenextlvl.effect.Effect;
import org.jspecify.annotations.Nullable;

import java.util.Objects;

/**
 * A requirement made of a name and an effect, compared by identity.
 */
final class SimpleRequirement<T extends @Nullable Object> implements Requirement<T> {
    private final String name;
    private final Effect<Availability<T>> evaluation;

    SimpleRequirement(final String name, final Effect<Availability<T>> evaluation) {
        this.name = Objects.requireNonNull(name, "name");
        this.evaluation = Objects.requireNonNull(evaluation, "evaluation");
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public Effect<Availability<T>> evaluate() {
        return evaluation;
    }

    @Override
    public String toString() {
        return "Requirement[" + name + "]";
    }
}
