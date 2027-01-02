package net.thenextlvl.diagnostics;

import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.util.Optional;

/**
 * The state one run of a scenario shares between its steps. Every run starts with an empty scope, so nothing leaks
 * from one run into the next.
 *
 * @since 3.0.0
 */
public interface Scope {
    /**
     * Returns the subject of the scenario being run.
     *
     * @return the subject, such as {@code "economy: SomeEconomy"}
     * @since 3.0.0
     */
    @Contract(pure = true)
    String subject();

    /**
     * Returns the name of the scenario being run.
     *
     * @return the scenario name
     * @since 3.0.0
     */
    @Contract(pure = true)
    String scenario();

    /**
     * Returns the value stored under a key.
     *
     * @param key the key
     * @param <T> the type of the value
     * @return the value
     * @throws IllegalStateException if no step stored a value under {@code key}
     * @since 3.0.0
     */
    @Contract(pure = true)
    <T> T get(Key<T> key);

    /**
     * Returns the value stored under a key, if any. Cleanup steps use this, since the step that would have stored
     * the value may have failed.
     *
     * @param key the key
     * @param <T> the type of the value
     * @return the value, or empty
     * @since 3.0.0
     */
    @Contract(pure = true)
    <T> Optional<T> find(Key<T> key);

    /**
     * Stores a value under a key, replacing any earlier value.
     *
     * @param key   the key
     * @param value the value
     * @param <T>   the type of the value
     * @since 3.0.0
     */
    <T> void put(Key<T> key, T value);

    /**
     * Returns the value an available requirement of the scenario provided, such as the online player it found.
     *
     * @param requirement a requirement the scenario declared
     * @param <T>         the type of the value
     * @return the value
     * @throws IllegalArgumentException if the scenario did not declare {@code requirement}
     * @since 3.0.0
     */
    @Contract(pure = true)
    <T extends @Nullable Object> T get(Requirement<T> requirement);

    /**
     * Adds a note to the step that is running, for example the value a check saw. Notes appear in the report.
     *
     * @param note the note
     * @since 3.0.0
     */
    void note(String note);
}
