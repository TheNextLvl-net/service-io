package net.thenextlvl.service;

import net.thenextlvl.service.chat.ChatController;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.permission.PermissionController;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.TYPE;

/**
 * Annotating a service class with {@code DoNotWrap} indicates that no wrapper will be created for it.
 * <p>
 * This can be applied to any {@link PermissionController}, {@link EconomyController}, {@link ChatController},
 * {@link net.milkbowl.vault.economy.Economy}, {@link net.milkbowl.vault.chat.Chat}, or {@link net.milkbowl.vault.permission.Permission} class.
 *
 * @since 2.5.0
 */
@Target({TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface DoNotWrap {
}
