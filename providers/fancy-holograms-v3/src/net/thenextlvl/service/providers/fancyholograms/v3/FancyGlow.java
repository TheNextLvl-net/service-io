package net.thenextlvl.service.providers.fancyholograms.v3;

import com.fancyinnovations.fancyholograms.api.data.DisplayHologramData;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.Locale;

/**
 * Accesses the glow color of FancyHolograms. Its type is part of FancyLib, which FancyNpcs has its own copy of, so
 * referring to it by name fails with a {@link LinkageError} on servers with both plugins.
 */
@NullMarked
final class FancyGlow {
    private static final String DISABLED = "DISABLED";
    private static final Method GETTER;
    private static final Method SETTER;

    static {
        try {
            GETTER = DisplayHologramData.class.getMethod("getGlowingColor");
            SETTER = DisplayHologramData.class.getMethod("setGlowingColor", GETTER.getReturnType());
        } catch (final NoSuchMethodException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private FancyGlow() {
    }

    static @Nullable Color read(final DisplayHologramData data) {
        try {
            final var color = GETTER.invoke(data);
            if (!(color instanceof final Enum<?> constant) || constant.name().equals(DISABLED)) return null;
            final var named = NamedTextColor.NAMES.value(constant.name().toLowerCase(Locale.ROOT));
            return named != null ? Color.fromRGB(named.value()) : null;
        } catch (final ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to read the glow color", e);
        }
    }

    /**
     * Sets the closest of the 16 colors FancyHolograms has.
     */
    static void write(final DisplayHologramData data, @Nullable final Color color) {
        final var name = color == null ? DISABLED
                : NamedTextColor.nearestTo(TextColor.color(color.asRGB())).toString().toUpperCase(Locale.ROOT);
        try {
            for (final var constant : GETTER.getReturnType().getEnumConstants()) {
                if (((Enum<?>) constant).name().equals(name)) SETTER.invoke(data, constant);
            }
        } catch (final ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to change the glow color", e);
        }
    }
}
