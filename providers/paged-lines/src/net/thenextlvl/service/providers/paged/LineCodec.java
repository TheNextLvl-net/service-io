package net.thenextlvl.service.providers.paged;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.thenextlvl.service.hologram.HologramStyle;
import net.thenextlvl.service.hologram.line.BlockLine;
import net.thenextlvl.service.hologram.line.EntityLine;
import net.thenextlvl.service.hologram.line.HologramLine;
import net.thenextlvl.service.hologram.line.ItemLine;
import net.thenextlvl.service.hologram.line.LineSettings;
import net.thenextlvl.service.hologram.line.PagedLine;
import net.thenextlvl.service.hologram.line.TextLine;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.entity.Display.Billboard;
import org.bukkit.entity.Display.Brightness;
import org.bukkit.entity.TextDisplay.TextAlignment;
import org.bukkit.inventory.ItemStack;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.StreamSupport;

/**
 * Translates between lines and JSON.
 */
@NullMarked
final class LineCodec {
    private LineCodec() {
    }

    static JsonArray writePages(final List<List<HologramLine>> pages) {
        return array(pages, page -> array(page, LineCodec::write));
    }

    static List<List<HologramLine>> readPages(final JsonElement json) {
        return list(json, page -> list(page, LineCodec::read));
    }

    private static <T> JsonArray array(final List<T> values, final Function<T, JsonElement> writer) {
        final var array = new JsonArray();
        values.stream().map(writer).forEach(array::add);
        return array;
    }

    private static <T> List<T> list(final JsonElement json, final Function<JsonElement, T> reader) {
        return StreamSupport.stream(json.getAsJsonArray().spliterator(), false).map(reader).toList();
    }

    private static JsonElement write(final HologramLine line) {
        final var json = new JsonObject();
        switch (line) {
            case final TextLine text -> json.add("text", GsonComponentSerializer.gson().serializeToTree(text.text()));
            case final ItemLine item ->
                    json.addProperty("item", Base64.getEncoder().encodeToString(item.item().serializeAsBytes()));
            case final BlockLine block -> json.addProperty("block", block.block().getAsString());
            case final EntityLine entity -> json.addProperty("entity", entity.type().key().asString());
            case final PagedLine paged -> {
                json.add("pages", array(paged.pages(), LineCodec::write));
                json.addProperty("interval", paged.interval().toMillis());
            }
        }
        final var settings = line.settings();
        if (!settings.offset().equals(LineSettings.DEFAULT.offset())) json.add("offset", write(settings.offset()));
        if (settings.style() != null) json.add("style", write(settings.style()));
        if (settings.viewPermission() != null) json.addProperty("viewPermission", settings.viewPermission());
        return json;
    }

    private static HologramLine read(final JsonElement element) {
        final var json = element.getAsJsonObject();
        final HologramLine line;
        if (json.has("text"))
            line = HologramLine.text(GsonComponentSerializer.gson().deserializeFromTree(json.get("text")));
        else if (json.has("item"))
            line = HologramLine.item(ItemStack.deserializeBytes(Base64.getDecoder().decode(json.get("item").getAsString())));
        else if (json.has("block")) line = HologramLine.block(Bukkit.createBlockData(json.get("block").getAsString()));
        else if (json.has("entity")) line = HologramLine.entity(Registry.ENTITY_TYPE.getOrThrow(
                Objects.requireNonNull(NamespacedKey.fromString(json.get("entity").getAsString()))));
        else
            line = new PagedLine(list(json.get("pages"), LineCodec::read), Duration.ofMillis(json.get("interval").getAsLong()));
        return line.withSettings(new LineSettings(
                json.has("offset") ? readVector(json.get("offset")) : LineSettings.DEFAULT.offset(),
                json.has("style") ? readStyle(json.getAsJsonObject("style")) : null,
                json.has("viewPermission") ? json.get("viewPermission").getAsString() : null
        ));
    }

    private static JsonArray write(final Vector3fc vector) {
        return array(List.of(vector.x(), vector.y(), vector.z()), JsonPrimitive::new);
    }

    private static Vector3f readVector(final JsonElement json) {
        final var array = json.getAsJsonArray();
        return new Vector3f(array.get(0).getAsFloat(), array.get(1).getAsFloat(), array.get(2).getAsFloat());
    }

    private static JsonObject write(final HologramStyle style) {
        final var json = new JsonObject();
        json.addProperty("billboard", style.billboard().name());
        json.add("scale", write(style.scale()));
        final var brightness = style.brightness();
        if (brightness != null) {
            json.addProperty("blockLight", brightness.getBlockLight());
            json.addProperty("skyLight", brightness.getSkyLight());
        }
        json.addProperty("background", style.background() != null ? style.background().asARGB() : null);
        json.addProperty("shadowed", style.shadowed());
        json.addProperty("seeThrough", style.seeThrough());
        json.addProperty("alignment", style.alignment().name());
        json.addProperty("textOpacity", style.textOpacity());
        json.addProperty("glowColor", style.glowColor() != null ? style.glowColor().asARGB() : null);
        json.addProperty("viewDistance", style.viewDistance());
        json.addProperty("lineWidth", style.lineWidth());
        json.addProperty("shadowRadius", style.shadowRadius());
        json.addProperty("shadowStrength", style.shadowStrength());
        return json;
    }

    private static HologramStyle readStyle(final JsonObject json) {
        return new HologramStyle(
                Billboard.valueOf(json.get("billboard").getAsString()), readVector(json.get("scale")),
                json.has("blockLight") ? new Brightness(json.get("blockLight").getAsInt(), json.get("skyLight").getAsInt()) : null,
                color(json, "background"), json.get("shadowed").getAsBoolean(), json.get("seeThrough").getAsBoolean(),
                TextAlignment.valueOf(json.get("alignment").getAsString()), json.get("textOpacity").getAsInt(),
                color(json, "glowColor"), integer(json, "viewDistance"), integer(json, "lineWidth"),
                json.get("shadowRadius").getAsFloat(), json.get("shadowStrength").getAsFloat()
        );
    }

    private static @Nullable Integer integer(final JsonObject json, final String name) {
        return json.has(name) && !json.get(name).isJsonNull() ? json.get(name).getAsInt() : null;
    }

    private static @Nullable Color color(final JsonObject json, final String name) {
        final var value = integer(json, name);
        return value != null ? Color.fromARGB(value) : null;
    }
}
