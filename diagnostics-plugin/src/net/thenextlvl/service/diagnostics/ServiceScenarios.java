package net.thenextlvl.service.diagnostics;

import net.thenextlvl.diagnostics.Diagnostics;
import net.thenextlvl.diagnostics.Scenario;
import net.thenextlvl.service.blocklog.BlockLogController;
import net.thenextlvl.service.character.CharacterController;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.bank.BankController;
import net.thenextlvl.service.hologram.HologramController;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.placeholder.PlaceholderController;
import net.thenextlvl.service.protection.ProtectionController;
import org.bukkit.World;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Registers the built-in scenarios of each provider with {@link Diagnostics} while the provider is registered. The
 * scenarios of a provider share the subject {@code "<service>: <provider name>"}, such as {@code "economy: Vault"}.
 */
public final class ServiceScenarios {
    private final Map<Object, String> subjects = new IdentityHashMap<>();
    private final Diagnostics diagnostics;
    private final Players players;
    private final Supplier<? extends List<World>> worlds;

    /**
     * Creates the registry.
     *
     * @param diagnostics where to register the scenarios
     * @param players     the player that player-dependent scenarios run against
     * @param worlds      looks up the loaded worlds
     */
    public ServiceScenarios(
            final Diagnostics diagnostics, final Players players, final Supplier<? extends List<World>> worlds
    ) {
        this.diagnostics = Objects.requireNonNull(diagnostics, "diagnostics");
        this.players = Objects.requireNonNull(players, "players");
        this.worlds = Objects.requireNonNull(worlds, "worlds");
    }

    /**
     * Returns the name of the service a provider offers, such as {@code "economy"}.
     *
     * @param provider the provider
     * @return the name of its service, or empty if there are no built-in scenarios for it
     */
    @Contract(pure = true)
    public static Optional<String> service(final Object provider) {
        return switch (provider) {
            case final BankController ignored -> Optional.of("bank");
            case final BlockLogController ignored -> Optional.of("block-log");
            case final EconomyController ignored -> Optional.of("economy");
            case final PlaceholderController ignored -> Optional.of("placeholder");
            case final ProtectionController ignored -> Optional.of("protection");
            case final PermissionController ignored -> Optional.of("permission");
            case final CharacterController ignored -> Optional.of("character");
            case final HologramController ignored -> Optional.of("hologram");
            default -> Optional.empty();
        };
    }

    /**
     * Creates the built-in scenarios of a provider.
     *
     * @param subject  the subject of the scenarios
     * @param provider the provider
     * @param players  the player that player-dependent scenarios run against
     * @param worlds   looks up the loaded worlds
     * @return the scenarios, or none if there are no built-in scenarios for the provider
     */
    public static List<Scenario> scenarios(
            final String subject, final Object provider, final Players players,
            final Supplier<? extends List<World>> worlds
    ) {
        return switch (provider) {
            case final BankController controller -> BankScenarios.create(subject, controller, players);
            case final EconomyController controller -> EconomyScenarios.create(subject, controller, players);
            case final PermissionController controller -> PermissionScenarios.create(subject, controller, players);
            case final BlockLogController controller -> BlockLogScenarios.create(subject, controller, worlds);
            case final PlaceholderController controller -> PlaceholderScenarios.create(subject, controller, players);
            case final ProtectionController controller ->
                    ProtectionScenarios.create(subject, controller, players, worlds);
            case final CharacterController controller ->
                    CharacterScenarios.create(subject, controller, players, worlds);
            case final HologramController controller -> HologramScenarios.create(subject, controller, players, worlds);
            default -> List.of();
        };
    }

    /**
     * Registers the scenarios of a provider. A provider whose subject is taken by another provider of the same name
     * gets a numbered subject, such as {@code "economy: Vault #2"}.
     *
     * @param provider the provider
     * @param name     the provider's name
     * @return the subject, or empty if there are no built-in scenarios for the provider or it is registered already
     */
    public synchronized Optional<String> register(final Object provider, final String name) {
        if (subjects.containsKey(provider)) return Optional.empty();
        return service(provider).map(service -> {
            final var subject = unusedSubject(service + ": " + name);
            subjects.put(provider, subject);
            scenarios(subject, provider, players, worlds).forEach(diagnostics::register);
            return subject;
        });
    }

    /**
     * Unregisters the scenarios of a provider.
     *
     * @param provider the provider
     * @return the subject the scenarios had, or empty if none were registered
     */
    public synchronized Optional<String> unregister(final Object provider) {
        final @Nullable String subject = subjects.remove(provider);
        if (subject != null) diagnostics.unregisterSubject(subject);
        return Optional.ofNullable(subject);
    }

    /**
     * Returns the subject of a provider's scenarios.
     *
     * @param provider the provider
     * @return the subject, or empty if no scenarios of the provider are registered
     */
    public synchronized Optional<String> subject(final Object provider) {
        return Optional.ofNullable(subjects.get(provider));
    }

    private String unusedSubject(final String subject) {
        final var taken = Set.copyOf(subjects.values());
        if (!taken.contains(subject)) return subject;
        var number = 2;
        while (taken.contains(subject + " #" + number)) number++;
        return subject + " #" + number;
    }
}
