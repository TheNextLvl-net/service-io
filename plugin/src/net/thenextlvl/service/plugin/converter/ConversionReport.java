package net.thenextlvl.service.plugin.converter;

import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Collects everything that prevents a conversion or loses data during it.
 * <p>
 * Blockers are found before any data is written and abort the conversion.
 * Warnings describe data that was not copied completely.
 * Failures describe items that could not be converted at all.
 */
public final class ConversionReport {
    private final ConcurrentLinkedQueue<String> blockers = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<String> warnings = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<Failure> failures = new ConcurrentLinkedQueue<>();

    /**
     * Records a problem that makes the conversion lose data, found before anything is written.
     *
     * @param message the problem
     */
    public void block(final String message) {
        blockers.add(message);
    }

    /**
     * Records data that was not copied completely.
     *
     * @param message what was lost
     */
    public void warn(final String message) {
        warnings.add(message);
    }

    /**
     * Records a warning unless the operation succeeded.
     *
     * @param success whether the operation succeeded
     * @param message what was lost if it did not
     */
    public void expect(final boolean success, final String message) {
        if (!success) warn(message);
    }

    /**
     * Records a warning unless the copied value matches the source value.
     *
     * @param expected the source value
     * @param actual   the value read back from the target
     * @param what     a description of the value
     */
    public void expectEqual(@Nullable final Object expected, @Nullable final Object actual, final String what) {
        if (!Objects.equals(expected, actual))
            warn(what + " was not copied (expected " + expected + " but got " + actual + ")");
    }

    /**
     * Records an item that could not be converted.
     *
     * @param item  a description of the item
     * @param cause the reason
     */
    public void fail(final String item, final Throwable cause) {
        failures.add(new Failure(item, cause));
    }

    public @Unmodifiable List<String> blockers() {
        return List.copyOf(blockers);
    }

    public @Unmodifiable List<String> warnings() {
        return List.copyOf(warnings);
    }

    public @Unmodifiable List<Failure> failures() {
        return List.copyOf(failures);
    }

    public boolean isBlocked() {
        return !blockers.isEmpty();
    }

    public record Failure(String item, Throwable cause) {
    }
}
