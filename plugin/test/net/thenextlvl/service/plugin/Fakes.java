package net.thenextlvl.service.plugin;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.logger.slf4j.ComponentLogger;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.ServicesManager;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Stand-ins for the parts of a server that tests need.
 */
public final class Fakes {
    /**
     * Keeps the worlds, since a location forgets its world once nothing else refers to it.
     */
    // jpm-ignore lint/suspicious/MismatchedCollectionQueryUpdate: it only keeps the worlds from being garbage collected
    private static final List<World> WORLDS = new CopyOnWriteArrayList<>();

    private Fakes() {
    }

    public static Plugin plugin(final String name, final Server server) {
        return fake(Plugin.class, name, Map.of("getServer", arguments -> server,
                "getComponentLogger", arguments -> ComponentLogger.logger(name)));
    }

    public static World world(final String name) {
        final var world = fake(World.class, name, Map.of("key", arguments -> Key.key(name)));
        WORLDS.add(world);
        return world;
    }

    public static OfflinePlayer player(final String name) {
        final var uuid = UUID.randomUUID();
        return fake(OfflinePlayer.class, name, Map.of("getUniqueId", arguments -> uuid,
                "getPlayer", arguments -> null, "isOnline", arguments -> false));
    }

    public static Server server(final List<World> worlds, final OfflinePlayer... players) {
        final var services = services();
        return fake(Server.class, "server", Map.of(
                "isPrimaryThread", arguments -> true,
                "getWorlds", arguments -> worlds,
                "getWorld", arguments -> worlds.stream()
                        // jpm-ignore lint/suspicious/ObsoleteApiUsage: see docs/adr/0001-legacy-world-identification.md
                        .filter(world -> world.getName().equals(arguments[0]))
                        .findFirst()
                        .orElse(null),
                "getOfflinePlayers", arguments -> players,
                "getOfflinePlayer", arguments -> Stream.of(players)
                        .filter(player -> player.getUniqueId().equals(arguments[0]))
                        .findFirst()
                        .orElseThrow(),
                "getOfflinePlayerIfCached", arguments -> Stream.of(players)
                        .filter(player -> arguments[0].equals(player.getName()))
                        .findFirst()
                        .orElse(null),
                "getPluginManager", arguments -> fake(
                        PluginManager.class, "plugins", Map.of("registerEvents", ignored -> null)
                ),
                "getServicesManager", arguments -> services
        ));
    }

    /**
     * Sets the server that {@link Bukkit} returns. {@link Bukkit#setServer(Server)} works only once and needs a real server.
     */
    public static void setServer(final @Nullable Server server) throws ReflectiveOperationException {
        final var field = Bukkit.class.getDeclaredField("server");
        field.setAccessible(true);
        field.set(null, server);
    }

    /**
     * Makes a services manager that calls no events.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static ServicesManager services() {
        final var services = new LinkedHashMap<Class<?>, List<RegisteredServiceProvider<?>>>();
        final Function<Object, List<RegisteredServiceProvider<?>>> find = type -> services.getOrDefault(
                type, List.of()
        );
        return fake(ServicesManager.class, "services", Map.of(
                "register", arguments -> {
                    final var registered = services.computeIfAbsent(
                            (Class<?>) arguments[0], ignored -> new ArrayList<>()
                    );
                    registered.add(new RegisteredServiceProvider((Class) arguments[0], arguments[1],
                            (ServicePriority) arguments[3], (Plugin) arguments[2]));
                    registered.sort(Comparator.comparing(
                                    (RegisteredServiceProvider<?> provider) -> provider.getPriority()
                            )
                            .reversed());
                    return null;
                },
                "unregister", arguments -> {
                    if (arguments.length == 1) services.values().forEach(registered ->
                            registered.removeIf(registration -> registration.getProvider() == arguments[0]));
                    else
                        services.get((Class<?>) arguments[0])
                                .removeIf(registered -> registered.getProvider() == arguments[1]);
                    return null;
                },
                "getKnownServices", arguments -> List.copyOf(services.keySet()),
                "getRegistrations", arguments -> List.copyOf(find.apply(arguments[0])),
                "load", arguments -> find.apply(arguments[0]).stream()
                        .findFirst()
                        .map(RegisteredServiceProvider::getProvider)
                        .orElse(null)
        ));
    }

    /**
     * Makes an object that answers the given methods, by their name, and default methods.
     */
    public static <T> T fake(final Class<T> type, final String name, final Map<String, Function<Object[], ?>> methods) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, arguments) -> {
                    final var answer = methods.get(method.getName());
                    if (answer != null) return answer.apply(arguments);
                    return switch (method.getName()) {
                        case "getName", "toString" -> name;
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> proxy == arguments[0];
                        default -> {
                            if (method.isDefault()) yield InvocationHandler.invokeDefault(proxy, method, arguments);
                            throw new UnsupportedOperationException(method.getName());
                        }
                    };
                }));
    }
}
