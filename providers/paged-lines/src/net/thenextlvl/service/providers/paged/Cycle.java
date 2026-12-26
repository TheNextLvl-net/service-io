package net.thenextlvl.service.providers.paged;

import net.kyori.adventure.text.Component;
import net.thenextlvl.service.hologram.line.HologramLine;
import net.thenextlvl.service.hologram.line.PagedLine;
import net.thenextlvl.service.hologram.line.TextLine;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.IntStream;

/**
 * The paged lines of one hologram and what the plugin shows of them.
 * <p>
 * A line takes as many rows as its highest page, so that the other lines stay where they are when it is turned.
 */
@NullMarked
final class Cycle {
    final List<List<HologramLine>> lines;
    final AtomicBoolean turning = new AtomicBoolean();
    private final long start;
    private volatile List<Integer> shown = List.of();
    /**
     * What the plugin made of the lines, or {@code null} while they are written.
     */
    volatile @Nullable List<List<HologramLine>> written;
    /**
     * Whether the lines were saved before the server started.
     */
    final boolean loaded;
    /**
     * Whether the plugin had the hologram already. It can load or register it later.
     */
    volatile boolean seen;

    Cycle(final List<? extends List<? extends HologramLine>> lines, final @Nullable List<List<HologramLine>> written, final long now) {
        this.lines = lines.stream().map(List::<HologramLine> copyOf).toList();
        this.written = written;
        this.loaded = written != null;
        this.start = now;
    }

    static boolean isPaged(final List<? extends List<? extends HologramLine>> lines) {
        return lines.stream().flatMap(List::stream).anyMatch(PagedLine.class::isInstance);
    }

    /**
     * Returns the page each paged line shows at a time.
     */
    List<Integer> pagesAt(final long now) {
        return lines.stream().flatMap(List::stream).filter(PagedLine.class::isInstance).map(PagedLine.class::cast)
                .map(line -> (int) ((now - start) / line.interval().toNanos() % line.pages().size())).toList();
    }

    boolean isDue(final long now) {
        return !shown.equals(pagesAt(now));
    }

    /**
     * Returns the rows to show at a time.
     *
     * @param current the current rows, which are kept for lines that are not paged, or {@code null} to write all
     */
    List<List<HologramLine>> rowsAt(final long now, final @Nullable List<List<HologramLine>> current) {
        final var pages = pagesAt(now);
        shown = pages;
        final var rows = new ArrayList<List<HologramLine>>();
        var paged = 0;
        for (var index = 0; index < lines.size(); index++) {
            final var page = new ArrayList<HologramLine>();
            for (final var line : lines.get(index)) {
                if (line instanceof final PagedLine turned) page.addAll(rows(turned, pages.get(paged++)));
                else if (current == null) page.addAll(rows(line));
                else page.addAll(current.get(index).subList(page.size(), page.size() + rows(line).size()));
            }
            rows.add(List.copyOf(page));
        }
        return List.copyOf(rows);
    }

    /**
     * Checks whether the rows are those of this cycle, on any page. They are not if the hologram was changed without
     * ServiceIO, such as with a command of the plugin.
     */
    boolean matches(final List<List<HologramLine>> rows) {
        final var expected = written;
        if (expected == null) return true;
        if (rows.size() != expected.size()) return false;
        for (var index = 0; index < rows.size(); index++) {
            if (rows.get(index).size() != expected.get(index).size()) return false;
            if (index >= lines.size()) return false;
            var row = 0;
            for (final var line : lines.get(index)) {
                final var height = height(line);
                if (row + height > rows.get(index).size()) return false;
                if (!(line instanceof PagedLine) && !rows.get(index).subList(row, row + height)
                        .equals(expected.get(index).subList(row, row + height))) return false;
                row += height;
            }
            if (row != rows.get(index).size()) return false;
        }
        return true;
    }

    private static int height(final HologramLine line) {
        return line instanceof final PagedLine paged
                ? IntStream.range(0, paged.pages().size()).map(page -> rows(paged.page(page)).size()).max().orElse(1)
                : rows(line).size();
    }

    private static List<HologramLine> rows(final HologramLine line) {
        return line instanceof final TextLine text ? List.copyOf(text.split()) : List.of(line);
    }

    private static List<HologramLine> rows(final PagedLine line, final int page) {
        final var rows = new ArrayList<>(rows(line.page(page)));
        final var height = height(line);
        while (rows.size() < height) rows.add(HologramLine.text(Component.empty()));
        return rows;
    }
}
