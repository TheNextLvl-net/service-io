package net.thenextlvl.service.plugin.listeners;

import net.milkbowl.vault.chat.Chat;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.permission.Permission;
import net.milkbowl.vault2.chat.ChatUnlocked;
import net.milkbowl.vault2.permission.PermissionUnlocked;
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
import net.thenextlvl.service.plugin.wrapper.vaultunlocked.ChatUnlockedServiceWrapper;
import net.thenextlvl.service.plugin.wrapper.vaultunlocked.PermissionUnlockedServiceWrapper;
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
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * Offers what a plugin registers on the APIs it does not provide itself.
 * <p>
 * A plugin's own services always win over a wrapper, and a controller over a Vault service as the source of one, no matter
 * in which order they are registered.
 */
public final class ServiceListener implements Listener {
    private static final Set<Class<?>> ECONOMY = Set.of(EconomyController.class, BankController.class,
            Economy.class, net.milkbowl.vault2.economy.Economy.class);
    private static final Set<Class<?>> PERMISSIONS = Set.of(PermissionController.class,
            Permission.class, Chat.class,
            net.milkbowl.vault2.permission.Permission.class, net.milkbowl.vault2.chat.Chat.class,
            PermissionUnlocked.class, ChatUnlocked.class);

    private final Map<Plugin, List<Registered>> economies = new HashMap<>();
    private final Map<Plugin, List<Registered>> permissions = new HashMap<>();
    private final AtomicInteger changes = new AtomicInteger();
    private final Plugin plugin;

    public ServiceListener(final Plugin plugin) {
        this.plugin = plugin;
        getServicesManager().getKnownServices().forEach(type -> getServicesManager().getRegistrations(type)
                .forEach(registration -> update(registration, true)));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onServiceUnregister(final ServiceUnregisterEvent event) {
        changes.incrementAndGet();
        final var provider = event.getProvider().getProvider();
        final var type = provider instanceof Wrapper ? "service wrapper"
                : provider instanceof Controller ? "controller" : null;
        if (type != null) plugin.getComponentLogger().info("Unregistered {} for {} - {} ({})", type,
                event.getProvider().getPlugin().getName(),
                event.getProvider().getProvider().getClass().getName(),
                event.getProvider().getPriority().name());
        update(event.getProvider(), owner(event.getProvider(), plugin).isEnabled());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onServiceRegister(final ServiceRegisterEvent event) {
        changes.incrementAndGet();
        update(event.getProvider(), true);
    }

    /**
     * Updates the wrappers of a plugin after one of its services changed.
     *
     * @param add whether to add missing wrappers, which a plugin that is being disabled must not get
     */
    private void update(final RegisteredServiceProvider<?> changed, final boolean add) {
        if (changed.getProvider() instanceof Wrapper) return;
        final var provider = owner(changed, plugin);
        try {
            if (ECONOMY.contains(changed.getService())) apply(provider, economies, planEconomy(provider), add);
            if (PERMISSIONS.contains(changed.getService()))
                apply(provider, permissions, planPermissions(provider), add);
        } catch (final Throwable t) {
            plugin.getComponentLogger().error("Failed to register wrapper for {}", provider.getName(), t);
        }
    }

    private void apply(
            final Plugin provider, final Map<Plugin, List<Registered>> wrappers,
            final List<Planned<?>> planned, final boolean add
    ) {
        final var outdated = new ArrayList<Registered>();
        final var missing = new ArrayList<>(planned);
        synchronized (this) {
            final var current = wrappers.computeIfAbsent(provider, ignored -> new ArrayList<>());
            current.removeIf(registered -> {
                if (missing.removeIf(registered.plan()::matches)) return false;
                return outdated.add(registered);
            });
            if (current.isEmpty()) wrappers.remove(provider);
        }
        outdated.forEach(registered -> getServicesManager().unregister(registered.wrapper()));
        if (add) missing.forEach(plan -> register(provider, wrappers, plan));
    }

    private <T> void register(
            final Plugin provider, final Map<Plugin, List<Registered>> wrappers, final Planned<T> plan
    ) {
        final var wrapper = plan.wrapper().get();
        synchronized (this) {
            wrappers.computeIfAbsent(provider, ignored -> new ArrayList<>()).add(new Registered(plan, wrapper));
        }
        getServicesManager().register(plan.type(), wrapper, provider, plan.priority());
        plugin.getComponentLogger().info("Registered {} wrapper for {} - {} ({})",
                plan.description(), provider.getName(), plan.name(), plan.priority().name());
    }

    private List<Planned<?>> planEconomy(final Plugin provider) {
        final var controllers = own(provider, EconomyController.class);
        final var banks = own(provider, BankController.class);
        final var vault = own(provider, Economy.class);
        final var unlocked = own(provider, net.milkbowl.vault2.economy.Economy.class);
        final var hooks = vault.stream().filter(ServiceListener::isWrapped).toList();
        final var planned = new ArrayList<Planned<?>>();

        controllers.forEach(registration -> {
            final var controller = registration.getProvider();
            if (vault.isEmpty() && isWrapped(registration))
                planned.add(plan(Economy.class, "vault economy", registration, controller.getName(),
                        () -> new VaultEconomyServiceWrapper(controller, provider)));
            if (!unlocked.isEmpty()) return;
            if (!hooks.isEmpty()) {
                final var hook = hooks.getFirst().getProvider();
                planned.add(plan(net.milkbowl.vault2.economy.Economy.class, "vault unlocked economy", registration,
                        controller.getName(), () -> new VaultUnlockedEconomyServiceWrapper(
                                controller, new EconomyServiceWrapper(hook, provider), provider
                        ), hook));
            } else if (isWrapped(registration)) {
                planned.add(plan(net.milkbowl.vault2.economy.Economy.class, "vault unlocked economy", registration,
                        controller.getName(), () -> new VaultUnlockedEconomyServiceWrapper(controller, provider)));
            }
        });
        hooks.forEach(registration -> {
            final var economy = registration.getProvider();
            if (controllers.isEmpty()) {
                planned.add(plan(EconomyController.class, "economy service", registration, economy.getName(),
                        () -> new EconomyServiceWrapper(economy, provider)));
                if (unlocked.isEmpty())
                    planned.add(plan(net.milkbowl.vault2.economy.Economy.class, "vault to vault unlocked economy",
                            registration, economy.getName(), () -> new VaultUnlockedEconomyServiceWrapper(
                                    new EconomyServiceWrapper(economy, provider), provider
                            )));
            }
            if (banks.isEmpty() && economy.hasBankSupport())
                planned.add(plan(BankController.class, "bank service", registration, economy.getName(),
                        () -> new BankServiceWrapper(economy, provider)));
        });
        if (controllers.isEmpty()) unlocked.stream().filter(ServiceListener::isWrapped).forEach(registration -> {
            final var economy = registration.getProvider();
            final Supplier<EconomyController> service = () ->
                    new net.thenextlvl.service.plugin.wrapper.service.VaultUnlockedEconomyServiceWrapper(
                            economy, provider
                    );
            planned.add(plan(
                    EconomyController.class, "vault unlocked economy service", registration, economy.getName(), service
            ));
            if (vault.isEmpty())
                planned.add(plan(Economy.class, "vault unlocked to vault economy", registration, economy.getName(),
                        () -> new VaultEconomyServiceWrapper(service.get(), provider)));
        });
        return planned;
    }

    /**
     * Plans the wrappers for permissions and chats. A chat belongs to the permissions of the same plugin, which look it up on
     * their own. The chat of a plugin without permissions is combined with the best ones on the same API.
     */
    private List<Planned<?>> planPermissions(final Plugin provider) {
        final var controllers = own(provider, PermissionController.class);
        final var vault = own(provider, Permission.class);
        final var vaultChat = own(provider, Chat.class);
        final var unlocked = own(provider, net.milkbowl.vault2.permission.Permission.class);
        final var unlockedChat = own(provider, net.milkbowl.vault2.chat.Chat.class);
        final var current = own(provider, PermissionUnlocked.class);
        final var currentChat = own(provider, ChatUnlocked.class);
        final var planned = new ArrayList<Planned<?>>();

        controllers.forEach(registration -> {
            final var controller = registration.getProvider();
            final var prefixes = Holders.hasPrefixes(controller);
            final var name = controller.getName();
            if (vault.isEmpty() && isWrapped(registration))
                planned.add(plan(Permission.class, "vault permission", registration, name,
                        () -> new VaultPermissionServiceWrapper(controller, provider)));
            if (prefixes && vaultChat.isEmpty() && isWrapped(registration))
                planned.add(plan(Chat.class, "vault chat", registration, name, () -> new VaultChatServiceWrapper(
                        first(vault, () -> new VaultPermissionServiceWrapper(controller, provider)), controller,
                        provider
                )));
            if (unlocked.isEmpty()
                    && (isWrapped(registration) || vault.stream().anyMatch(ServiceListener::isWrapped)))
                planned.add(plan(net.milkbowl.vault2.permission.Permission.class, "vault unlocked permission",
                        registration, name, () -> new VaultUnlockedPermissionServiceWrapper(controller, provider)));
            if (prefixes
                    && unlockedChat.isEmpty()
                    && (isWrapped(registration) || vaultChat.stream().anyMatch(ServiceListener::isWrapped)))
                planned.add(plan(net.milkbowl.vault2.chat.Chat.class, "vault unlocked chat", registration, name,
                        () -> new VaultUnlockedChatServiceWrapper(
                                first(unlocked, () -> new VaultUnlockedPermissionServiceWrapper(controller, provider)),
                                controller, provider
                        )));
            if (current.isEmpty()
                    && (isWrapped(registration)
                            || Stream.concat(vault.stream(), unlocked.stream()).anyMatch(ServiceListener::isWrapped)))
                planned.add(plan(PermissionUnlocked.class, "permission unlocked", registration, name,
                        () -> new PermissionUnlockedServiceWrapper(controller, provider)));
            if (prefixes
                    && currentChat.isEmpty()
                    && (isWrapped(registration)
                            || Stream.concat(vaultChat.stream(), unlockedChat.stream())
                                    .anyMatch(ServiceListener::isWrapped)))
                planned.add(plan(ChatUnlocked.class, "chat unlocked", registration, name,
                        () -> new ChatUnlockedServiceWrapper(controller, provider)));
        });
        vault.stream()
                .filter(ServiceListener::isWrapped)
                .filter(ignored -> controllers.isEmpty())
                .forEach(registration -> {
                    final var name = registration.getProvider().getName();
                    final Supplier<PermissionServiceWrapper> service = () -> new PermissionServiceWrapper(name,
                            registration::getProvider, remember(() -> provided(provider, Chat.class)), provider);
                    if (current.stream().noneMatch(ServiceListener::isWrapped))
                        planned.add(
                                plan(PermissionController.class, "permission service", registration, name, service)
                        );
                    if (current.isEmpty() && unlocked.stream().noneMatch(ServiceListener::isWrapped))
                        planned.add(plan(PermissionUnlocked.class, "vault to permission unlocked", registration, name,
                                () -> new PermissionUnlockedServiceWrapper(service.get(), provider)));
                    if (unlocked.isEmpty())
                        planned.add(plan(net.milkbowl.vault2.permission.Permission.class,
                                "vault to vault unlocked permission", registration, name,
                                () -> new VaultUnlockedPermissionServiceWrapper(service.get(), provider)));
                });
        vaultChat.stream().filter(ServiceListener::isWrapped).forEach(registration -> {
            final var name = registration.getProvider().getName();
            final Supplier<PermissionServiceWrapper> service = () -> new PermissionServiceWrapper(name,
                    remember(() -> permissions(provider, Permission.class)),
                    registration::getProvider, provider);
            if (controllers.isEmpty() && vault.stream().noneMatch(ServiceListener::isWrapped))
                planned.add(plan(PermissionController.class, "chat service", registration, name, service));
            final var withoutPrefixes = controllers.stream()
                    .map(RegisteredServiceProvider::getProvider)
                    .noneMatch(Holders::hasPrefixes);
            if (withoutPrefixes
                    && currentChat.isEmpty()
                    && unlockedChat.stream().noneMatch(ServiceListener::isWrapped))
                planned.add(plan(ChatUnlocked.class, "vault to chat unlocked", registration, name,
                        () -> new ChatUnlockedServiceWrapper(service.get(), provider)));
            if (withoutPrefixes && unlockedChat.isEmpty())
                // jpm-ignore lint/correctness/Nullability: SuperPerms is always registered, so there are permissions
                planned.add(plan(net.milkbowl.vault2.chat.Chat.class, "vault to vault unlocked chat", registration,
                        name, () -> new VaultUnlockedChatServiceWrapper(
                                permissions(provider, net.milkbowl.vault2.permission.Permission.class), service.get(),
                                provider
                        )));
        });
        if (!controllers.isEmpty()) return planned;
        final var permission = firstWrapped(current, unlocked);
        final var chat = firstWrapped(currentChat, unlockedChat);
        if (vault.isEmpty()) permission.ifPresent(registration ->
                planned.add(plan(Permission.class, "vault unlocked to vault permission", registration,
                        name(registration),
                        () -> new VaultPermissionServiceWrapper(unlockedService(provider, registration), provider))));
        if (vaultChat.isEmpty()) chat.ifPresent(registration -> {
            final var source = vault.isEmpty() ? permission : Optional.of(vault.getFirst());
            // jpm-ignore lint/correctness/Nullability: SuperPerms is always registered, so there are permissions
            planned.add(plan(Chat.class, "vault unlocked to vault chat", registration, name(registration),
                    () -> new VaultChatServiceWrapper(
                            vault.isEmpty() && permission.isPresent()
                                    ? new VaultPermissionServiceWrapper(
                                            unlockedService(provider, permission.get()), provider
                                    )
                                    : vault.isEmpty() ? permissions(provider, Permission.class)
                                    : vault.getFirst().getProvider(),
                            unlockedService(provider, registration), provider
                    ),
                    source.map(RegisteredServiceProvider::getProvider).stream().toArray()));
        });
        unlocked.stream().filter(ServiceListener::isWrapped).forEach(registration -> {
            if (current.stream().noneMatch(ServiceListener::isWrapped))
                planned.add(plan(PermissionController.class, "vault unlocked permission service", registration,
                        name(registration), () -> unlockedService(provider, registration)));
            if (current.isEmpty())
                planned.add(plan(PermissionUnlocked.class, "vault unlocked to permission unlocked", registration,
                        name(registration),
                        () -> new PermissionUnlockedServiceWrapper(unlockedService(provider, registration), provider)));
        });
        unlockedChat.stream()
                .filter(ServiceListener::isWrapped)
                .filter(ignored -> currentChat.isEmpty())
                .forEach(registration ->
                        planned.add(plan(ChatUnlocked.class, "vault unlocked to chat unlocked", registration,
                                name(registration), () -> new ChatUnlockedServiceWrapper(
                                        unlockedService(provider, registration), provider
                                ))));
        current.stream().filter(ServiceListener::isWrapped).forEach(registration ->
                planned.add(plan(PermissionController.class, "permission unlocked service", registration,
                        name(registration), () -> unlockedService(provider, registration))));
        if (permission.isPresent()) return planned;
        currentChat.stream().filter(ServiceListener::isWrapped).forEach(registration ->
                planned.add(plan(PermissionController.class, "chat unlocked service", registration, name(registration),
                        () -> unlockedService(provider, registration))));
        if (currentChat.stream().noneMatch(ServiceListener::isWrapped))
            unlockedChat.stream().filter(ServiceListener::isWrapped).forEach(registration ->
                    planned.add(plan(PermissionController.class, "vault unlocked chat service", registration,
                            name(registration), () -> unlockedService(provider, registration))));
        return planned;
    }

    /**
     * Wraps permissions or a chat of VaultUnlocked together with the other one of the same plugin.
     */
    private PermissionController unlockedService(
            final Plugin provider, final RegisteredServiceProvider<?> registration
    ) {
        return switch (registration.getProvider()) {
            case final PermissionUnlocked permission ->
                    new net.thenextlvl.service.plugin.wrapper.service.PermissionUnlockedServiceWrapper(
                            permission.getName(),
                            () -> permission, remember(() -> provided(provider, ChatUnlocked.class)), provider
                    );
            case final ChatUnlocked chat ->
                    new net.thenextlvl.service.plugin.wrapper.service.PermissionUnlockedServiceWrapper(chat.getName(),
                            remember(() -> permissions(provider, PermissionUnlocked.class)), () -> chat, provider);
            case final net.milkbowl.vault2.permission.Permission permission ->
                    new net.thenextlvl.service.plugin.wrapper.service.VaultUnlockedPermissionServiceWrapper(
                            permission.getName(),
                            () -> permission, remember(() -> provided(provider, net.milkbowl.vault2.chat.Chat.class)),
                            provider
                    );
            case final net.milkbowl.vault2.chat.Chat chat ->
                    new net.thenextlvl.service.plugin.wrapper.service.VaultUnlockedPermissionServiceWrapper(
                            chat.getName(),
                            remember(() -> permissions(provider, net.milkbowl.vault2.permission.Permission.class)),
                            () -> chat, provider
                    );
            default ->
                    throw new IllegalArgumentException("Not a service of VaultUnlocked: " + registration.getService());
        };
    }

    private static String name(final RegisteredServiceProvider<?> registration) {
        return switch (registration.getProvider()) {
            case final PermissionUnlocked permission -> permission.getName();
            case final ChatUnlocked chat -> chat.getName();
            case final net.milkbowl.vault2.permission.Permission permission -> permission.getName();
            case final net.milkbowl.vault2.chat.Chat chat -> chat.getName();
            default -> registration.getPlugin().getName();
        };
    }

    private static Optional<RegisteredServiceProvider<?>> firstWrapped(
            final List<? extends RegisteredServiceProvider<?>> preferred,
            final List<? extends RegisteredServiceProvider<?>> others
    ) {
        return Stream.concat(preferred.stream(), others.stream())
                .filter(ServiceListener::isWrapped).findFirst();
    }

    private static <T> T first(final List<RegisteredServiceProvider<T>> own, final Supplier<T> fallback) {
        return own.isEmpty() ? fallback.get() : own.getFirst().getProvider();
    }

    private static boolean isWrapped(final RegisteredServiceProvider<?> registration) {
        return !registration.getProvider().getClass().isAnnotationPresent(DoNotWrap.class);
    }

    private <T> Planned<T> plan(
            final Class<T> type, final String description, final RegisteredServiceProvider<?> source, final String name,
            final Supplier<? extends T> wrapper, final Object... others
    ) {
        final var sources = new ArrayList<>(List.of(others));
        sources.addFirst(source.getProvider());
        return new Planned<>(type, description, name, sources, getWrapperPriority(source), wrapper);
    }

    /**
     * A wrapper a plugin should have.
     *
     * @param sources the services of the plugin that the wrapper asks
     */
    private record Planned<T>(
            Class<T> type, String description, String name, List<Object> sources,
            ServicePriority priority,
            Supplier<? extends T> wrapper
    ) {
        private boolean matches(final Planned<?> other) {
            if (type != other.type || priority != other.priority || sources.size() != other.sources.size())
                return false;
            for (var i = 0; i < sources.size(); i++) if (sources.get(i) != other.sources.get(i)) return false;
            return true;
        }
    }

    private record Registered(Planned<?> plan, Object wrapper) {
    }

    /**
     * Returns the plugin a service belongs to. Some plugins, such as RedisEconomy, register their Vault hook in the name of
     * the plugin Vault, which is ServiceIO.
     *
     * @param registration the service
     * @param plugin       ServiceIO
     * @return the plugin that made the service
     */
    static Plugin owner(final RegisteredServiceProvider<?> registration, final Plugin plugin) {
        if (!registration.getPlugin().equals(plugin)) return registration.getPlugin();
        try {
            return JavaPlugin.getProvidingPlugin(registration.getProvider().getClass());
        } catch (final IllegalArgumentException | IllegalStateException ignored) {
            return plugin;
        }
    }

    /**
     * Returns the services a plugin registered itself, those with the highest priority first.
     */
    private <T> List<RegisteredServiceProvider<T>> own(final Plugin provider, final Class<T> type) {
        return getServicesManager().getRegistrations(type).stream()
                .filter(registration -> owner(registration, plugin).equals(provider))
                .filter(registration -> !(registration.getProvider() instanceof Wrapper))
                .toList();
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
        return own(provider, type).stream().filter(ServiceListener::isWrapped)
                .map(RegisteredServiceProvider::getProvider).findFirst().orElse(null);
    }

    /**
     * Returns the permissions of a plugin, or those with the highest priority if the plugin has none.
     */
    private <T> @Nullable T permissions(final Plugin provider, final Class<T> type) {
        final var own = provided(provider, type);
        return own != null ? own : getServicesManager().load(type);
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
