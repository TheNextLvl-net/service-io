package net.thenextlvl.service.providers.fancynpcs;

import com.google.gson.JsonParser;
import de.oliver.fancynpcs.api.skins.SkinData;
import de.oliver.fancynpcs.api.skins.SkinData.SkinVariant;
import net.thenextlvl.service.character.Skin;
import org.jspecify.annotations.NullMarked;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Translates skins to those of FancyNpcs, which only saves where it has got a skin from, and not its textures.
 */
@NullMarked
final class FancySkins {
    private FancySkins() {
    }

    /**
     * Uses the address of the textures as their source, so that FancyNpcs finds them again after a restart.
     */
    static SkinData write(final Skin skin) {
        final var json = new String(Base64.getDecoder().decode(skin.value()), StandardCharsets.UTF_8);
        final var texture = JsonParser.parseString(json)
                .getAsJsonObject()
                .getAsJsonObject("textures")
                .getAsJsonObject("SKIN");
        final var slim = texture.has("metadata") && texture.getAsJsonObject("metadata").has("model");
        return new SkinData(texture.get("url").getAsString(), slim ? SkinVariant.SLIM : SkinVariant.AUTO, skin.value(),
                skin.signature());
    }
}
