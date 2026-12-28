package net.thenextlvl.service;

import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;
import org.jetbrains.annotations.Contract;

/**
 * A service offered by a plugin.
 * <p>
 * Providers make their implementation available with {@link Services#install(Controller, ServicePriority)}, consumers
 * find it with {@link Services#find(Class)}.
 *
 * @since 2.2.1
 */
public interface Controller extends FeatureHolder, NativeAccess {
    /**
     * Retrieves the plugin associated with the controller.
     *
     * @return the plugin instance linked to the controller.
     * @since 2.2.1
     */
    @Contract(pure = true)
    Plugin getPlugin();

    /**
     * Retrieves the name associated with the controller.
     *
     * @return the name of the controller.
     * @since 2.2.1
     */
    @Contract(pure = true)
    String getName();
}
