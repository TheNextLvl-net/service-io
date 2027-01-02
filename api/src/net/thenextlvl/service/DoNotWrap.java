package net.thenextlvl.service;

import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.permission.PermissionController;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.TYPE;

/**
 * Keeps a service off the APIs that its plugin does not use itself.
 * <p>
 * This is rarely needed. ServiceIO never creates a wrapper for an API that the plugin already provides itself, so a plugin
 * with a controller and its own Vault hook does not have to annotate anything. Use it for a controller that should not be
 * available through Vault and VaultUnlocked at all.
 * <p>
 * A Vault hook of the plugin that is not annotated is still available through VaultUnlocked. The controller answers there
 * even if it is annotated, because it can do more than the hook, such as several currencies.
 * <p>
 * This can be applied to any {@link PermissionController}, {@link EconomyController},
 * {@code net.milkbowl.vault.economy.Economy}, {@code net.milkbowl.vault.chat.Chat}, or {@code net.milkbowl.vault.permission.Permission} class.
 *
 * @since 2.5.0
 */
@Target({TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface DoNotWrap {
}
