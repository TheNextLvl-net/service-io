package net.thenextlvl.diagnostics;

import net.thenextlvl.effect.Effect;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegistryTest extends DiagnosticsTestBase {
    private static Scenario of(final String subject, final String name) {
        return Scenario.builder(subject, name).readOnly().step("ok", scope -> Effect.succeed(1)).build();
    }

    @Test
    void registerAndUnregister() {
        final var a = of("economy: A", "one");
        final var b = of("economy: B", "one");
        final var registration = diagnostics.register(a);
        diagnostics.register(b);
        assertEquals(List.of(a, b), diagnostics.scenarios());
        assertEquals(Set.of("economy: A", "economy: B"), diagnostics.subjects());
        assertEquals(List.of(b), diagnostics.scenarios(Selection.subject("economy: B")));
        registration.unregister();
        registration.unregister();
        assertEquals(List.of(b), diagnostics.scenarios());
        assertTrue(diagnostics.unregister(b));
        assertFalse(diagnostics.unregister(b));
    }

    @Test
    void duplicatesAreRejected() {
        diagnostics.register(of("s", "one"));
        assertThrows(IllegalArgumentException.class, () -> diagnostics.register(of("s", "one")));
        diagnostics.register(of("other", "one"));
    }

    @Test
    void unregisterSubject() {
        diagnostics.register(of("s", "one"));
        diagnostics.register(of("s", "two"));
        diagnostics.register(of("t", "one"));
        assertEquals(2, diagnostics.unregisterSubject("s"));
        assertEquals(Set.of("t"), diagnostics.subjects());
    }

    @Test
    void selections() {
        final var a = of("s", "one");
        final var b = of("t", "two");
        diagnostics.register(a);
        diagnostics.register(b);
        assertEquals(List.of(a, b), diagnostics.scenarios(Selection.subject("s").or(Selection.scenario("t", "two"))));
        assertEquals(List.of(), diagnostics.scenarios(Selection.subject("s").and(Selection.subject("t"))));
    }
}
