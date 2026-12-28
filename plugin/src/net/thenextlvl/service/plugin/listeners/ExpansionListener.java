package net.thenextlvl.service.plugin.listeners;

import net.thenextlvl.service.placeholder.Expansion;
import net.thenextlvl.service.placeholder.PlaceholderController;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServiceRegisterEvent;
import org.bukkit.event.server.ServiceUnregisterEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.List;

/**
 * Offers every expansion in every placeholder plugin, no matter which of them is registered first.
 */
public final class ExpansionListener implements Listener {
    private final Plugin plugin;

    public ExpansionListener(final Plugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onServiceRegister(final ServiceRegisterEvent event) {
        final var provider = event.getProvider().getProvider();
        if (provider instanceof final Expansion expansion)
            providers(PlaceholderController.class).forEach(controller -> register(controller, expansion));
        if (provider instanceof final PlaceholderController controller)
            providers(Expansion.class).forEach(expansion -> register(controller, expansion));
    }

    @EventHandler
    public void onServiceUnregister(final ServiceUnregisterEvent event) {
        final var provider = event.getProvider().getProvider();
        if (provider instanceof final Expansion expansion)
            providers(PlaceholderController.class).forEach(controller -> unregister(controller, expansion));
        if (provider instanceof final PlaceholderController controller)
            providers(Expansion.class).forEach(expansion -> unregister(controller, expansion));
    }

    private void register(final PlaceholderController controller, final Expansion expansion) {
        try {
            if (!controller.register(expansion)) plugin.getComponentLogger().warn(
                    "{} did not accept the placeholders of {}, the name '{}' might be taken",
                    controller.getName(), expansion.getPlugin().getName(), expansion.getName());
        } catch (final Exception | LinkageError e) {
            plugin.getComponentLogger().error("Failed to register the placeholders of {} in {}",
                    expansion.getPlugin().getName(), controller.getName(), e);
        }
    }

    private void unregister(final PlaceholderController controller, final Expansion expansion) {
        try {
            controller.unregister(expansion);
        } catch (final Exception | LinkageError e) {
            plugin.getComponentLogger().error("Failed to remove the placeholders of {} from {}",
                    expansion.getPlugin().getName(), controller.getName(), e);
        }
    }

    private <T> List<T> providers(final Class<T> type) {
        return plugin.getServer().getServicesManager().getRegistrations(type).stream()
                .map(RegisteredServiceProvider::getProvider).toList();
    }
}
