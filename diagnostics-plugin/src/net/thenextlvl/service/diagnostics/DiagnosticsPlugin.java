package net.thenextlvl.service.diagnostics;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.thenextlvl.diagnostics.Diagnostics;
import net.thenextlvl.diagnostics.ReportSink;
import net.thenextlvl.diagnostics.RunOptions;
import net.thenextlvl.diagnostics.RunReport;
import net.thenextlvl.diagnostics.Selection;
import net.thenextlvl.effect.Handle;
import net.thenextlvl.service.Controller;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServiceRegisterEvent;
import org.bukkit.event.server.ServiceUnregisterEvent;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tests the providers of ServiceIO on a running server. It shares its {@link Diagnostics} through the services manager,
 * so that other plugins can add scenarios, and only runs them when someone uses {@code /service-test}.
 */
@NullMarked
public final class DiagnosticsPlugin extends JavaPlugin implements Listener {
    /**
     * How long disabling the plugin waits for running scenarios, their cleanup in particular.
     */
    private static final Duration SHUTDOWN_GRACE = Duration.ofSeconds(3);

    private final Set<Handle<?>> runs = ConcurrentHashMap.newKeySet();
    private final Diagnostics diagnostics = Diagnostics.create();
    private final Players players = new Players(() -> getServer().getOnlinePlayers());
    private final ServiceScenarios scenarios = new ServiceScenarios(diagnostics, players, () -> getServer().getWorlds());

    @Override
    public void onEnable() {
        final var services = getServer().getServicesManager();
        services.register(Diagnostics.class, diagnostics, this, ServicePriority.Normal);
        diagnostics.addSink(new ConsoleSink(getComponentLogger()));
        getServer().getPluginManager().registerEvents(this, this);
        services.getKnownServices().forEach(service -> services.getRegistrations(service).stream()
                .map(RegisteredServiceProvider::getProvider)
                .forEach(this::register));
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
                event.registrar().register(ServiceTestCommand.create(this), "Tests the providers of ServiceIO"));
    }

    @Override
    public void onDisable() {
        runs.forEach(Handle::cancel);
        diagnostics.awaitIdle(SHUTDOWN_GRACE).forEach(scenario -> getComponentLogger().warn(
                "Diagnostics scenario {} / {} did not finish within {}s of shutting down and is interrupted; "
                        + "its cleanup may not have run, so it may have left state behind",
                scenario.subject(), scenario.name(), SHUTDOWN_GRACE.toSeconds()));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onServiceRegister(final ServiceRegisterEvent event) {
        register(event.getProvider().getProvider());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onServiceUnregister(final ServiceUnregisterEvent event) {
        scenarios.unregister(event.getProvider().getProvider());
    }

    private void register(final Object provider) {
        if (!(provider instanceof final Controller controller)) return;
        try {
            scenarios.register(provider, controller.getName());
        } catch (final RuntimeException e) {
            getComponentLogger().error("Failed to register the diagnostics of {}", provider.getClass().getName(), e);
        }
    }

    @Contract(pure = true)
    Diagnostics diagnostics() {
        return diagnostics;
    }

    /**
     * Returns the subject of a provider's scenarios.
     *
     * @param provider the provider
     * @return the subject, or empty if it has no scenarios
     */
    Optional<String> subject(final Object provider) {
        return scenarios.subject(provider);
    }

    /**
     * Runs scenarios until they are done or the plugin is disabled.
     *
     * @param selection which scenarios to run
     * @param mutating  whether to run scenarios that change real data
     * @param sink      receives the reports
     * @param player    the player that scenarios use if they need one, or {@code null} for any
     * @return the running diagnostics
     */
    Handle<RunReport> run(final Selection selection, final boolean mutating, final ReportSink sink, @Nullable final UUID player) {
        final Runnable release = player == null ? () -> {
        } : players.prefer(player);
        final var options = mutating ? RunOptions.defaults().allowMutating() : RunOptions.defaults();
        final var handle = diagnostics.run(selection, options, sink).runAsync();
        runs.add(handle);
        handle.onExit(exit -> {
            runs.remove(handle);
            release.run();
        });
        return handle;
    }
}
