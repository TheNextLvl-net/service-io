package net.thenextlvl.service.plugin.diagnostics;

import net.kyori.adventure.audience.Audience;
import net.thenextlvl.diagnostics.Diagnostics;
import net.thenextlvl.diagnostics.ReportSink;
import net.thenextlvl.diagnostics.RunOptions;
import net.thenextlvl.diagnostics.RunReport;
import net.thenextlvl.diagnostics.Selection;
import net.thenextlvl.effect.Handle;
import net.thenextlvl.i18n.ComponentBundle;
import net.thenextlvl.service.Controller;
import net.thenextlvl.service.plugin.ServicePlugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicePriority;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ServiceIO's diagnostics: the {@link Diagnostics} instance it shares through the services manager, the built-in
 * scenarios of every registered provider, the background schedule, the console and join notifications, and the runs
 * that {@code /service test} starts.
 */
public final class PluginDiagnostics {
    /**
     * How long disabling ServiceIO waits for running scenarios, their cleanup in particular, before it closes the
     * effect runtime.
     */
    public static final Duration SHUTDOWN_GRACE = Duration.ofSeconds(3);

    private final Set<Handle<?>> runs = ConcurrentHashMap.newKeySet();
    private final DiagnosticsSettings settings;
    private final Diagnostics diagnostics = Diagnostics.create();
    private final Players players;
    private final ProblemNotifier notifier;
    private final ServicePlugin plugin;
    private final ServiceScenarios scenarios;
    private volatile @Nullable Handle<@Nullable Void> schedule;

    /**
     * Creates ServiceIO's diagnostics. Call {@link #start()} once the effect runtime is installed.
     *
     * @param plugin the plugin
     */
    public PluginDiagnostics(final ServicePlugin plugin) {
        this.plugin = plugin;
        this.settings = DiagnosticsSettings.fromSystemProperties(plugin.getComponentLogger()::warn);
        this.players = new Players(() -> plugin.getServer().getOnlinePlayers());
        this.scenarios = new ServiceScenarios(diagnostics, players, () -> plugin.getServer().getWorlds());
        this.notifier = new ProblemNotifier(diagnostics, plugin.bundle());
    }

    /**
     * Shares the instance through the services manager, registers the scenarios of the providers registered so far,
     * and starts the background schedule unless it is disabled.
     */
    public void start() {
        plugin.getServer().getServicesManager().register(Diagnostics.class, diagnostics, plugin, ServicePriority.Normal);
        diagnostics.addSink(new ConsoleSink(plugin.getComponentLogger()));
        diagnostics.addSink(notifier);
        plugin.getServer().getPluginManager().registerEvents(notifier, plugin);
        final var services = plugin.getServer().getServicesManager();
        services.getKnownServices().forEach(service -> services.getRegistrations(service).stream()
                .map(RegisteredServiceProvider::getProvider)
                .forEach(this::providerRegistered));
        if (!settings.enabled()) {
            plugin.getComponentLogger().info("Background diagnostics are disabled (-D{}enabled=false)", DiagnosticsSettings.PREFIX);
            return;
        }
        schedule = diagnostics.schedule(settings.schedule()).runAsync();
    }

    /**
     * Registers the built-in scenarios of a provider, if there are any.
     *
     * @param provider the provider
     */
    public void providerRegistered(final Object provider) {
        if (!(provider instanceof final Controller controller)) return;
        try {
            scenarios.register(provider, controller.getName()).ifPresent(subject ->
                    plugin.getComponentLogger().debug("Registered the diagnostics of {}", subject));
        } catch (final RuntimeException e) {
            plugin.getComponentLogger().error("Failed to register the diagnostics of {}", provider.getClass().getName(), e);
        }
    }

    /**
     * Unregisters the built-in scenarios of a provider.
     *
     * @param provider the provider
     */
    public void providerUnregistered(final Object provider) {
        scenarios.unregister(provider).ifPresent(subject ->
                plugin.getComponentLogger().debug("Unregistered the diagnostics of {}", subject));
    }

    /**
     * Returns the diagnostics instance.
     *
     * @return the instance
     */
    @Contract(pure = true)
    public Diagnostics diagnostics() {
        return diagnostics;
    }

    /**
     * Returns the subject of a provider's scenarios.
     *
     * @param provider the provider
     * @return the subject, or empty if it has no scenarios
     */
    public Optional<String> subject(final Object provider) {
        return scenarios.subject(provider);
    }

    /**
     * Returns the options of runs that {@code /service test} starts.
     *
     * @param mutating whether mutating scenarios may run
     * @return the options
     */
    @Contract(pure = true)
    public RunOptions commandOptions(final boolean mutating) {
        final var options = RunOptions.defaults()
                .withDeadline(settings.deadline())
                .withParallelism(settings.parallelism());
        return mutating ? options.allowMutating() : options;
    }

    /**
     * Creates a sink that shows the reports of a run to the sender who started it.
     *
     * @param bundle   the translations
     * @param audience the sender
     * @param mutating whether the run allows mutating scenarios; otherwise the summary says how many were skipped
     * @return a new sink
     */
    @Contract(value = "_, _, _ -> new", pure = true)
    public static ReportSink commandSink(final ComponentBundle bundle, final Audience audience, final boolean mutating) {
        return new CommandSink(bundle, audience, mutating);
    }

    /**
     * Starts a run on request, preferring the requesting player for player-dependent scenarios while it lasts.
     *
     * @param selection the scenarios to run
     * @param options   how to run
     * @param sink      receives the reports of this run
     * @param player    the requesting player, or {@code null}
     * @return the run
     */
    public Handle<RunReport> run(final Selection selection, final RunOptions options, final ReportSink sink, @Nullable final UUID player) {
        final Runnable release = player == null ? () -> {
        } : players.prefer(player);
        final var handle = diagnostics.run(selection, options, sink).runAsync();
        runs.add(handle);
        handle.onExit(exit -> {
            runs.remove(handle);
            release.run();
        });
        return handle;
    }

    /**
     * Stops the background schedule and the runs started on request, and waits up to {@link #SHUTDOWN_GRACE} for
     * their scenarios to clean up. Scenarios still running then are logged, since they may leave state behind.
     */
    public void shutdown() {
        final var scheduled = schedule;
        if (scheduled != null) scheduled.cancel();
        runs.forEach(Handle::cancel);
        final var remaining = diagnostics.awaitIdle(SHUTDOWN_GRACE);
        remaining.forEach(scenario -> plugin.getComponentLogger().warn(
                "Diagnostics scenario {} / {} did not finish within {}s of shutting down and is interrupted; "
                        + "its cleanup may not have run, so it may have left state behind",
                scenario.subject(), scenario.name(), SHUTDOWN_GRACE.toSeconds()));
        plugin.getServer().getServicesManager().unregister(Diagnostics.class, diagnostics);
    }
}
