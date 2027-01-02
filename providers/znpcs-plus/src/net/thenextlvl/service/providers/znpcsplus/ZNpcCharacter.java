package net.thenextlvl.service.providers.znpcsplus;

import dev.nonswag.effect.Effect;
import lol.pyr.znpcsplus.api.NpcApiProvider;
import lol.pyr.znpcsplus.api.entity.EntityProperty;
import lol.pyr.znpcsplus.api.npc.NpcEntry;
import lol.pyr.znpcsplus.api.skin.SkinDescriptor;
import lol.pyr.znpcsplus.util.LookType;
import lol.pyr.znpcsplus.util.NamedColor;
import lol.pyr.znpcsplus.util.NpcLocation;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.character.Character;
import net.thenextlvl.service.character.Skin;
import net.thenextlvl.service.character.feature.Equipment;
import net.thenextlvl.service.character.feature.Glowing;
import net.thenextlvl.service.character.feature.LookAtPlayers;
import net.thenextlvl.service.character.feature.Scale;
import net.thenextlvl.service.character.feature.Skinnable;
import net.thenextlvl.service.character.feature.ViewDistance;
import net.thenextlvl.service.feature.Persistence;
import net.thenextlvl.service.feature.ViewPermission;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * An NPC of ZNPCsPlus, which has no entity on the server. ZNPCsPlus shows it to players by itself, several times a
 * second. Most of it are properties, and which of them it has depends on its type.
 */
@NullMarked
record ZNpcCharacter(NpcEntry entry)
        implements Character, Persistence, ViewPermission, ViewDistance, Skinnable,
        Equipment, Glowing, LookAtPlayers, Scale {
    private static final String ITEM = "item:";
    /**
     * The name ZNPCsPlus gave the property, including the typo.
     */
    private static final String PERMISSION = "premission_required_perm";
    private static final LegacyComponentSerializer TEXT = LegacyComponentSerializer.builder()
            .character('&')
            .hexCharacter('#')
            .hexColors()
            .build();
    private static final Map<Class<? extends Feature>, String> PROPERTIES = Map.of(
            Equipment.class, "hand", Glowing.class, "glow", LookAtPlayers.class, "look", Scale.class, "attribute_scale"
    );

    @Override
    public <T extends Feature> Optional<T> getFeature(final Class<T> type) {
        if (type == Skinnable.class && getType() != EntityType.PLAYER) return Optional.empty();
        final var property = PROPERTIES.get(type);
        final var supported = property == null
                || entry.getNpc().getType().getAllowedProperties().stream()
                        .anyMatch(allowed -> allowed.getName().equals(property));
        return supported ? Character.super.getFeature(type) : Optional.empty();
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Stream.of(entry, entry.getNpc()).filter(type::isInstance).map(type::cast).findFirst();
    }

    @Override
    public String getId() {
        return entry.getId();
    }

    @Override
    public EntityType getType() {
        return Objects.requireNonNullElse(EntityType.fromName(entry.getNpc().getType().getName()), EntityType.UNKNOWN);
    }

    /**
     * {@inheritDoc}
     * <p>
     * ZNPCsPlus shows a hologram above the NPC instead of a name. This is its text, without items.
     */
    @Override
    public Component getDisplayName() {
        final var hologram = entry.getNpc().getHologram();
        final var lines = IntStream.range(0, hologram.lineCount())
                .mapToObj(hologram::getLine)
                .filter(line -> !line.startsWith(ITEM))
                .toList();
        return lines.isEmpty() ? Component.empty() : TEXT.deserialize(String.join("\n", lines));
    }

    @Override
    public Effect<Boolean> setDisplayName(final Component name) {
        return change(() -> {
            final var before = getDisplayName();
            if (TEXT.serialize(name).equals(TEXT.serialize(before))) return false;
            final var hologram = entry.getNpc().getHologram();
            for (var index = hologram.lineCount() - 1; index >= 0; index--)
                if (!hologram.getLine(index).startsWith(ITEM)) hologram.removeLine(index);
            if (!name.equals(Component.empty()))
                for (final var line : List.of(TEXT.serialize(name).split("\n")).reversed())
                    hologram.insertLine(0, MiniMessage.miniMessage().serialize(TEXT.deserialize(line)));
            return true;
        });
    }

    @Override
    public Location getLocation() {
        return entry.getNpc().getLocation().toBukkitLocation(entry.getNpc().getWorld());
    }

    @Override
    public Effect<Boolean> teleport(final Location location) {
        final var target = location.clone();
        return change(() -> {
            if (target.equals(getLocation())) return false;
            if (!target.getWorld().equals(entry.getNpc().getWorld())) entry.getNpc().setWorld(target.getWorld());
            entry.getNpc().setLocation(new NpcLocation(target));
            return true;
        });
    }

    @Override
    public boolean isSpawned() {
        return entry.getNpc().isEnabled() && entry.isProcessed();
    }

    @Override
    public Effect<Boolean> setSpawned(final boolean spawned) {
        return change(() -> {
            if (spawned == isSpawned()) return false;
            entry.getNpc().setEnabled(spawned);
            if (spawned) entry.setProcessed(true);
            return true;
        });
    }

    @Override
    public boolean canSee(final Player player) {
        return getViewPermission().map(player::hasPermission).orElse(true);
    }

    @Override
    public boolean isPersistent() {
        return entry.isSave();
    }

    /**
     * {@inheritDoc}
     * <p>
     * ZNPCsPlus only removes a saved NPC from disk when it is deleted, so it is registered again afterwards.
     */
    @Override
    public Effect<Boolean> setPersistent(final boolean persistent) {
        return change(() -> {
            if (persistent == isPersistent()) return false;
            final var registry = NpcApiProvider.get().getNpcRegistry();
            if (!persistent) registry.delete(entry.getId());
            entry.setSave(persistent);
            if (!persistent) registry.register(entry);
            return true;
        });
    }

    @Override
    public Optional<String> getViewPermission() {
        final var npc = entry.getNpc();
        if (!npc.getProperty(property("permission_required", Boolean.class))) return Optional.empty();
        return Optional.ofNullable(npc.getProperty(property(PERMISSION, String.class)))
                .or(() -> Optional.of("znpcsplus.npc." + getId()));
    }

    @Override
    public Effect<Boolean> setViewPermission(@Nullable final String permission) {
        return change(() -> {
            if (Objects.equals(permission, getViewPermission().orElse(null))) return false;
            entry.getNpc().setProperty(property(PERMISSION, String.class), permission);
            entry.getNpc().setProperty(property("permission_required", Boolean.class), permission != null);
            return true;
        });
    }

    @Override
    public Optional<Integer> getViewDistance() {
        final var property = property("view_distance", Integer.class);
        return entry.getNpc().hasProperty(property)
                ? Optional.of(entry.getNpc().getProperty(property))
                : Optional.empty();
    }

    @Override
    public Effect<Boolean> setViewDistance(@Nullable final Integer distance) {
        return change(() -> {
            final var before = getViewDistance();
            entry.getNpc().setProperty(property("view_distance", Integer.class), distance);
            return !before.equals(getViewDistance());
        });
    }

    /**
     * {@inheritDoc}
     * <p>
     * Skins ZNPCsPlus loads for each player who sees the NPC are left out.
     */
    @Override
    public Optional<Skin> getSkin() {
        final var skins = NpcApiProvider.get().getSkinDescriptorFactory();
        return Optional.ofNullable(entry.getNpc().getProperty(property("skin", SkinDescriptor.class)))
                .filter(skin -> skin.getClass() == skins.createStaticDescriptor("", "").getClass())
                .map(skin -> skin.fetchInstant(null)).filter(skin -> skin.getSignature() != null)
                .map(skin -> new Skin(skin.getTexture(), skin.getSignature()));
    }

    @Override
    public Effect<Boolean> setSkin(@Nullable final Skin skin) {
        return change(() -> {
            if (Objects.equals(skin, getSkin().orElse(null))) return false;
            entry.getNpc().setProperty(property("skin", SkinDescriptor.class), skin == null ? null
                    : NpcApiProvider.get().getSkinDescriptorFactory()
                            .createStaticDescriptor(skin.value(), skin.signature()));
            respawn();
            return true;
        });
    }

    @Override
    public ItemStack getItem(final EquipmentSlot slot) {
        return slot(slot)
                .filter(entry.getNpc()::hasProperty)
                .map(entry.getNpc()::getItemProperty)
                .orElseGet(ItemStack::empty);
    }

    @Override
    public Effect<Boolean> setItem(final EquipmentSlot slot, @Nullable final ItemStack item) {
        final var copy = item != null ? item.clone() : ItemStack.empty();
        return change(() -> {
            final var property = slot(slot)
                    .orElseThrow(() -> new UnsupportedOperationException("ZNPCsPlus has no slot " + slot));
            if (copy.equals(getItem(slot))) return false;
            if (copy.isEmpty()) {
                entry.getNpc().setProperty(property, null);
                respawn();
            } else entry.getNpc().setItemProperty(property, copy);
            return true;
        });
    }

    private Optional<EntityProperty<?>> slot(final EquipmentSlot slot) {
        return Optional.ofNullable(switch (slot) {
            case HAND -> "hand";
            case OFF_HAND -> "offhand";
            case HEAD -> "helmet";
            case CHEST -> "chestplate";
            case LEGS -> "leggings";
            case FEET -> "boots";
            default -> null;
        }).map(NpcApiProvider.get().getPropertyRegistry()::getByName);
    }

    @Override
    public Optional<NamedTextColor> getGlowColor() {
        return Optional.ofNullable(entry.getNpc().getProperty(property("glow", NamedColor.class)))
                .map(color -> NamedTextColor.NAMES.value(color.name().toLowerCase(Locale.ROOT)));
    }

    @Override
    public Effect<Boolean> setGlowColor(@Nullable final NamedTextColor color) {
        return change(() -> {
            if (Objects.equals(color, getGlowColor().orElse(null))) return false;
            entry.getNpc().setProperty(property("glow", NamedColor.class),
                    color != null ? NamedColor.valueOf(color.toString().toUpperCase(Locale.ROOT)) : null);
            return true;
        });
    }

    @Override
    public double getLookRange() {
        if (entry.getNpc().getProperty(property("look", LookType.class)) == LookType.FIXED) return 0;
        return entry.getNpc().getProperty(property("look_distance", Double.class));
    }

    @Override
    public Effect<Boolean> setLookRange(final double range) {
        return change(() -> {
            final var before = getLookRange();
            if (range == before) return false;
            if (range > 0) entry.getNpc().setProperty(property("look_distance", Double.class), range);
            if (range <= 0 || before == 0)
                entry.getNpc().setProperty(
                        property("look", LookType.class), range > 0 ? LookType.PER_PLAYER : LookType.FIXED
                );
            return true;
        });
    }

    @Override
    public double getScale() {
        return Objects.requireNonNullElse(entry.getNpc().getProperty(property("attribute_scale", Double.class)), 1d);
    }

    @Override
    public Effect<Boolean> setScale(final double scale) {
        return change(() -> {
            if (scale == getScale()) return false;
            entry.getNpc().setProperty(property("attribute_scale", Double.class), scale);
            return true;
        });
    }

    private void respawn() {
        Set.copyOf(entry.getNpc().getViewers()).forEach(entry.getNpc()::respawn);
    }

    private static <T> EntityProperty<T> property(final String name, final Class<T> type) {
        return NpcApiProvider.get().getPropertyRegistry().getByName(name, type);
    }

    private Effect<Boolean> change(final Callable<Boolean> change) {
        return Effect.defer(() -> Effect.on(PaperEffects.region(getLocation()), change));
    }
}
