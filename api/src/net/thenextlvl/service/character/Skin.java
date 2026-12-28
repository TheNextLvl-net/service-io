package net.thenextlvl.service.character;

import com.destroystokyo.paper.profile.PlayerProfile;
import org.jetbrains.annotations.Contract;

import java.util.Optional;

/**
 * The skin of a player.
 *
 * @param value     the encoded textures
 * @param signature the signature of the textures, without which players do not see them
 * @see net.thenextlvl.service.character.feature.Skinnable
 * @since 3.0.0
 */
public record Skin(String value, String signature) {
    /**
     * Returns the skin of a profile. The profile of an online player has one; complete others before.
     * <pre>{@code
     * Skin.of(player.getPlayerProfile()).ifPresent(skin -> skinnable.setSkin(skin).fork());
     * }</pre>
     *
     * @param profile the profile
     * @return the skin, or empty if the profile has none that is signed
     * @since 3.0.0
     */
    @Contract(pure = true)
    public static Optional<Skin> of(final PlayerProfile profile) {
        return profile.getProperties().stream().filter(property -> property.getName().equals("textures")).findFirst()
                .flatMap(property -> Optional.ofNullable(property.getSignature())
                        .map(signature -> new Skin(property.getValue(), signature)));
    }
}
