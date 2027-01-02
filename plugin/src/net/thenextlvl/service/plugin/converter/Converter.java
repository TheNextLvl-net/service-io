package net.thenextlvl.service.plugin.converter;

import dev.nonswag.effect.Effect;
import net.thenextlvl.service.Controller;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.util.Collection;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

public abstract class Converter<C extends Controller> {
    protected final ConversionReport report = new ConversionReport();
    protected final Plugin plugin;
    protected final C source;
    protected final C target;

    protected Converter(final Plugin plugin, final C source, final C target) {
        this.plugin = plugin;
        this.source = source;
        this.target = target;
    }

    /**
     * Converts all data from the source to the target.
     * <p>
     * Implementations check for data the target cannot hold before writing anything,
     * record it as {@linkplain ConversionReport#block(String) blockers} and write nothing in that case.
     * <p>
     * Nothing happens until the returned effect is run, and it should only be run once, because the
     * {@link #report()} collects the problems of every run.
     *
     * @return a lazy effect that completes once all work is done, problems are recorded in the {@link #report()}
     */
    @CheckReturnValue
    @Contract(pure = true)
    public abstract Effect<@Nullable Void> convert();

    public final ConversionReport report() {
        return report;
    }

    /**
     * Converts a single item, recording its failure instead of aborting the whole conversion.
     *
     * @param item a description of the item
     * @param work the conversion of the item
     * @return a lazy effect that completes once the item is done, successfully or not; it only fails if interrupted
     */
    @CheckReturnValue
    @Contract(pure = true)
    protected final Effect<@Nullable Void> isolate(final String item, final Supplier<? extends Effect<?>> work) {
        return Effect.defer(work).<@Nullable Void>map(ignored -> null).recover(throwable -> {
            report.fail(item, throwable);
            return null;
        });
    }

    /**
     * Converts every item on its own with {@link #isolate(String, Supplier)} and completes once all are done.
     *
     * @param items    the items to convert
     * @param describe describes an item for the report
     * @param work     the conversion of an item
     * @param <T>      the item type
     * @return a lazy effect that completes once every item is done
     */
    @CheckReturnValue
    @Contract(pure = true)
    protected final <T> Effect<@Nullable Void> isolateAll(
            final Collection<? extends T> items, final Function<? super T, String> describe,
            final Function<? super T, ? extends Effect<?>> work
    ) {
        return Effect.all(items.stream()
                        .map(item -> isolate(describe.apply(item), () -> work.apply(item)))
                        .toList())
                .map(ignored -> null);
    }

    /**
     * Copies a value and records a warning if the target does not hold it afterward.
     *
     * @param what   a description of the value
     * @param value  the source value
     * @param setter the target setter
     * @param getter the target getter
     * @param <T>    the value type
     */
    protected final <T> void copy(
            final String what, final T value, final Consumer<T> setter, final Supplier<T> getter
    ) {
        setter.accept(value);
        report.expectEqual(value, getter.get(), what);
    }

    protected static String describe(final OfflinePlayer player) {
        final var name = player.getName();
        return name != null ? name + " (" + player.getUniqueId() + ")" : player.getUniqueId().toString();
    }
}
