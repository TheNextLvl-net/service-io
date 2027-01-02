package net.thenextlvl.diagnostics;

import dev.nonswag.effect.Effect;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * A precondition of a scenario, such as "a player is online". Before the setup runs, every requirement is evaluated;
 * if one is {@link Availability.Unavailable unavailable}, the scenario is {@link Status#SKIPPED skipped} with its
 * reason. If an evaluation fails or exceeds {@link RunOptions#requirementDeadline()}, the scenario fails.
 * <p>
 * The value of an available requirement can be read in steps with {@link Scope#get(Requirement)}. Requirements
 * compare by identity, so share one instance between the scenarios that need it.
 *
 * @param <T> the type of the value it provides
 * @since 3.0.0
 */
public interface Requirement<T extends @Nullable Object> {
    /**
     * Returns the name used in reports, such as {@code "online player"}.
     *
     * @return the name
     * @since 3.0.0
     */
    @Contract(pure = true)
    String name();

    /**
     * Returns an effect that checks whether the requirement is met. It is run once per scenario run.
     *
     * @return an effect producing the availability
     * @since 3.0.0
     */
    @CheckReturnValue
    @Contract(pure = true)
    Effect<Availability<T>> evaluate();

    /**
     * Creates a requirement from an effect, for example one that looks at the server on the server thread.
     *
     * @param name       the name used in reports
     * @param evaluation checks whether the requirement is met
     * @param <T>        the type of the value it provides
     * @return a new requirement
     * @since 3.0.0
     */
    @Contract(value = "_, _ -> new", pure = true)
    static <T extends @Nullable Object> Requirement<T> of(final String name, final Effect<Availability<T>> evaluation) {
        return new SimpleRequirement<>(name, evaluation);
    }

    /**
     * Creates a requirement that holds while a condition is true. The condition is checked on an async worker; use
     * {@link #of(String, Effect)} with {@link Effect#sync} for conditions that need the server thread.
     *
     * @param name      the name used in reports
     * @param condition whether the requirement is met
     * @param reason    why the scenario is skipped otherwise
     * @return a new requirement providing no value
     * @since 3.0.0
     */
    @Contract(value = "_, _, _ -> new", pure = true)
    static Requirement<@Nullable Void> when(final String name, final BooleanSupplier condition, final String reason) {
        Objects.requireNonNull(condition, "condition");
        Objects.requireNonNull(reason, "reason");
        return of(name, Effect.of(() -> condition.getAsBoolean()
                ? Availability.<@Nullable Void>available(null)
                : Availability.unavailable(reason)));
    }

    /**
     * Creates a requirement that holds while a value is present, and provides it to the steps.
     *
     * @param name   the name used in reports
     * @param value  looks the value up, on an async worker
     * @param reason why the scenario is skipped when there is none
     * @param <T>    the type of the value
     * @return a new requirement
     * @since 3.0.0
     */
    @Contract(value = "_, _, _ -> new", pure = true)
    static <T> Requirement<T> present(final String name, final Supplier<Optional<T>> value, final String reason) {
        Objects.requireNonNull(value, "value");
        Objects.requireNonNull(reason, "reason");
        return of(name, Effect.of(() -> value.get()
                .map(Availability::available)
                .orElseGet(() -> Availability.unavailable(reason))));
    }
}
