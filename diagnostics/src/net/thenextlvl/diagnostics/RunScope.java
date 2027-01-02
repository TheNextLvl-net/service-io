package net.thenextlvl.diagnostics;

import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * The scope of one scenario run.
 */
final class RunScope implements Scope {
    private final Scenario scenario;
    private final Consumer<String> notes;
    private final Map<Key<?>, Object> values = new HashMap<>();
    private final Map<Requirement<?>, Optional<Object>> provided = new HashMap<>();

    RunScope(final Scenario scenario, final Consumer<String> notes) {
        this.scenario = scenario;
        this.notes = notes;
    }

    @Override
    public String subject() {
        return scenario.subject();
    }

    @Override
    public String scenario() {
        return scenario.name();
    }

    @Override
    public <T> T get(final Key<T> key) {
        return find(key).orElseThrow(() -> new IllegalStateException(
                "Nothing was stored under '" + key.name() + "'; did the step that stores it run?"
        ));
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> Optional<T> find(final Key<T> key) {
        Objects.requireNonNull(key, "key");
        synchronized (values) {
            return Optional.ofNullable((T) values.get(key));
        }
    }

    @Override
    public <T> void put(final Key<T> key, final T value) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(value, "value");
        synchronized (values) {
            values.put(key, value);
        }
    }

    void store(final Key<?> key, final Object value) {
        synchronized (values) {
            values.put(key, value);
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends @Nullable Object> T get(final Requirement<T> requirement) {
        Objects.requireNonNull(requirement, "requirement");
        final Optional<Object> value;
        synchronized (provided) {
            value = provided.get(requirement);
        }
        if (value == null) throw new IllegalArgumentException("Scenario '" + scenario.name()
                + "' does not declare the requirement '" + requirement.name() + "'");
        return (T) value.orElse(null);
    }

    void provide(final Requirement<?> requirement, @Nullable final Object value) {
        synchronized (provided) {
            provided.put(requirement, Optional.ofNullable(value));
        }
    }

    @Override
    public void note(final String note) {
        notes.accept(Objects.requireNonNull(note, "note"));
    }
}
