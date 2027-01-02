package net.thenextlvl.service.plugin;

import dev.faststats.FastStatsContext;
import dev.faststats.bukkit.FastStatsBukkit;
import dev.faststats.data.Metric;
import dev.faststats.data.SourceId;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.kyori.adventure.key.Key;
import net.milkbowl.vault.Vault;
import net.milkbowl.vault.permission.Permission;
import net.milkbowl.vault2.permission.PermissionUnlocked;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.i18n.ComponentBundle;
import net.thenextlvl.service.Controller;
import net.thenextlvl.service.Services;
import net.thenextlvl.service.blocklog.BlockLogController;
import net.thenextlvl.service.character.CharacterController;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.bank.BankController;
import net.thenextlvl.service.hologram.HologramController;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.placeholder.PlaceholderController;
import net.thenextlvl.service.plugin.commands.ServiceCommand;
import net.thenextlvl.service.plugin.listeners.ExpansionListener;
import net.thenextlvl.service.plugin.listeners.PluginListener;
import net.thenextlvl.service.plugin.listeners.ServiceListener;
import net.thenextlvl.service.plugin.placeholder.ServicePlaceholders;
import net.thenextlvl.service.plugin.version.PluginVersionChecker;
import net.thenextlvl.service.plugin.wrapper.vaultunlocked.PermissionUnlockedServiceWrapper;
import net.thenextlvl.service.protection.ProtectionController;
import net.thenextlvl.service.providers.spawnprotection.SpawnProtectionController;
import net.thenextlvl.service.providers.superperms.SuperPermsPermission;
import net.thenextlvl.service.providers.superperms.SuperPermsPermissionController;
import net.thenextlvl.service.providers.superperms.SuperPermsPermissionUnlocked;
import org.bstats.bukkit.Metrics;
import org.bstats.charts.SimplePie;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;

import java.nio.file.Path;
import java.util.Arrays;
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
                    .addMetric(createChart(BankController.class, "bank_providers"))
                    .addMetric(createChart(EconomyController.class, "economy_providers"))
                    .addMetric(createChart(PermissionController.class, "permission_providers"))
                    .addMetric(createChart(HologramController.class, "hologram_providers"))
                    .addMetric(createChart(CharacterController.class, "npc_providers"))
                    .addMetric(createChart(PlaceholderController.class, "placeholder_providers"))
                    .addMetric(createChart(ProtectionController.class, "protection_providers"))
                    .addMetric(createChart(BlockLogController.class, "block_log_providers"))
                    .addMetric(Metric.stringArray("unsupported_plugins", () -> {
                        return Arrays.stream(getServer().getPluginManager().getPlugins())
                                .map(Plugin::getName)
                                .filter(PluginListener::unsupported)
                                .toArray(String[]::new);
                    }))
                    .create())
            .build();

    @Override
    public void onLoad() {
        versionChecker.checkVersion();
        registerServices();
        registerCommands();
    }

    @Override
    public void onEnable() {
        PaperEffects.install(this);
        context.ready();
        registerListeners();
        ServicePlaceholders.create(this).register();
        addCustomCharts();
    }

    @Override
    public void onDisable() {
        try {
            metrics.shutdown();
            context.shutdown();
        } finally {
            PaperEffects.uninstall();
        }
    }

    private void registerServices() {
        getServer().getServicesManager().register(Permission.class, new SuperPermsPermission(this), this,
                ServicePriority.Lowest);
        getServer().getServicesManager().register(net.milkbowl.vault2.permission.Permission.class,
                new SuperPermsPermissionUnlocked(this), this, ServicePriority.Lowest);
        final var superPerms = new SuperPermsPermissionController(this);
        getServer().getServicesManager().register(PermissionUnlocked.class,
                new PermissionUnlockedServiceWrapper(superPerms, this), this, ServicePriority.Lowest);
        Services.install(superPerms, ServicePriority.Lowest);
        Services.install(new SpawnProtectionController(this), ServicePriority.Lowest);
        getComponentLogger()
                .debug(
                        "Added SuperPerms as backup permission provider and the spawn protection of the server (Lowest)"
                );
    }

    private void registerListeners() {
        getServer().getPluginManager().registerEvents(new ServiceListener(this), this);
        getServer().getPluginManager().registerEvents(new ExpansionListener(this), this);
        getServer().getPluginManager().registerEvents(new PluginListener(), this);
        PluginListener.hookEnabledPlugins();
    }

    private void registerCommands() {
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS.newHandler(event -> {
            event.registrar().register(ServiceCommand.create(this));
        }));
    }

    public ComponentBundle bundle() {
        return bundle;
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
        final var loaded = Services.find(service);
        metrics.addCustomChart(new SimplePie(chartId, () -> loaded.map(function).orElse("None")));
    }

    private <T extends Controller> Metric<String[]> createChart(
            final Class<T> service, @SourceId final String chartId
    ) {
        return Metric.stringArray(chartId, () -> Services.all(service).map(Controller::getName).toArray(String[]::new));
    }
}
