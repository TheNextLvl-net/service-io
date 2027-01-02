package net.thenextlvl.service.hologram.line;

import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;

import java.time.Duration;
import java.util.List;

/**
 * A line that shows one of its pages after the other and starts over after the last one. Few plugins have such lines, so
 * check {@link net.thenextlvl.service.hologram.HologramController#canDisplay(List)} first.
 * <p>
 * This is not related to the {@linkplain net.thenextlvl.service.hologram.feature.Pages pages of a hologram}, which
 * players turn themselves.
 *
 * @param pages    the pages, at least one, none of which is paged itself. A page without settings has those of the line
 * @param interval how long each page is shown, at least one tick
 * @param settings what the line has besides its content
 * @since 3.0.0
 */
public record PagedLine(
        @Unmodifiable List<HologramLine> pages, Duration interval,
        LineSettings settings
) implements HologramLine {
    private static final Duration TICK = Duration.ofMillis(50);

    /**
     * Creates a line with pages.
     *
     * @throws IllegalArgumentException if there are no pages, a page is paged itself or the interval is too short
     * @since 3.0.0
     */
    public PagedLine {
        pages = List.copyOf(pages);
        if (pages.isEmpty()) throw new IllegalArgumentException("A paged line needs at least one page");
        if (pages.stream().anyMatch(PagedLine.class::isInstance))
            throw new IllegalArgumentException("A page cannot be paged itself");
        if (interval.compareTo(TICK) < 0)
            throw new IllegalArgumentException("The interval must be at least one tick: " + interval);
    }

    /**
     * Creates a line with the default settings.
     *
     * @param pages    the pages, at least one, none of which is paged itself
     * @param interval how long each page is shown, at least one tick
     * @since 3.0.0
     */
    public PagedLine(final List<? extends HologramLine> pages, final Duration interval) {
        this(List.copyOf(pages), interval, LineSettings.DEFAULT);
    }

    /**
     * Returns a page as it is shown, which is with the settings of the line if it has none itself.
     *
     * @param index the index of the page
     * @return the page
     * @throws IndexOutOfBoundsException if there is no such page
     * @since 3.0.0
     */
    @Contract(pure = true)
    public HologramLine page(final int index) {
        final var page = pages.get(index);
        return page.settings().equals(LineSettings.DEFAULT) ? page.withSettings(settings) : page;
    }

    @Override
    public PagedLine withSettings(final LineSettings settings) {
        return new PagedLine(pages, interval, settings);
    }
}
