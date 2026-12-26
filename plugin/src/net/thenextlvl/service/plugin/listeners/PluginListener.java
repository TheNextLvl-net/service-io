package net.thenextlvl.service.plugin.listeners;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.permission.Permission;
import net.thenextlvl.service.Controller;
import net.thenextlvl.service.character.CharacterController;
import net.thenextlvl.service.chat.ChatController;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.bank.BankController;
import net.thenextlvl.service.group.GroupController;
import net.thenextlvl.service.hologram.HologramController;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.plugin.ServiceBootstrapper;
import net.thenextlvl.service.plugin.placeholder.api.PlaceholderExpansionBuilder;
import net.thenextlvl.service.plugin.placeholder.chat.ServiceChatPlaceholderStore;
import net.thenextlvl.service.plugin.placeholder.economy.ServiceBankPlaceholderStore;
import net.thenextlvl.service.plugin.placeholder.economy.ServiceEconomyPlaceholderStore;
import net.thenextlvl.service.plugin.placeholder.economy.UnlockedEconomyPlaceholderStore;
import net.thenextlvl.service.plugin.placeholder.group.ServiceGroupPlaceholderStore;
import net.thenextlvl.service.plugin.wrapper.Wrapper;
import net.thenextlvl.service.providers.bankaccounts.BankAccountsController;
import net.thenextlvl.service.providers.citizens.CitizensCharacterController;
import net.thenextlvl.service.providers.citizens.CitizensListener;
import net.thenextlvl.service.providers.decentholograms.DecentHologramController;
import net.thenextlvl.service.providers.essentials.EssentialsEconomyController;
import net.thenextlvl.service.providers.excellenteconomy.ExcellentEconomyController;
import net.thenextlvl.service.providers.ezeconomy.EzBankController;
import net.thenextlvl.service.providers.ezeconomy.EzEconomyController;
import net.thenextlvl.service.providers.fancyholograms.v3.FancyHologramController;
import net.thenextlvl.service.providers.fancynpcs.FancyCharacterController;
import net.thenextlvl.service.providers.fancynpcs.FancyNpcsListener;
import net.thenextlvl.service.providers.groupmanager.GroupManagerChatController;
import net.thenextlvl.service.providers.groupmanager.GroupManagerGroupController;
import net.thenextlvl.service.providers.groupmanager.GroupManagerPermission;
import net.thenextlvl.service.providers.groupmanager.GroupManagerPermissionController;
import net.thenextlvl.service.providers.luckperms.LuckPermsChatController;
import net.thenextlvl.service.providers.luckperms.LuckPermsGroupController;
import net.thenextlvl.service.providers.luckperms.LuckPermsPermissionController;
import net.thenextlvl.service.providers.multibank.MultiBankController;
import net.thenextlvl.service.providers.openeco.OpenEcoEconomyController;
import net.thenextlvl.service.providers.playerpoints.PlayerPointsEconomyController;
import net.thenextlvl.service.providers.rediseconomy.RedisEconomyController;
import net.thenextlvl.service.providers.theneweconomy.TNEBankController;
import net.thenextlvl.service.providers.theneweconomy.TNEEconomyController;
import net.thenextlvl.service.providers.totaleconomy.TotalEconomyController;
import net.thenextlvl.service.providers.zessentials.ZEssentialsEconomyController;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicePriority;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

public final class PluginListener implements Listener {
    private final Map<String, Consumer<Plugin>> registrations;
    private final Logger logger;

    @SuppressWarnings("Convert2MethodRef")
    public PluginListener(final Plugin provider) {
        this.logger = provider.getComponentLogger();
        this.registrations = Map.ofEntries(
                Map.entry("PlaceholderAPI", plugin -> {
                    registerPlaceholders(provider);
                }),
                Map.entry("ExcellentEconomy", plugin -> {
                    hookService(plugin, EconomyController.class, () -> new ExcellentEconomyController(plugin), vaultPriority(plugin));
                }),
                Map.entry("PlayerPoints", plugin -> {
                    hookService(plugin, EconomyController.class, () -> new PlayerPointsEconomyController(plugin), vaultPriority(plugin));
                }),
                Map.entry("RedisEconomy", plugin -> {
                    hookService(plugin, EconomyController.class, () -> new RedisEconomyController(plugin), vaultPriority(plugin));
                }),
                Map.entry("TotalEconomy", plugin -> {
                    hookService(plugin, EconomyController.class, () -> new TotalEconomyController(plugin), vaultPriority(plugin));
                }),
                Map.entry("openeco", plugin -> {
                    hookService(plugin, EconomyController.class, () -> new OpenEcoEconomyController(plugin), vaultPriority(plugin));
                }),
                Map.entry("zEssentials", plugin -> {
                    hookService(plugin, EconomyController.class, () -> new ZEssentialsEconomyController(plugin), vaultPriority(plugin));
                }),
                Map.entry("Essentials", plugin -> {
                    if (EssentialsEconomyController.isEnabled(plugin))
                        hookService(plugin, EconomyController.class, () -> new EssentialsEconomyController(plugin), vaultPriority(plugin));
                }),
                Map.entry("EzEconomy", plugin -> {
                    hookService(plugin, EconomyController.class, () -> new EzEconomyController(plugin), vaultPriority(plugin));
                    hookService(plugin, BankController.class, () -> new EzBankController(plugin), vaultPriority(plugin));
                }),
                Map.entry("TheNewEconomy", plugin -> {
                    hookService(plugin, EconomyController.class, () -> new TNEEconomyController(plugin), vaultPriority(plugin));
                    hookService(plugin, BankController.class, () -> new TNEBankController(plugin), vaultPriority(plugin));
                }),
                Map.entry("BankAccounts", plugin -> {
                    hookService(plugin, BankController.class, () -> new BankAccountsController(plugin), ServicePriority.Normal);
                }),
                Map.entry("MultiBank", plugin -> {
                    hookService(plugin, BankController.class, () -> new MultiBankController(plugin), ServicePriority.Normal);
                }),
                Map.entry("Citizens", plugin -> {
                    hookService(plugin, CharacterController.class, () -> new CitizensCharacterController(plugin),
                            controller -> new CitizensListener(controller), ServicePriority.Highest);
                }),
                Map.entry("DecentHolograms", plugin -> {
                    hookService(plugin, HologramController.class, () -> new DecentHologramController(), ServicePriority.Highest);
                }),
                Map.entry("FancyNpcs", plugin -> {
                    hookService(plugin, CharacterController.class, () -> new FancyCharacterController(plugin),
                            controller -> new FancyNpcsListener(controller), ServicePriority.High);
                }),
                Map.entry("GroupManager", plugin -> {
                    hookService(plugin, ChatController.class, () -> new GroupManagerChatController(), ServicePriority.Low);
                    hookService(plugin, GroupController.class, () -> new GroupManagerGroupController(), ServicePriority.Low);
                    hookService(plugin, PermissionController.class, () -> new GroupManagerPermissionController(), ServicePriority.Low);
                    hook(plugin, Permission.class, () -> new GroupManagerPermission(), Permission::getName, ServicePriority.Low);
                }),
                Map.entry("FancyHolograms", plugin -> {
                    final var version = plugin.getPluginMeta().getVersion();
                    if (version.startsWith("2")) hookService(plugin, HologramController.class,
                            () -> new net.thenextlvl.service.providers.fancyholograms.v2.FancyHologramController(),
                            ServicePriority.High);
                    else if (version.startsWith("3")) hookService(plugin, HologramController.class,
                            () -> new FancyHologramController(),
                            ServicePriority.High);
                    else logger.warn("Unsupported FancyHolograms version {}", version);
                }),
                Map.entry("LuckPerms", plugin -> {
                    hookService(plugin, ChatController.class, () -> new LuckPermsChatController(plugin), ServicePriority.Highest);
                    hookService(plugin, GroupController.class, () -> new LuckPermsGroupController(plugin), ServicePriority.Highest);
                    hookService(plugin, PermissionController.class, () -> new LuckPermsPermissionController(plugin), ServicePriority.Highest);
                })
        );
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPluginEnable(final PluginEnableEvent event) {
        final var consumer = this.registrations.get(event.getPlugin().getName());
        if (consumer == null) return;
        if (!event.getPlugin().isEnabled()) {
            logger.warn("Not adding support for {}, it disabled itself while enabling", event.getPlugin().getName());
            return;
        }
        consumer.accept(event.getPlugin());
    }

    /**
     * Returns the priority with which the plugin registered its own Vault economy, so that ServiceIO and Vault callers
     * end up with the same economy. A plugin without one, for example because its Vault support is turned off, does not
     * get ahead of other economies.
     */
    private static ServicePriority vaultPriority(final Plugin plugin) {
        return plugin.getServer().getServicesManager().getRegistrations(plugin).stream()
                .filter(registration -> !(registration.getProvider() instanceof Wrapper))
                .filter(registration -> registration.getService() == Economy.class
                        || registration.getService() == net.milkbowl.vault2.economy.Economy.class)
                .map(RegisteredServiceProvider::getPriority)
                .max(Comparator.naturalOrder())
                .orElse(ServicePriority.Lowest);
    }

    private void registerPlaceholders(final Plugin plugin) {
        new PlaceholderExpansionBuilder(plugin)
                .registerStore(new ServiceBankPlaceholderStore(plugin))
                .registerStore(new ServiceChatPlaceholderStore(plugin))
                .registerStore(new ServiceEconomyPlaceholderStore(plugin))
                .registerStore(new ServiceGroupPlaceholderStore(plugin))
                .register();

        final var authors = new ArrayList<>(plugin.getPluginMeta().getAuthors());
        authors.add("creatorfromhell");

        new PlaceholderExpansionBuilder(plugin, "vaultunlocked")
                .setAuthors(authors)
                .setVersion("2.13.1")
                .registerStore(new UnlockedEconomyPlaceholderStore(plugin))
                .register();
    }

    private <T extends Controller> void hookService(final Plugin plugin, final Class<T> type, final Supplier<? extends T> controller,
                                                    final Function<T, Listener> listener, final ServicePriority priority) {
        final T hook = hookService(plugin, type, controller, priority);
        if (hook != null) plugin.getServer().getPluginManager().registerEvents(listener.apply(hook), plugin);
    }

    private <T extends Controller> @Nullable T hookService(final Plugin plugin, final Class<T> type, final Supplier<? extends T> controller, final ServicePriority priority) {
        return hook(plugin, type, controller, Controller::getName, priority);
    }

    private <T> @Nullable T hook(final Plugin plugin, final Class<T> type, final Supplier<? extends T> controller, final Function<T, String> name, final ServicePriority priority) {
        try {
            final var provider = controller.get();
            plugin.getServer().getServicesManager().register(type, provider, plugin, priority);
            logger.info("Initialized support for {} as {} ({})", name.apply(provider), type.getSimpleName(), priority.name());
            return provider;
        } catch (final Exception | LinkageError e) {
            logger.error("Failed to add {} for {} - make sure you're using a compatible version!",
                    type.getSimpleName(), plugin.getName(), e);
            ServiceBootstrapper.ERROR_TRACKER.trackError(e);
            return null;
        }
    }
}
