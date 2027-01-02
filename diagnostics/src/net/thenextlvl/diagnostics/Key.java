package net.thenextlvl.diagnostics;

import org.jetbrains.annotations.Contract;

import java.util.Objects;

/**
 * Names a value that steps of one scenario run share through their {@link Scope}, for example the account the first
 * step created. Keys compare by identity, so declare each one once, typically as a constant.
 *
 * <pre>{@code
 * static final Key<UUID> ACCOUNT = Key.of("account");
 * }</pre>
 *
 * @param <T> the type of the value
 * @since 3.0.0
 */
public final class Key<T> {
    private final String name;

    private Key(final String name) {
        this.name = name;
    }

    /**
     * Creates a key.
     *
     * @param name the name used in messages
     * @param <T>  the type of the value
     * @return a new key
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public static <T> Key<T> of(final String name) {
        return new Key<>(Objects.requireNonNull(name, "name"));
    }

    /**
     * Returns the name used in messages.
     *
     * @return the name
     * @since 3.0.0
     */
    @Contract(pure = true)
    public String name() {
        return name;
    }

    @Override
    @Contract(pure = true)
    public String toString() {
        return "Key[" + name + "]";
    }
}
