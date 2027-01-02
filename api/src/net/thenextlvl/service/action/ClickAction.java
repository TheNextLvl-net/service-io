package net.thenextlvl.service.action;

import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;

/**
 * What a hologram or character does when a player clicks it, without the plugin that created it. Actions are values.
 * <p>
 * {@code {player}} in commands and messages is replaced with the name of the player.
 *
 * @see net.thenextlvl.service.hologram.feature.ClickActions
 * @see net.thenextlvl.service.character.feature.ClickActions
 * @since 3.0.0
 */
public sealed interface ClickAction {
    /**
     * Sends a message to the player.
     *
     * @param text the message
     * @since 3.0.0
     */
    record Message(Component text) implements ClickAction {
    }

    /**
     * Runs a command as the player.
     *
     * @param command the command, without a slash
     * @since 3.0.0
     */
    record PlayerCommand(String command) implements ClickAction {
    }

    /**
     * Runs a command as the console.
     *
     * @param command the command, without a slash
     * @since 3.0.0
     */
    record ConsoleCommand(String command) implements ClickAction {
    }

    /**
     * Sends the player to another server of the proxy.
     *
     * @param server the name of the server
     * @since 3.0.0
     */
    record Connect(String server) implements ClickAction {
    }

    /**
     * Teleports the player.
     *
     * @param location the target
     * @since 3.0.0
     */
    record Teleport(Location location) implements ClickAction {
        /**
         * Creates a teleport.
         *
         * @since 3.0.0
         */
        public Teleport {
            location = location.clone();
        }

        @Override
        public Location location() {
            return location.clone();
        }
    }

    /**
     * Plays a sound to the player. Some plugins do not keep the source.
     *
     * @param sound the sound
     * @since 3.0.0
     */
    record PlaySound(Sound sound) implements ClickAction {
    }

    /**
     * Shows the next page of the hologram. Some plugins continue with the first page after the last one.
     *
     * @since 3.0.0
     */
    record NextPage() implements ClickAction {
    }

    /**
     * Shows the previous page of the hologram. Some plugins continue with the last page before the first one.
     *
     * @since 3.0.0
     */
    record PreviousPage() implements ClickAction {
    }

    /**
     * Shows a certain page of the hologram.
     *
     * @param page the index of the page
     * @since 3.0.0
     */
    record ShowPage(int page) implements ClickAction {
    }
}
