package net.thenextlvl.service.providers.paged;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.hologram.line.HologramLine;
import net.thenextlvl.service.hologram.line.PagedLine;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Turns the pages of {@linkplain PagedLine paged lines} for a plugin that has none. All players see the same page.
 * <p>
 * The plugin only knows the page that is shown. The others are saved in a file of ServiceIO if the plugin saves the
 * hologram, and forgotten when someone changes its lines without ServiceIO.
 */
@NullMarked
public final class LineCycles {
    private static final List<LineCycles> INSTANCES = new CopyOnWriteArrayList<>();
    private static volatile @Nullable Plugin plugin;

    private final String name;
    private final Function<String, Optional<? extends PagedHologram>> holograms;
    private final Map<String, Cycle> cycles = new ConcurrentHashMap<>();
    private final Object fileLock = new Object();

    /**
     * Creates the cycles of a plugin and loads those that were saved.
     *
     * @param name      the name of the plugin
     * @param holograms finds a hologram by its name
     */
    public LineCycles(final String name, final Function<String, Optional<? extends PagedHologram>> holograms) {
        this.name = name;
        this.holograms = holograms;
        load();
        INSTANCES.add(this);
    }

    /**
     * Starts turning pages.
     *
     * @param plugin the plugin that owns the task and the files
     */
    public static void install(final Plugin plugin) {
        LineCycles.plugin = plugin;
        plugin.getServer().getGlobalRegionScheduler().runAtFixedRate(plugin,
                ignored -> INSTANCES.forEach(LineCycles::turn), 1, 1);
    }

    /**
     * Saves all cycles, after the plugin stopped its tasks.
     */
    public static void uninstall() {
        INSTANCES.forEach(LineCycles::save);
        INSTANCES.clear();
        plugin = null;
    }

    /**
     * Returns the lines of a hologram with its paged lines instead of the pages they show.
     *
     * @param hologram the hologram
     * @return the lines of each page of the hologram
     */
    public List<List<HologramLine>> read(final PagedHologram hologram) {
        final var rows = hologram.readLines();
        final var cycle = cycles.get(hologram.getName());
        return cycle != null && cycle.matches(rows) ? cycle.lines : rows;
    }

    /**
     * Replaces the lines of a hologram, on the thread that owns it.
     *
     * @param hologram the hologram
     * @param lines    the lines of each page of the hologram
     */
    public void write(final PagedHologram hologram, final List<? extends List<? extends HologramLine>> lines) {
        if (!Cycle.isPaged(lines)) {
            hologram.writeLines(lines.stream().map(List::<HologramLine> copyOf).toList());
            forget(hologram.getName());
            return;
        }
        final var now = System.nanoTime();
        final var cycle = new Cycle(lines, null, now);
        final var before = cycles.put(hologram.getName(), cycle);
        try {
            hologram.writeLines(cycle.rowsAt(now, null));
            cycle.written = hologram.readLines();
        } catch (final RuntimeException e) {
            if (before != null) cycles.put(hologram.getName(), before);
            else cycles.remove(hologram.getName());
            throw e;
        }
        saveLater();
    }

    /**
     * Forgets the paged lines of a hologram, which was deleted.
     *
     * @param hologram the name of the hologram
     */
    public void forget(final String hologram) {
        if (cycles.remove(hologram) != null) saveLater();
    }

    /**
     * Saves the paged lines after a hologram that has some became persistent or stopped being so.
     *
     * @param hologram the name of the hologram
     */
    public void persistenceChanged(final String hologram) {
        if (cycles.containsKey(hologram)) saveLater();
    }

    private void turn() {
        final var now = System.nanoTime();
        cycles.forEach((hologram, cycle) -> {
            if (cycle.written == null || !cycle.isDue(now) || !cycle.turning.compareAndSet(false, true)) return;
            final var found = holograms.apply(hologram).orElse(null);
            if (found == null) {
                if (cycle.seen && cycles.remove(hologram, cycle)) saveLater();
                cycle.turning.set(false);
                return;
            }
            cycle.seen = true;
            final var location = found.getLocation();
            if (!location.isWorldLoaded()) {
                cycle.turning.set(false);
                return;
            }
            Effect.on(PaperEffects.region(location), () -> {
                turn(hologram, found, cycle);
                return true;
            }).ensuring(Effect.run(() -> cycle.turning.set(false))).fork();
        });
    }

    private void turn(final String name, final PagedHologram hologram, final Cycle cycle) {
        if (cycles.get(name) != cycle) return;
        final var rows = hologram.readLines();
        if (cycle.matches(rows)) hologram.showLines(cycle.rowsAt(System.nanoTime(), rows));
        else if (cycles.remove(name, cycle)) saveLater();
    }

    private void saveLater() {
        if (plugin != null) Effect.async(() -> {
            save();
            return true;
        }).fork();
    }

    private @Nullable Path file() {
        final var installed = plugin;
        return installed == null ? null : installed.getDataPath().resolve("paged-lines").resolve(name + ".json");
    }

    private boolean isSaved(final String hologram, final Cycle cycle) {
        return holograms.apply(hologram).map(PagedHologram::isSaved).orElse(cycle.loaded && !cycle.seen);
    }

    private void save() {
        final var file = file();
        if (file == null) return;
        synchronized (fileLock) {
            final var json = new JsonObject();
            cycles.forEach((hologram, cycle) -> {
                final var written = cycle.written;
                if (written == null || !isSaved(hologram, cycle)) return;
                final var object = new JsonObject();
                object.add("lines", LineCodec.writePages(cycle.lines));
                object.add("written", LineCodec.writePages(written));
                json.add(hologram, object);
            });
            try {
                if (json.isEmpty()) {
                    Files.deleteIfExists(file);
                    return;
                }
                Files.createDirectories(file.getParent());
                final var temporary = file.resolveSibling(file.getFileName() + ".tmp");
                Files.writeString(temporary, json.toString());
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            } catch (final IOException e) {
                Objects.requireNonNull(plugin).getComponentLogger().error("Failed to save the paged lines of {}", name, e);
            }
        }
    }

    private void load() {
        final var file = file();
        if (file == null || !Files.isRegularFile(file)) return;
        final Stream<Map.Entry<String, JsonElement>> entries;
        try {
            entries = JsonParser.parseString(Files.readString(file)).getAsJsonObject().entrySet().stream();
        } catch (final IOException | RuntimeException e) {
            Objects.requireNonNull(plugin).getComponentLogger().error("Failed to load the paged lines of {}", name, e);
            return;
        }
        entries.forEach(entry -> {
            try {
                final var object = entry.getValue().getAsJsonObject();
                cycles.put(entry.getKey(), new Cycle(LineCodec.readPages(object.get("lines")),
                        LineCodec.readPages(object.get("written")), System.nanoTime()));
            } catch (final RuntimeException e) {
                Objects.requireNonNull(plugin).getComponentLogger().error("Failed to load the paged lines of {} in {}", entry.getKey(), name, e);
            }
        });
    }
}
