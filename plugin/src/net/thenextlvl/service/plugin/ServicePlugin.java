package net.thenextlvl.service.plugin;

import dev.faststats.FastStatsContext;
import dev.faststats.bukkit.FastStatsBukkit;
import dev.faststats.data.Metric;
import dev.faststats.data.SourceId;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.kyori.adventure.key.Key;
import net.milkbowl.vault.Vault;
import net.milkbowl.vault.permission.Permission;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.i18n.ComponentBundle;
import net.thenextlvl.service.blocklog.BlockLogController;
import net.thenextlvl.service.character.CharacterController;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.bank.BankController;
import net.thenextlvl.service.hologram.HologramController;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.placeholder.PlaceholderController;
import net.thenextlvl.service.plugin.commands.ServiceCommand;
import net.thenextlvl.service.plugin.diagnostics.PluginDiagnostics;
import net.thenextlvl.service.plugin.listeners.DiagnosticsListener;
import net.thenextlvl.service.plugin.listeners.ExpansionListener;
import net.thenextlvl.service.plugin.listeners.PluginListener;
import net.thenextlvl.service.plugin.listeners.ServiceListener;
import net.thenextlvl.service.plugin.placeholder.ServicePlaceholders;
import net.thenextlvl.service.plugin.version.PluginVersionChecker;
import net.thenextlvl.service.protection.ProtectionController;
import net.thenextlvl.service.providers.spawnprotection.SpawnProtectionController;
import net.thenextlvl.service.providers.superperms.SuperPermsPermission;
import net.thenextlvl.service.providers.superperms.SuperPermsPermissionController;
import net.thenextlvl.service.providers.superperms.SuperPermsPermissionUnlocked;
import org.bstats.bukkit.Metrics;
import org.bstats.charts.SimplePie;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicePriority;
import org.jspecify.annotations.Nullable;

import java.nio.file.Path;
import java.util.Locale;
import java.util.function.Function;

public final class ServicePlugin extends Vault {
    private final PluginVersionChecker versionChecker = new PluginVersionChecker(this);
    private final Metrics metrics = new Metrics(this, 23083);

    private final Key key = Key.key("service_io", "translations");
    private final Path translations = getDataPath().resolve("translations");
    private final ComponentBundle bundle = ComponentBundle.builder(key, translations)
            .placeholder("prefix", "prefix")
            .resource("service-io.properties", Locale.US)
            .resource("service-io_german.properties", Locale.GERMANY)
            .build();

    private final FastStatsContext context = FastStatsBukkit.builder(this)
            .errorTrackerService(ServiceBootstrapper.ERROR_TRACKER)
            .metrics(factory -> factory
                    .addMetric(createChart(BankController.class, BankController::getName, "bank_providers"))
                    .addMetric(createChart(EconomyController.class, EconomyController::getName, "economy_providers"))
                    .addMetric(createChart(PermissionController.class, PermissionController::getName, "permission_providers"))
                    .addMetric(createChart(HologramController.class, HologramController::getName, "hologram_providers"))
                    .addMetric(createChart(CharacterController.class, CharacterController::getName, "npc_providers"))
                    .addMetric(createChart(PlaceholderController.class, PlaceholderController::getName, "placeholder_providers"))
                    .addMetric(createChart(ProtectionController.class, ProtectionController::getName, "protection_providers"))
                    .addMetric(createChart(BlockLogController.class, BlockLogController::getName, "block_log_providers"))
                    .create())
            .build();

    @Override
    public void onLoad() {
        versionChecker.checkVersion();
        registerServices();
        registerCommands();
    }

    private @Nullable PluginDiagnostics diagnostics;

    @Override
    public void onEnable() {
        PaperEffects.install(this);
        final var diagnostics = new PluginDiagnostics(this);
        this.diagnostics = diagnostics;
        context.ready();
        registerListeners(diagnostics);
        ServicePlaceholders.create(this).register();
        diagnostics.start();
        addCustomCharts();
    }

    @Override
    public void onDisable() {
        try {
            final var diagnostics = this.diagnostics;
            this.diagnostics = null;
            if (diagnostics != null) diagnostics.shutdown();
        } finally {
            try {
                metrics.shutdown();
                context.shutdown();
            } finally {
                PaperEffects.uninstall();
            }
        }
    }

    private void registerServices() {
        getServer().getServicesManager().register(Permission.class, new SuperPermsPermission(this), this, ServicePriority.Lowest);
        getServer().getServicesManager().register(net.milkbowl.vault2.permission.Permission.class, new SuperPermsPermissionUnlocked(this), this, ServicePriority.Lowest);
        getServer().getServicesManager().register(PermissionController.class, new SuperPermsPermissionController(this), this, ServicePriority.Lowest);
        getServer().getServicesManager().register(ProtectionController.class, new SpawnProtectionController(this), this, ServicePriority.Lowest);
        getComponentLogger().debug("Added SuperPerms as backup permission provider and the spawn protection of the server (Lowest)");
    }

    /**
     * Registers the listeners. The diagnostics learn about a provider before its wrappers, but not about the wrappers
     * that the service listener registers when it is created: {@link PluginDiagnostics#start()} finds those.
     */
    private void registerListeners(final PluginDiagnostics diagnostics) {
        final var serviceListener = new ServiceListener(this);
        getServer().getPluginManager().registerEvents(new DiagnosticsListener(diagnostics), this);
        getServer().getPluginManager().registerEvents(serviceListener, this);
        getServer().getPluginManager().registerEvents(new ExpansionListener(this), this);
        getServer().getPluginManager().registerEvents(new PluginListener(this), this);
    }

    private void registerCommands() {
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS.newHandler(event -> {
            event.registrar().register(ServiceCommand.create(this));
        }));
    }

    public ComponentBundle bundle() {
        return bundle;
    }

    /**
     * Returns ServiceIO's diagnostics.
     *
     * @return the diagnostics
     * @throws IllegalStateException if the plugin is not enabled
     */
    public PluginDiagnostics diagnostics() {
        final var diagnostics = this.diagnostics;
        if (diagnostics == null) throw new IllegalStateException("ServiceIO is not enabled");
        return diagnostics;
    }

    private void addCustomCharts() {
        addCustomChart(BankController.class, BankController::getName, "bank_provider");
        addCustomChart(EconomyController.class, EconomyController::getName, "economy_provider");
        addCustomChart(PermissionController.class, PermissionController::getName, "permission_provider");
        addCustomChart(HologramController.class, HologramController::getName, "hologram_provider");
        addCustomChart(CharacterController.class, CharacterController::getName, "npc_provider");
        addCustomChart(PlaceholderController.class, PlaceholderController::getName, "placeholder_provider");
        addCustomChart(ProtectionController.class, ProtectionController::getName, "protection_provider");
        addCustomChart(BlockLogController.class, BlockLogController::getName, "block_log_provider");
    }

    private <T> void addCustomChart(final Class<T> service, final Function<T, String> function, final String chartId) {
        final T loaded = getServer().getServicesManager().load(service);
        metrics.addCustomChart(new SimplePie(chartId, () -> loaded != null ? function.apply(loaded) : "None"));
    }

    private <T> Metric<String[]> createChart(final Class<T> service, final Function<T, String> function, @SourceId final String chartId) {
        return Metric.stringArray(chartId, () -> {
            return getServer().getServicesManager().getRegistrations(service).stream()
                    .map(RegisteredServiceProvider::getProvider)
                    .map(function)
                    .toArray(String[]::new);
        });
    }
}
