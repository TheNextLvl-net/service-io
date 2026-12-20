package net.thenextlvl.service.plugin.diagnostics;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.thenextlvl.diagnostics.Status;
import net.thenextlvl.i18n.ComponentBundle;

import java.time.Duration;
import java.util.Locale;

/**
 * Translations the diagnostics messages share.
 */
final class Messages {
    private Messages() {
    }

    static Component status(final ComponentBundle bundle, final Audience audience, final Status status) {
        return bundle.component("service.diagnostics.status." + status.name().toLowerCase(Locale.ROOT).replace('_', '-'), audience);
    }

    static String duration(final Duration duration) {
        final var millis = duration.toMillis();
        if (millis < 1000) return millis + "ms";
        if (millis < 60_000) return String.format(Locale.ROOT, "%.1fs", millis / 1000d);
        return (millis / 60_000) + "m " + (millis % 60_000) / 1000 + "s";
    }
}
