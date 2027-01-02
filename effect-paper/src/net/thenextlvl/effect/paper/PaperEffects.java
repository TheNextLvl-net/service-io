package net.thenextlvl.effect.paper;

import dev.nonswag.effect.Cause;
import dev.nonswag.effect.Context;
import dev.nonswag.effect.Effect;
import dev.nonswag.effect.EffectRuntime;
import dev.nonswag.effect.Reporter;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Runs effects on Paper and Folia: installs the runtime and provides the server's contexts.
 * <p>
 * Install it when the plugin is enabled and uninstall it when it is disabled:
 * {@snippet :
 * public void onEnable() {
 *     PaperEffects.install(this);
 * }
 * public void onDisable() {
 *     PaperEffects.uninstall();
 * }
 * }
 * Then {@link Effect#sync} runs on the global region (the server thread on Paper), {@link Effect#async} on the
 * plugin's async scheduler, and {@link #region} and {@link #entity} on the thread that owns a region or entity.
 * The contexts use whichever plugin is installed when they run a step; without one, the step fails.
 *
 * @since 3.0.0
 */
public final class PaperEffects {
    private static volatile @Nullable Plugin plugin;
    private static volatile @Nullable EffectRuntime runtime;

    private PaperEffects() {
    }

    /**
     * Installs the effect runtime for a plugin. Failures nobody observed are logged to the plugin's logger.
     *
     * @param plugin the plugin owning the scheduled tasks
     * @return the installed runtime
     * @throws IllegalStateException if a runtime is already installed
     * @since 3.0.0
     */
    @Contract("_ -> new")
    public static synchronized EffectRuntime install(final Plugin plugin) {
        Objects.requireNonNull(plugin, "plugin");
        if (runtime != null) throw new IllegalStateException("PaperEffects is already installed");
        final var logger = plugin.getComponentLogger();
        final var installed = EffectRuntime.builder()
                .sync(global())
                .async(async())
                .reporter(cause -> {
                    if (cause.kind() == Cause.Kind.DEFECT) logger.error(Reporter.describe(cause), cause.error());
                    else logger.warn(Reporter.describe(cause), cause.error());
                })
                .build()
                .install();
        PaperEffects.plugin = plugin;
        PaperEffects.runtime = installed;
        return installed;
    }

    /**
     * Closes the installed runtime, which interrupts every effect still running on it, and forgets the plugin.
     * Does nothing if nothing is installed.
     *
     * @since 3.0.0
     */
    public static synchronized void uninstall() {
        final var installed = runtime;
        runtime = null;
        try {
            if (installed != null) installed.close();
        } finally {
            plugin = null;
        }
    }

    private static Plugin plugin() {
        final var installed = plugin;
        if (installed == null) throw new IllegalStateException("PaperEffects is not installed");
        return installed;
    }

    /**
     * Returns the global region: the server thread on Paper, the global region thread on Folia. This is the context
     * of {@link Effect#sync}.
     *
     * @return the global context
     * @since 3.0.0
     */
    @Contract(pure = true)
    public static Context global() {
        return Global.INSTANCE;
    }

    /**
     * Returns the plugin's async scheduler. This is the context of {@link Effect#async}.
     *
     * @return the async context
     * @since 3.0.0
     */
    @Contract(pure = true)
    public static Context async() {
        return Async.INSTANCE;
    }

    /**
     * Returns the region owning a location.
     *
     * @param location the location
     * @return a new context
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public static Context region(final Location location) {
        return region(location.getWorld(), location.getBlockX() >> 4, location.getBlockZ() >> 4);
    }

    /**
     * Returns the region owning a chunk.
     *
     * @param world  the world
     * @param chunkX the chunk's x coordinate
     * @param chunkZ the chunk's z coordinate
     * @return a new context
     * @since 3.0.0
     */
    @Contract(value = "_, _, _ -> new", pure = true)
    public static Context region(final World world, final int chunkX, final int chunkZ) {
        return new Region(Objects.requireNonNull(world, "world"), chunkX, chunkZ);
    }

    /**
     * Returns the scheduler of an entity, which follows it across regions. If the entity is removed before a step
     * runs, the step fails with {@link EntityRemovedException} instead of being dropped.
     *
     * @param entity the entity
     * @return a new context
     * @since 3.0.0
     */
    @Contract(value = "_ -> new", pure = true)
    public static Context entity(final Entity entity) {
        return new EntityContext(Objects.requireNonNull(entity, "entity"));
    }

    private static final class Global implements Context {
        private static final Global INSTANCE = new Global();

        @Override
        public String name() {
            return "global";
        }

        @Override
        public boolean isCurrent() {
            return Bukkit.isGlobalTickThread();
        }

        @Override
        public void dispatch(final Runnable task, final Consumer<? super Throwable> rejected) {
            try {
                Bukkit.getGlobalRegionScheduler().execute(plugin(), task);
            } catch (final RuntimeException e) {
                rejected.accept(e);
            }
        }
    }

    /**
     * The plugin's async scheduler. While the plugin is being disabled the scheduler refuses new tasks, so they run
     * on virtual threads instead, until {@link #uninstall()} closes the runtime and interrupts them.
     */
    private static final class Async {
        private static final Context INSTANCE = Context.of("async", task -> {
            final var owner = plugin();
            if (owner.isEnabled()) Bukkit.getAsyncScheduler().runNow(owner, scheduled -> task.run());
            else Thread.ofVirtual().name(owner.getName() + " shutdown task").start(task);
        });
    }

    private record Region(World world, int chunkX, int chunkZ) implements Context {
        @Override
        public String name() {
            return "region " + world.key() + " " + chunkX + " " + chunkZ;
        }

        @Override
        public boolean isCurrent() {
            return Bukkit.isOwnedByCurrentRegion(world, chunkX, chunkZ);
        }

        @Override
        public void dispatch(final Runnable task, final Consumer<? super Throwable> rejected) {
            try {
                Bukkit.getRegionScheduler().execute(plugin(), world, chunkX, chunkZ, task);
            } catch (final RuntimeException e) {
                rejected.accept(e);
            }
        }
    }

    private record EntityContext(Entity entity) implements Context {
        @Override
        public String name() {
            return "entity " + entity.getUniqueId();
        }

        @Override
        public boolean isCurrent() {
            return Bukkit.isOwnedByCurrentRegion(entity);
        }

        @Override
        public void dispatch(final Runnable task, final Consumer<? super Throwable> rejected) {
            final var once = new AtomicBoolean();
            final Runnable retired = () -> {
                if (once.compareAndSet(false, true)) rejected.accept(new EntityRemovedException(entity.toString()));
            };
            try {
                final var scheduled = entity.getScheduler().execute(plugin(), () -> {
                    if (once.compareAndSet(false, true)) task.run();
                }, retired, 1L);
                if (!scheduled) retired.run();
            } catch (final RuntimeException e) {
                if (once.compareAndSet(false, true)) rejected.accept(e);
            }
        }
    }
}
