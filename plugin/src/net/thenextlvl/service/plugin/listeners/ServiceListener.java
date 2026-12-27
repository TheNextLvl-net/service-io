package net.thenextlvl.service.plugin.listeners;

import net.thenextlvl.service.Controller;
import net.thenextlvl.service.DoNotWrap;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.bank.BankController;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.plugin.wrapper.Holders;
import net.thenextlvl.service.plugin.wrapper.Wrapper;
import net.thenextlvl.service.plugin.wrapper.service.BankServiceWrapper;
import net.thenextlvl.service.plugin.wrapper.service.EconomyServiceWrapper;
import net.thenextlvl.service.plugin.wrapper.service.PermissionServiceWrapper;
import net.thenextlvl.service.plugin.wrapper.vault.VaultChatServiceWrapper;
import net.thenextlvl.service.plugin.wrapper.vault.VaultEconomyServiceWrapper;
import net.thenextlvl.service.plugin.wrapper.vault.VaultPermissionServiceWrapper;
import net.thenextlvl.service.plugin.wrapper.vaultunlocked.VaultUnlockedChatServiceWrapper;
import net.thenextlvl.service.plugin.wrapper.vaultunlocked.VaultUnlockedEconomyServiceWrapper;
import net.thenextlvl.service.plugin.wrapper.vaultunlocked.VaultUnlockedPermissionServiceWrapper;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServiceRegisterEvent;
import org.bukkit.event.server.ServiceUnregisterEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.ServicesManager;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

public final class ServiceListener implements Listener {
    private final Map<Object, List<Object>> wrappers = Collections.synchronizedMap(new IdentityHashMap<>());
    private final AtomicInteger changes = new AtomicInteger();
    private final Plugin plugin;

    public ServiceListener(final Plugin plugin) {
        this.plugin = plugin;
        getServicesManager().getKnownServices().forEach(aClass ->
                getServicesManager().getRegistrations(aClass).forEach(this::safeLoadWrapper));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onServiceUnregister(final ServiceUnregisterEvent event) {
        changes.incrementAndGet();
        final var provider = event.getProvider().getProvider();
        final var registered = wrappers.remove(provider);
        if (registered != null) registered.forEach(getServicesManager()::unregister);
        final var type = provider instanceof Controller ? "controller"
                : provider instanceof Wrapper ? "service wrapper" : null;
        if (type != null) plugin.getComponentLogger().info("Unregistered {} for {} - {} ({})", type,
                event.getProvider().getPlugin().getName(),
                event.getProvider().getProvider().getClass().getName(),
                event.getProvider().getPriority().name());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onServiceRegister(final ServiceRegisterEvent event) {
        changes.incrementAndGet();
        safeLoadWrapper(event.getProvider());
    }

    private void safeLoadWrapper(final RegisteredServiceProvider<?> provider) {
        try {
            loadWrapper(provider);
        } catch (final Throwable t) {
            plugin.getComponentLogger().error("Failed to register wrapper for {}", provider.getPlugin().getName(), t);
        }
    }

    @SuppressWarnings({"unchecked", "IfCanBeSwitch"})
    private void loadWrapper(final RegisteredServiceProvider<?> registered) {
        final var provider = registered.getProvider();

        if (provider.getClass().isAnnotationPresent(DoNotWrap.class)) return;
        if (provider instanceof Wrapper) return;

        if (provider instanceof PermissionController) {
            loadVaultPermissionWrappers((RegisteredServiceProvider<PermissionController>) registered);
            loadVaultUnlockedPermissionWrappers((RegisteredServiceProvider<PermissionController>) registered);
        } else if (provider instanceof net.milkbowl.vault2.permission.Permission) {
            loadVaultUnlockedServicePermissionWrapper((RegisteredServiceProvider<net.milkbowl.vault2.permission.Permission>) registered);
        } else if (provider instanceof net.milkbowl.vault.permission.Permission) {
            loadServicePermissionWrapper((RegisteredServiceProvider<net.milkbowl.vault.permission.Permission>) registered);
        } else if (provider instanceof EconomyController) {
            loadVaultEconomyWrapper((RegisteredServiceProvider<EconomyController>) registered);
            loadVaultUnlockedEconomyWrapper((RegisteredServiceProvider<EconomyController>) registered);
        } else if (provider instanceof net.milkbowl.vault2.economy.Economy) {
            loadVaultUnlockedServiceEconomyWrapper((RegisteredServiceProvider<net.milkbowl.vault2.economy.Economy>) registered);
        } else if (provider instanceof net.milkbowl.vault.economy.Economy) {
            loadServiceEconomyWrapper((RegisteredServiceProvider<net.milkbowl.vault.economy.Economy>) registered);
            loadVaultUnlockedVaultEconomyWrapper((RegisteredServiceProvider<net.milkbowl.vault.economy.Economy>) registered);
        } else if (provider instanceof net.milkbowl.vault2.chat.Chat) {
            loadVaultUnlockedServiceChatWrapper((RegisteredServiceProvider<net.milkbowl.vault2.chat.Chat>) registered);
        } else if (provider instanceof net.milkbowl.vault.chat.Chat) {
            loadServiceChatWrapper((RegisteredServiceProvider<net.milkbowl.vault.chat.Chat>) registered);
        }
    }

    private void loadServicePermissionWrapper(final RegisteredServiceProvider<net.milkbowl.vault.permission.Permission> provider) {
        dropChatOnlyWrappers(provider.getPlugin(), net.milkbowl.vault.chat.Chat.class);
        final var service = new PermissionServiceWrapper(provider.getProvider().getName(), provider::getProvider,
                remember(() -> provided(provider.getPlugin(), net.milkbowl.vault.chat.Chat.class)), provider.getPlugin());
        final var priority = getWrapperPriority(provider);
        register(provider, PermissionController.class, service, priority);
        register(provider, net.milkbowl.vault2.permission.Permission.class,
                new VaultUnlockedPermissionServiceWrapper(service, provider.getPlugin()), priority);
        plugin.getComponentLogger().info("Registered permission service and vault unlocked permission wrappers for {} - {} ({})",
                provider.getPlugin().getName(), provider.getProvider().getName(), priority.name());
    }


    private void loadServiceEconomyWrapper(final RegisteredServiceProvider<net.milkbowl.vault.economy.Economy> provider) {
        final var wrapper = new EconomyServiceWrapper(provider.getProvider(), provider.getPlugin());
        final var priority = getWrapperPriority(provider);
        register(provider, EconomyController.class, wrapper, priority);
        plugin.getComponentLogger().info("Registered economy service wrapper for {} - {} ({})",
                provider.getPlugin().getName(), provider.getProvider().getName(), priority.name());

        if (!provider.getProvider().hasBankSupport()) return;
        final var banks = new BankServiceWrapper(provider.getProvider(), provider.getPlugin());
        register(provider, BankController.class, banks, priority);
        plugin.getComponentLogger().info("Registered bank service wrapper for {} - {} ({})",
                provider.getPlugin().getName(), provider.getProvider().getName(), priority.name());
    }

    /**
     * Makes the chat of a plugin available. It belongs to the permission provider of the same plugin, which looks it up
     * on its own. The chat of a plugin without one is combined with the permissions of the best provider on Vault.
     */
    private void loadServiceChatWrapper(final RegisteredServiceProvider<net.milkbowl.vault.chat.Chat> provider) {
        final var priority = getWrapperPriority(provider);
        final var service = new PermissionServiceWrapper(provider.getProvider().getName(),
                remember(() -> permissions(provider.getPlugin(), net.milkbowl.vault.permission.Permission.class)),
                provider::getProvider, provider.getPlugin());
        if (provided(provider.getPlugin(), net.milkbowl.vault.permission.Permission.class) == null)
            register(provider, PermissionController.class, service, priority);
        register(provider, net.milkbowl.vault2.chat.Chat.class, new VaultUnlockedChatServiceWrapper(
                permissions(provider.getPlugin(), net.milkbowl.vault2.permission.Permission.class), service, provider.getPlugin()), priority);
        plugin.getComponentLogger().info("Registered chat service and vault unlocked chat wrappers for {} - {} ({})",
                provider.getPlugin().getName(), provider.getProvider().getName(), priority.name());
    }


    private void loadVaultPermissionWrappers(final RegisteredServiceProvider<PermissionController> provider) {
        final var controller = provider.getProvider();
        final var permission = new VaultPermissionServiceWrapper(controller, provider.getPlugin());
        final var priority = getWrapperPriority(provider);
        register(provider, net.milkbowl.vault.permission.Permission.class, permission, priority);
        if (Holders.hasPrefixes(controller)) register(provider, net.milkbowl.vault.chat.Chat.class,
                new VaultChatServiceWrapper(permission, controller, provider.getPlugin()), priority);
        plugin.getComponentLogger().info("Registered vault permission wrappers for {} - {} ({})",
                provider.getPlugin().getName(), provider.getProvider().getName(), priority.name());
    }


    private void loadVaultEconomyWrapper(final RegisteredServiceProvider<EconomyController> provider) {
        final var wrapper = new VaultEconomyServiceWrapper(provider.getProvider(), provider.getPlugin());
        final var priority = getWrapperPriority(provider);
        register(provider, net.milkbowl.vault.economy.Economy.class, wrapper, priority);
        plugin.getComponentLogger().info("Registered vault economy wrapper for {} - {} ({})",
                provider.getPlugin().getName(), provider.getProvider().getName(), priority.name());
    }


    private void loadVaultUnlockedPermissionWrappers(final RegisteredServiceProvider<PermissionController> provider) {
        final var controller = provider.getProvider();
        final var permission = new VaultUnlockedPermissionServiceWrapper(controller, provider.getPlugin());
        final var priority = getWrapperPriority(provider);
        register(provider, net.milkbowl.vault2.permission.Permission.class, permission, priority);
        if (Holders.hasPrefixes(controller)) register(provider, net.milkbowl.vault2.chat.Chat.class,
                new VaultUnlockedChatServiceWrapper(permission, controller, provider.getPlugin()), priority);
        plugin.getComponentLogger().info("Registered vault unlocked permission wrappers for {} - {} ({})",
                provider.getPlugin().getName(), provider.getProvider().getName(), priority.name());
    }


    private void loadVaultUnlockedEconomyWrapper(final RegisteredServiceProvider<EconomyController> provider) {
        final var wrapper = new VaultUnlockedEconomyServiceWrapper(provider.getProvider(), provider.getPlugin());
        final var priority = getWrapperPriority(provider);
        register(provider, net.milkbowl.vault2.economy.Economy.class, wrapper, priority);
        plugin.getComponentLogger().info("Registered vault unlocked economy wrapper for {} - {} ({})",
                provider.getPlugin().getName(), provider.getProvider().getName(), priority.name());
    }


    private void loadVaultUnlockedServicePermissionWrapper(final RegisteredServiceProvider<net.milkbowl.vault2.permission.Permission> provider) {
        dropChatOnlyWrappers(provider.getPlugin(), net.milkbowl.vault2.chat.Chat.class);
        final var service = new net.thenextlvl.service.plugin.wrapper.service.VaultUnlockedPermissionServiceWrapper(
                provider.getProvider().getName(), provider::getProvider,
                remember(() -> provided(provider.getPlugin(), net.milkbowl.vault2.chat.Chat.class)), provider.getPlugin());
        final var priority = getWrapperPriority(provider);
        register(provider, PermissionController.class, service, priority);
        plugin.getComponentLogger().info("Registered vault unlocked permission service wrapper for {} - {} ({})",
                provider.getPlugin().getName(), provider.getProvider().getName(), priority.name());
    }


    private void loadVaultUnlockedServiceEconomyWrapper(final RegisteredServiceProvider<net.milkbowl.vault2.economy.Economy> provider) {
        final var wrapper = new net.thenextlvl.service.plugin.wrapper.service.VaultUnlockedEconomyServiceWrapper(provider.getProvider(), provider.getPlugin());
        final var priority = getWrapperPriority(provider);
        register(provider, EconomyController.class, wrapper, priority);
        plugin.getComponentLogger().info("Registered vault unlocked economy service wrapper for {} - {} ({})",
                provider.getPlugin().getName(), provider.getProvider().getName(), priority.name());
    }

    private void loadVaultUnlockedVaultEconomyWrapper(final RegisteredServiceProvider<net.milkbowl.vault.economy.Economy> provider) {
        final var service = new EconomyServiceWrapper(provider.getProvider(), provider.getPlugin());
        final var wrapper = new VaultUnlockedEconomyServiceWrapper(service, provider.getPlugin());
        final var priority = getWrapperPriority(provider);
        register(provider, net.milkbowl.vault2.economy.Economy.class, wrapper, priority);
        plugin.getComponentLogger().info("Registered vault to vault unlocked economy wrapper for {} - {} ({})",
                provider.getPlugin().getName(), provider.getProvider().getName(), priority.name());
    }

    private void loadVaultUnlockedServiceChatWrapper(final RegisteredServiceProvider<net.milkbowl.vault2.chat.Chat> provider) {
        if (provided(provider.getPlugin(), net.milkbowl.vault2.permission.Permission.class) != null) return;
        final var service = new net.thenextlvl.service.plugin.wrapper.service.VaultUnlockedPermissionServiceWrapper(
                provider.getProvider().getName(), remember(() -> permissions(provider.getPlugin(), net.milkbowl.vault2.permission.Permission.class)),
                provider::getProvider, provider.getPlugin());
        final var priority = getWrapperPriority(provider);
        register(provider, PermissionController.class, service, priority);
        plugin.getComponentLogger().info("Registered vault unlocked chat service wrapper for {} - {} ({})",
                provider.getPlugin().getName(), provider.getProvider().getName(), priority.name());
    }


    /**
     * Remembers what a lookup found until a service is registered or unregistered. Wrappers look up their provider on
     * each permission check, and searching the services takes longer than the check itself.
     */
    private <T> Supplier<@Nullable T> remember(final Supplier<@Nullable T> lookup) {
        final var remembered = new AtomicReference<@Nullable Found<T>>();
        return () -> {
            final var current = changes.get();
            final var last = remembered.get();
            if (last != null && last.change() == current) return last.service();
            final var service = lookup.get();
            remembered.set(new Found<>(service, current));
            return service;
        };
    }

    private record Found<T>(@Nullable T service, int change) {
    }

    /**
     * Returns the service that a plugin itself registered with the highest priority.
     */
    private <T> @Nullable T provided(final Plugin provider, final Class<T> type) {
        return getServicesManager().getRegistrations(type).stream()
                .filter(registration -> registration.getPlugin().equals(provider))
                .map(RegisteredServiceProvider::getProvider)
                .filter(service -> !(service instanceof Wrapper) && !service.getClass().isAnnotationPresent(DoNotWrap.class))
                .findFirst().orElse(null);
    }

    /**
     * Returns the permissions of a plugin, or those with the highest priority if the plugin has none.
     */
    private <T> @Nullable T permissions(final Plugin provider, final Class<T> type) {
        final var own = provided(provider, type);
        return own != null ? own : getServicesManager().load(type);
    }

    /**
     * Unregisters the permission controllers made for the chat of a plugin before it registered its permissions.
     */
    private void dropChatOnlyWrappers(final Plugin provider, final Class<?> chat) {
        final var service = provided(provider, chat);
        if (service == null) return;
        final var registered = wrappers.get(service);
        if (registered == null) return;
        registered.stream().filter(PermissionController.class::isInstance).toList().forEach(wrapper -> {
            registered.remove(wrapper);
            getServicesManager().unregister(PermissionController.class, wrapper);
        });
    }

    private <T> void register(final RegisteredServiceProvider<?> original, final Class<T> type, final T wrapper, final ServicePriority priority) {
        getServicesManager().register(type, wrapper, original.getPlugin(), priority);
        wrappers.computeIfAbsent(original.getProvider(), ignored -> new ArrayList<>()).add(wrapper);
    }

    private ServicesManager getServicesManager() {
        return plugin.getServer().getServicesManager();
    }

    private ServicePriority getWrapperPriority(final RegisteredServiceProvider<?> provider) {
        return switch (provider.getPriority()) {
            case Highest -> ServicePriority.High;
            case High -> ServicePriority.Normal;
            case Normal -> ServicePriority.Low;
            case Low, Lowest -> ServicePriority.Lowest;
        };
    }
}
