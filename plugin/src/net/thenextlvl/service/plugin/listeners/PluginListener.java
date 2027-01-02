package net.thenextlvl.service.plugin.listeners;

import net.milkbowl.vault.economy.Economy;
import net.thenextlvl.service.Controller;
import net.thenextlvl.service.blocklog.BlockLogController;
import net.thenextlvl.service.character.CharacterController;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.bank.BankController;
import net.thenextlvl.service.hologram.HologramController;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.placeholder.PlaceholderController;
import net.thenextlvl.service.plugin.ServiceBootstrapper;
import net.thenextlvl.service.plugin.ServicePlugin;
import net.thenextlvl.service.plugin.placeholder.api.PlaceholderExpansionBuilder;
import net.thenextlvl.service.plugin.placeholder.economy.UnlockedEconomyPlaceholderStore;
import net.thenextlvl.service.plugin.wrapper.Wrapper;
import net.thenextlvl.service.protection.ProtectionController;
import net.thenextlvl.service.providers.advanceddisplays.AdvancedDisplaysController;
import net.thenextlvl.service.providers.bankaccounts.BankAccountsController;
import net.thenextlvl.service.providers.bentobox.BentoBoxController;
import net.thenextlvl.service.providers.bolt.BoltProtectionController;
import net.thenextlvl.service.providers.citizens.CitizensCharacterController;
import net.thenextlvl.service.providers.citizens.CitizensListener;
import net.thenextlvl.service.providers.coreprotect.CoreProtectBlockLog;
import net.thenextlvl.service.providers.customnpcs.CustomNpcsController;
import net.thenextlvl.service.providers.customnpcs.CustomNpcsListener;
import net.thenextlvl.service.providers.decentholograms.DecentHologramController;
import net.thenextlvl.service.providers.dominion.DominionController;
import net.thenextlvl.service.providers.essentials.EssentialsEconomyController;
import net.thenextlvl.service.providers.excellenteconomy.ExcellentEconomyController;
import net.thenextlvl.service.providers.ezeconomy.EzBankController;
import net.thenextlvl.service.providers.ezeconomy.EzEconomyController;
import net.thenextlvl.service.providers.fancyholograms.v3.FancyHologramController;
import net.thenextlvl.service.providers.fancynpcs.FancyCharacterController;
import net.thenextlvl.service.providers.fancynpcs.FancyNpcsListener;
import net.thenextlvl.service.providers.gholo.GHoloController;
import net.thenextlvl.service.providers.griefprevention.GriefPreventionController;
import net.thenextlvl.service.providers.groupmanager.GroupManagerPermissionController;
import net.thenextlvl.service.providers.hawkeye.HawkeyeBlockLog;
import net.thenextlvl.service.providers.hologramlib.HologramLibController;
import net.thenextlvl.service.providers.hologramlib.HologramLibListener;
import net.thenextlvl.service.providers.husk.HuskClaimsController;
import net.thenextlvl.service.providers.husk.HuskTownsController;
import net.thenextlvl.service.providers.illusion.IllusionController;
import net.thenextlvl.service.providers.iridiumskyblock.IridiumSkyblockController;
import net.thenextlvl.service.providers.landclaimplugin.LandClaimPluginController;
import net.thenextlvl.service.providers.luckperms.LuckPermsPermissionController;
import net.thenextlvl.service.providers.lwcx.LwcProtectionController;
import net.thenextlvl.service.providers.miniplaceholders.MiniPlaceholdersController;
import net.thenextlvl.service.providers.multibank.MultiBankController;
import net.thenextlvl.service.providers.npcplugin.NpcPluginController;
import net.thenextlvl.service.providers.npcplugin.NpcPluginListener;
import net.thenextlvl.service.providers.openeco.OpenEcoEconomyController;
import net.thenextlvl.service.providers.placeholderapi.PlaceholderApiController;
import net.thenextlvl.service.providers.playerpoints.PlayerPointsEconomyController;
import net.thenextlvl.service.providers.plotsquared.PlotSquaredController;
import net.thenextlvl.service.providers.prism.PrismBlockLog;
import net.thenextlvl.service.providers.rediseconomy.RedisEconomyController;
import net.thenextlvl.service.providers.redprotect.RedProtectController;
import net.thenextlvl.service.providers.residence.ResidenceController;
import net.thenextlvl.service.providers.simpleclaimsystem.SimpleClaimSystemController;
import net.thenextlvl.service.providers.skyllia.SkylliaController;
import net.thenextlvl.service.providers.superiorskyblock.SuperiorSkyblockController;
import net.thenextlvl.service.providers.theneweconomy.TNEBankController;
import net.thenextlvl.service.providers.theneweconomy.TNEEconomyController;
import net.thenextlvl.service.providers.totaleconomy.TotalEconomyController;
import net.thenextlvl.service.providers.towny.TownyProtectionController;
import net.thenextlvl.service.providers.worldguard.WorldGuardProtectionController;
import net.thenextlvl.service.providers.xconomy.XConomyEconomyController;
import net.thenextlvl.service.providers.zessentials.ZEssentialsEconomyController;
import net.thenextlvl.service.providers.znpcsplus.ZNpcsPlusController;
import net.thenextlvl.service.providers.znpcsplus.ZNpcsPlusListener;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;

@SuppressWarnings("Convert2MethodRef")
public final class PluginListener implements Listener {
    private static final Plugin serviceIO = JavaPlugin.getPlugin(ServicePlugin.class);
    private static final Map<String, Consumer<Plugin>> registrations = Map.ofEntries(
            Map.entry("PlaceholderAPI", plugin -> {
                hookService(plugin, PlaceholderController.class, () -> new PlaceholderApiController(plugin),
                        ServicePriority.Normal);
                registerPlaceholders(serviceIO);
            }),
            Map.entry("MiniPlaceholders", plugin -> {
                hookService(plugin, PlaceholderController.class, () -> new MiniPlaceholdersController(plugin),
                        ServicePriority.Normal);
            }),
            Map.entry("ExcellentEconomy", plugin -> {
                hookService(plugin, EconomyController.class, () -> new ExcellentEconomyController(plugin),
                        vaultPriority(plugin));
            }),
            Map.entry("PlayerPoints", plugin -> {
                hookService(plugin, EconomyController.class, () -> new PlayerPointsEconomyController(plugin),
                        vaultPriority(plugin));
            }),
            Map.entry("RedisEconomy", plugin -> {
                hookService(plugin, EconomyController.class, () -> new RedisEconomyController(plugin),
                        vaultPriority(plugin));
            }),
            Map.entry("TotalEconomy", plugin -> {
                hookService(plugin, EconomyController.class, () -> new TotalEconomyController(plugin),
                        vaultPriority(plugin));
            }),
            Map.entry("openeco", plugin -> {
                hookService(plugin, EconomyController.class, () -> new OpenEcoEconomyController(plugin),
                        vaultPriority(plugin));
            }),
            Map.entry("XConomy", plugin -> {
                final var priority = findVaultPriority(plugin);
                if (priority.isEmpty()) return;
                if (hasClass(plugin, "me.yic.xconomy.data.BalanceTransferResult"))
                    hookService(plugin, EconomyController.class, () -> new XConomyEconomyController(plugin),
                            priority.get());
                else serviceIO.getComponentLogger().warn(
                        "XConomy {} is only supported through Vault, native support needs XConomy Reload 2.26.7 or newer",
                        plugin.getPluginMeta().getVersion()
                );
            }),
            Map.entry("zEssentials", plugin -> {
                hookService(plugin, EconomyController.class, () -> new ZEssentialsEconomyController(plugin),
                        vaultPriority(plugin));
            }),
            Map.entry("Essentials", plugin -> {
                if (EssentialsEconomyController.isEnabled(plugin))
                    hookService(plugin, EconomyController.class, () -> new EssentialsEconomyController(plugin),
                            vaultPriority(plugin));
            }),
            Map.entry("EzEconomy", plugin -> {
                hookService(plugin, EconomyController.class, () -> new EzEconomyController(plugin),
                        vaultPriority(plugin));
                hookService(
                        plugin, BankController.class, () -> new EzBankController(plugin), vaultPriority(plugin)
                );
            }),
            Map.entry("TheNewEconomy", plugin -> {
                hookService(plugin, EconomyController.class, () -> new TNEEconomyController(plugin),
                        vaultPriority(plugin));
                hookService(
                        plugin, BankController.class, () -> new TNEBankController(plugin), vaultPriority(plugin)
                );
            }),
            Map.entry("BankAccounts", plugin -> {
                hookService(plugin, BankController.class, () -> new BankAccountsController(plugin),
                        ServicePriority.Normal);
            }),
            Map.entry("MultiBank", plugin -> {
                hookService(
                        plugin, BankController.class, () -> new MultiBankController(plugin), ServicePriority.Normal
                );
            }),
            Map.entry("Citizens", plugin -> {
                hookService(plugin, CharacterController.class, () -> new CitizensCharacterController(plugin),
                        controller -> new CitizensListener(controller), ServicePriority.Highest);
            }),
            Map.entry("DecentHolograms", plugin -> {
                hookService(plugin, HologramController.class, () -> new DecentHologramController(),
                        ServicePriority.Highest);
            }),
            Map.entry("FancyNpcs", plugin -> {
                hookService(plugin, CharacterController.class, () -> new FancyCharacterController(plugin),
                        controller -> new FancyNpcsListener(controller), ServicePriority.High);
            }),
            Map.entry("NpcPlugin-Paper", plugin -> {
                hookService(plugin, CharacterController.class, () -> new NpcPluginController(plugin),
                        controller -> new NpcPluginListener(controller), ServicePriority.Normal);
            }),
            Map.entry("ZNPCsPlus", plugin -> {
                hookService(plugin, CharacterController.class, () -> new ZNpcsPlusController(plugin),
                        controller -> new ZNpcsPlusListener(controller), ServicePriority.Low);
            }),
            Map.entry("CustomNPCs", plugin -> {
                final var controller = hookService(plugin, CharacterController.class,
                        () -> new CustomNpcsController(plugin), ServicePriority.Low);
                if (controller != null) CustomNpcsListener.register(controller);
            }),
            Map.entry("AdvancedDisplays", plugin -> {
                hookService(plugin, HologramController.class, () -> new AdvancedDisplaysController(plugin),
                        ServicePriority.Low);
            }),
            Map.entry("Illusion", plugin -> {
                hookService(
                        plugin, HologramController.class, () -> new IllusionController(plugin), ServicePriority.Low
                );
            }),
            Map.entry("GHolo", plugin -> {
                hookService(plugin, HologramController.class, () -> new GHoloController(), ServicePriority.Normal);
            }),
            Map.entry("HologramLib", plugin -> {
                hookService(plugin, HologramController.class, () -> new HologramLibController(plugin),
                        controller -> new HologramLibListener(), ServicePriority.Low);
            }),
            Map.entry("WorldGuard", plugin -> {
                hookService(plugin, ProtectionController.class, () -> new WorldGuardProtectionController(plugin),
                        ServicePriority.Highest);
            }),
            Map.entry("GriefPrevention", plugin -> {
                hookService(plugin, ProtectionController.class, () -> new GriefPreventionController(plugin),
                        ServicePriority.High);
            }),
            Map.entry("Towny", plugin -> {
                hookService(plugin, ProtectionController.class, () -> new TownyProtectionController(plugin),
                        ServicePriority.High);
            }),
            Map.entry("PlotSquared", plugin -> {
                hookService(plugin, ProtectionController.class, () -> new PlotSquaredController(plugin),
                        ServicePriority.High);
            }),
            Map.entry("SuperiorSkyblock2", plugin -> {
                hookService(plugin, ProtectionController.class, () -> new SuperiorSkyblockController(plugin),
                        ServicePriority.High);
            }),
            Map.entry("Bolt", plugin -> {
                hookService(plugin, ProtectionController.class, () -> new BoltProtectionController(plugin),
                        ServicePriority.Low);
            }),
            Map.entry("Skyllia", plugin -> {
                hookService(plugin, ProtectionController.class, () -> new SkylliaController(plugin),
                        ServicePriority.High);
            }),
            Map.entry("BentoBox", plugin -> {
                hookService(plugin, ProtectionController.class, () -> new BentoBoxController(plugin),
                        ServicePriority.High);
            }),
            Map.entry("Residence", plugin -> {
                hookService(plugin, ProtectionController.class, () -> new ResidenceController(plugin),
                        ServicePriority.High);
            }),
            Map.entry("SimpleClaimSystem", plugin -> {
                hookService(plugin, ProtectionController.class, () -> new SimpleClaimSystemController(plugin),
                        ServicePriority.High);
            }),
            Map.entry("LandClaimPlugin", plugin -> {
                hookService(plugin, ProtectionController.class, () -> new LandClaimPluginController(plugin),
                        ServicePriority.High);
            }),
            Map.entry("Dominion", plugin -> {
                hookService(plugin, ProtectionController.class, () -> new DominionController(plugin),
                        ServicePriority.High);
            }),
            Map.entry("IridiumSkyblock", plugin -> {
                hookService(plugin, ProtectionController.class, () -> new IridiumSkyblockController(plugin),
                        ServicePriority.High);
            }),
            Map.entry("HuskClaims", plugin -> {
                hookService(plugin, ProtectionController.class, () -> new HuskClaimsController(plugin),
                        ServicePriority.High);
            }),
            Map.entry("HuskTowns", plugin -> {
                hookService(plugin, ProtectionController.class, () -> new HuskTownsController(plugin),
                        ServicePriority.High);
            }),
            Map.entry("RedProtect", plugin -> {
                hookService(plugin, ProtectionController.class, () -> new RedProtectController(plugin),
                        ServicePriority.Normal);
            }),
            Map.entry("LWC", plugin -> {
                hookService(plugin, ProtectionController.class, () -> new LwcProtectionController(plugin),
                        ServicePriority.Low);
            }),
            Map.entry("CoreProtect", plugin -> {
                hookService(plugin, BlockLogController.class, () -> new CoreProtectBlockLog(plugin),
                        ServicePriority.Highest);
            }),
            Map.entry("prism", plugin -> {
                hookService(
                        plugin, BlockLogController.class, () -> new PrismBlockLog(plugin), ServicePriority.High
                );
            }),
            Map.entry("Hawkeye", plugin -> {
                hookService(
                        plugin, BlockLogController.class, () -> new HawkeyeBlockLog(plugin), ServicePriority.Normal
                );
            }),
            Map.entry("GroupManager", plugin -> {
                hookService(plugin, PermissionController.class, () -> new GroupManagerPermissionController(),
                        ServicePriority.Normal);
            }),
            Map.entry("FancyHolograms", plugin -> {
                final var version = plugin.getPluginMeta().getVersion();
                if (version.startsWith("2")) hookService(plugin, HologramController.class,
                        () -> new net.thenextlvl.service.providers.fancyholograms.v2.FancyHologramController(),
                        ServicePriority.High);
                else if (version.startsWith("3")) hookService(plugin, HologramController.class,
                        () -> new FancyHologramController(),
                        ServicePriority.High);
                else serviceIO.getComponentLogger().warn("Unsupported FancyHolograms version {}", version);
            }),
            Map.entry("LuckPerms", plugin -> {
                hookService(plugin, PermissionController.class, () -> {
                    return new LuckPermsPermissionController(plugin);
                }, ServicePriority.Highest);
            })
    );

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPluginEnable(final PluginEnableEvent event) {
        hook(event.getPlugin());
    }

    /**
     * Adds support for the plugins that were enabled before ServiceIO. LuckPerms is one of them if ServiceIO is called
     * Vault, because it wants to be loaded before it.
     */
    public static void hookEnabledPlugins() {
        Arrays.stream(serviceIO.getServer().getPluginManager().getPlugins())
                .filter(Plugin::isEnabled)
                .forEach(PluginListener::hook);
    }

    /**
     * Tells whether ServiceIO has no native support for the plugin with the given name.
     */
    public static boolean unsupported(final String plugin) {
        return !registrations.containsKey(plugin);
    }

    private static void hook(final Plugin plugin) {
        final var consumer = registrations.get(plugin.getName());
        if (consumer == null) return;
        if (!plugin.isEnabled()) {
            final var logger = serviceIO.getComponentLogger();
            logger.warn("Not adding support for {}, it disabled itself while enabling", plugin.getName());
            return;
        }
        consumer.accept(plugin);
    }

    /**
     * Returns the priority with which the plugin registered its own Vault economy, so that ServiceIO and Vault callers
     * end up with the same economy. A plugin without one, for example because its Vault support is turned off, does not
     * get ahead of other economies.
     */
    private static ServicePriority vaultPriority(final Plugin plugin) {
        return findVaultPriority(plugin).orElse(ServicePriority.Lowest);
    }

    private static Optional<ServicePriority> findVaultPriority(final Plugin plugin) {
        final var services = plugin.getServer().getServicesManager();
        return Stream.concat(services.getRegistrations(Economy.class).stream(),
                        services.getRegistrations(net.milkbowl.vault2.economy.Economy.class).stream())
                .filter(registration -> !(registration.getProvider() instanceof Wrapper))
                .filter(registration -> ServiceListener.owner(registration, serviceIO).equals(plugin))
                .map(RegisteredServiceProvider::getPriority)
                .max(Comparator.naturalOrder());
    }

    private static boolean hasClass(final Plugin plugin, final String name) {
        try {
            Class.forName(name, false, plugin.getClass().getClassLoader());
            return true;
        } catch (final ClassNotFoundException e) {
            return false;
        }
    }

    private static void registerPlaceholders(final Plugin plugin) {
        final var authors = new ArrayList<>(plugin.getPluginMeta().getAuthors());
        authors.add("creatorfromhell");

        new PlaceholderExpansionBuilder(plugin, "vaultunlocked")
                .setAuthors(authors)
                .setVersion("2.13.1")
                .registerStore(new UnlockedEconomyPlaceholderStore(plugin))
                .register();
    }

    private static <T extends Controller> void hookService(
            final Plugin plugin, final Class<T> type, final Supplier<? extends T> controller,
            final Function<T, Listener> listener, final ServicePriority priority
    ) {
        final T hook = hookService(plugin, type, controller, priority);
        if (hook != null) plugin.getServer().getPluginManager().registerEvents(listener.apply(hook), plugin);
    }

    private static <T extends Controller> @Nullable T hookService(
            final Plugin plugin, final Class<T> type,
            final Supplier<? extends T> controller, final ServicePriority priority
    ) {
        final var logger = serviceIO.getComponentLogger();
        try {
            final var provider = controller.get();
            plugin.getServer().getServicesManager().register(type, provider, plugin, priority);
            logger.info("Initialized support for {} as {} ({})",
                    provider.getName(), type.getSimpleName(), priority.name());
            return provider;
        } catch (final Exception | LinkageError e) {
            logger.error("Failed to add {} for {} - make sure you're using a compatible version!",
                    type.getSimpleName(), plugin.getName(), e);
            ServiceBootstrapper.ERROR_TRACKER.trackError(e);
            return null;
        }
    }
}
