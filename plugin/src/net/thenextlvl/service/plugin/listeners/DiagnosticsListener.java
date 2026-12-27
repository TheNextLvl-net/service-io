package net.thenextlvl.service.plugin.listeners;

import net.thenextlvl.service.plugin.diagnostics.PluginDiagnostics;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.ServiceRegisterEvent;
import org.bukkit.event.server.ServiceUnregisterEvent;
import org.jspecify.annotations.NullMarked;

/**
 * Keeps the diagnostics up to date with the registered providers.
 */
@NullMarked
public final class DiagnosticsListener implements Listener {
    private final PluginDiagnostics diagnostics;

    public DiagnosticsListener(final PluginDiagnostics diagnostics) {
        this.diagnostics = diagnostics;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onServiceRegister(final ServiceRegisterEvent event) {
        diagnostics.providerRegistered(event.getProvider().getProvider());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onServiceUnregister(final ServiceUnregisterEvent event) {
        diagnostics.providerUnregistered(event.getProvider().getProvider());
    }
}
