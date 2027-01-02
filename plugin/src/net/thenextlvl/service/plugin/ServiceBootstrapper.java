package net.thenextlvl.service.plugin;

import dev.faststats.ErrorTracker;
import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import io.papermc.paper.plugin.bootstrap.PluginProviderContext;
import io.papermc.paper.plugin.configuration.PluginMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

public final class ServiceBootstrapper implements PluginBootstrap {
    public static final ErrorTracker ERROR_TRACKER = ErrorTracker.contextAware();
    public static final String ISSUES =
            "https://github.com/TheNextLvl-net/service-io/issues/new?template=bug_report.yml";
    public static final @Nullable String COMPATIBILITY_MODE = System.getenv("COMPATIBILITY_MODE");
    private static final Pattern SEMVER_PATTERN = Pattern.compile("^\\d+\\.\\d+\\.\\d+$");

    private @Nullable Identity own;
    private @Nullable Identity vault;

    /**
     * {@inheritDoc}
     * <p>
     * Compatibility mode has to change the name of the plugin here. Paper resolves the dependencies by name right
     * afterwards, and a plugin that is renamed later cannot see the classes of the plugins it depends on.
     */
    @Override
    public void bootstrap(final BootstrapContext context) {
        resolveCompatibilityVersion(context).ifPresent(version -> enableCompatibilityMode(context, version));
    }

    /**
     * {@inheritDoc}
     * <p>
     * The plugin is created under its own name and version, because that is when the data folder, the version checker and
     * the metrics read them.
     */
    @Override
    public JavaPlugin createPlugin(final PluginProviderContext context) {
        if (own == null || vault == null) return PluginBootstrap.super.createPlugin(context);
        final var meta = context.getConfiguration();
        try {
            own.apply(meta);
            return PluginBootstrap.super.createPlugin(context);
        } catch (final ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to restore the name of the plugin", e);
        } finally {
            rename(context, vault);
        }
    }

    private Optional<String> resolveCompatibilityVersion(final PluginProviderContext context) {
        if (COMPATIBILITY_MODE == null) return Optional.empty();

        final var value = COMPATIBILITY_MODE.trim().toLowerCase(Locale.ROOT);
        switch (value) {
            case "", "false" -> {
                return Optional.empty();
            }
            case "1" -> {
                return Optional.of("1.7.3");
            }
            case "2", "true" -> {
                return Optional.of("2.19.0");
            }
        }
        if (SEMVER_PATTERN.matcher(value).matches()) return Optional.of(value);

        context.getLogger().warn(
                "Ignoring COMPATIBILITY_MODE value '{}': expected false, 1, 2, true, or a version like 2.19.0",
                value
        );
        return Optional.empty();
    }

    private void enableCompatibilityMode(final PluginProviderContext context, final String version) {
        final var meta = context.getConfiguration();
        final var providedPlugins = new ArrayList<>(meta.getProvidedPlugins());
        providedPlugins.remove("Vault");
        providedPlugins.add(meta.getName());

        final var original = new Identity(meta.getName(), meta.getProvidedPlugins(), meta.getVersion());
        final var renamed = new Identity("Vault", List.copyOf(providedPlugins), version);
        if (!rename(context, renamed)) return;
        own = original;
        vault = renamed;
        context.getLogger()
                .warn("Enabled compatibility mode with version {}, only use this if you really need to!", version);
    }

    private static boolean rename(final PluginProviderContext context, final Identity identity) {
        try {
            identity.apply(context.getConfiguration());
            return true;
        } catch (final ReflectiveOperationException e) {
            context.getLogger().warn("Failed to initialize compatibility mode", e);
            context.getLogger().warn("Please look for similar issues or report this on GitHub: {}", ISSUES);
            ERROR_TRACKER.trackError(e);
            return false;
        }
    }

    /**
     * What the server knows a plugin by.
     */
    private record Identity(String name, List<String> provides, String version) {
        private void apply(final PluginMeta meta) throws ReflectiveOperationException {
            final var nameField = field(meta, "name");
            final var providesField = field(meta, "provides");
            final var versionField = field(meta, "version");
            nameField.set(meta, name);
            providesField.set(meta, provides);
            versionField.set(meta, version);
        }

        private static Field field(final PluginMeta meta, final String name) throws NoSuchFieldException {
            final var field = meta.getClass().getDeclaredField(name);
            field.trySetAccessible();
            return field;
        }
    }
}
