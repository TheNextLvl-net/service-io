package net.thenextlvl.service.plugin.converter;

import net.thenextlvl.service.Controller;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.Plugin;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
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
     *
     * @return a future that completes once all work is done, problems are recorded in the {@link #report()}
     */
    public abstract CompletableFuture<Void> convert();

    public final ConversionReport report() {
        return report;
    }

    /**
     * Converts a single item, recording its failure instead of aborting the whole conversion.
     *
     * @param item a description of the item
     * @param work the conversion of the item
     * @return a future that completes once the item is done, successfully or not
     */
    protected final CompletableFuture<Void> isolate(final String item, final Supplier<? extends CompletableFuture<?>> work) {
        CompletableFuture<?> future;
        try {
            future = work.get();
        } catch (final Throwable throwable) {
            future = CompletableFuture.failedFuture(throwable);
        }
        return future.handle((ignored, throwable) -> {
            if (throwable != null) report.fail(item, unwrap(throwable));
            return null;
        });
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
    protected final <T> void copy(final String what, final T value, final Consumer<T> setter, final Supplier<T> getter) {
        setter.accept(value);
        report.expectEqual(value, getter.get(), what);
    }

    protected static String describe(final OfflinePlayer player) {
        final var name = player.getName();
        return name != null ? name + " (" + player.getUniqueId() + ")" : player.getUniqueId().toString();
    }

    private static Throwable unwrap(final Throwable throwable) {
        return throwable instanceof CompletionException && throwable.getCause() != null
                ? throwable.getCause() : throwable;
    }
}
