package net.thenextlvl.service.providers.npcplugin;

import de.eisi05.npc.api.objects.NPC;
import de.eisi05.npc.api.objects.NpcName;
import de.eisi05.npc.api.objects.NpcOption;
import de.eisi05.npc.api.objects.NpcSkin;
import de.eisi05.npc.api.wrapper.enums.ChatFormat;
import de.eisi05.npc.api.wrapper.objects.WrappedEntitySnapshot;
import dev.nonswag.effect.Effect;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.character.Character;
import net.thenextlvl.service.character.Skin;
import net.thenextlvl.service.character.feature.Collision;
import net.thenextlvl.service.character.feature.Equipment;
import net.thenextlvl.service.character.feature.Glowing;
import net.thenextlvl.service.character.feature.LookAtPlayers;
import net.thenextlvl.service.character.feature.Scale;
import net.thenextlvl.service.character.feature.Skinnable;
import net.thenextlvl.service.character.feature.TabList;
import net.thenextlvl.service.feature.Persistence;
import net.thenextlvl.service.feature.Viewers;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;

/**
 * An NPC of NPC-Plugin, which has no entity on the server. It only writes an NPC to its file when it is told to, so a
 * change of an NPC that has one is saved right away.
 *
 * @param id the ID, which the NPC forgets when it is deleted
 */
@NullMarked
record NpcPluginCharacter(
        NPC npc, UUID id
) implements Character, Persistence, Viewers, Skinnable, Equipment, Glowing, LookAtPlayers, Collision, TabList, Scale {
    @Override
    public <T extends Feature> Optional<T> getFeature(final Class<T> type) {
        if ((type == Skinnable.class || type == TabList.class) && getType() != EntityType.PLAYER)
            return Optional.empty();
        if ((type == Equipment.class || type == Scale.class) && !getType().isAlive()) return Optional.empty();
        return Character.super.getFeature(type);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Optional.of(npc).filter(type::isInstance).map(type::cast);
    }

    @Override
    public String getId() {
        return id.toString();
    }

    @Override
    public EntityType getType() {
        return option(NpcOption.ENTITY).map(WrappedEntitySnapshot::getType).orElse(EntityType.PLAYER);
    }

    @Override
    public Component getDisplayName() {
        return npc.getName();
    }

    @Override
    public Effect<Boolean> setDisplayName(final Component name) {
        return change(() -> {
            if (name.compact().equals(getDisplayName().compact())) return false;
            npc.setName(NpcName.of(name));
            return true;
        });
    }

    @Override
    public Location getLocation() {
        return npc.getLocation().clone();
    }

    @Override
    public Effect<Boolean> teleport(final Location location) {
        final var target = location.clone();
        return change(() -> {
            if (target.equals(getLocation())) return false;
            if (!target.getWorld().equals(getLocation().getWorld()))
                throw new UnsupportedOperationException("NPC-Plugin cannot move an NPC to another world");
            npc.changeRealLocation(target.clone());
            return true;
        });
    }

    @Override
    public boolean isSpawned() {
        return npc.isEnabled();
    }

    /**
     * {@inheritDoc}
     * <p>
     * NPC-Plugin still shows an NPC that is disabled to administrators.
     */
    @Override
    public Effect<Boolean> setSpawned(final boolean spawned) {
        return change(() -> {
            if (spawned == isSpawned()) return false;
            npc.setEnabled(spawned);
            return true;
        });
    }

    @Override
    public boolean canSee(final Player player) {
        return npc.getVisibilityManager().shouldShowToPlayer(player.getUniqueId());
    }

    @Override
    public boolean isPersistent() {
        return npc.isSaved();
    }

    @Override
    public Effect<Boolean> setPersistent(final boolean persistent) {
        return Effect.defer(() -> Effect.on(PaperEffects.region(getLocation()), () -> {
            if (persistent == isPersistent()) return false;
            if (!persistent) throw new UnsupportedOperationException(
                    "NPC-Plugin cannot remove the file of an NPC without deleting it"
            );
            npc.save();
            return true;
        }));
    }

    @Override
    public boolean isVisibleByDefault() {
        return npc.getVisibilityManager().shouldShowToAllPlayers();
    }

    @Override
    public Effect<Boolean> setVisibleByDefault(final boolean visible) {
        return change(() -> {
            if (visible == isVisibleByDefault()) return false;
            if (visible) npc.showNpcToAllPlayers();
            else {
                npc.hideNpcFromAllPlayers();
                npc.getVisibilityManager().setShowToAllPlayers(false);
            }
            npc.getVisibilityManager().clearSpecificPlayers();
            return true;
        });
    }

    @Override
    public @Unmodifiable Set<Player> getViewers() {
        if (isVisibleByDefault()) return Set.of();
        return Bukkit.getOnlinePlayers().stream().filter(this::canSee).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public Effect<Boolean> addViewer(final Player player) {
        return change(() -> {
            if (isVisibleByDefault() || !npc.getVisibilityManager().addSpecificPlayer(player.getUniqueId()))
                return false;
            npc.showNPCToPlayer(player);
            return true;
        });
    }

    @Override
    public Effect<Boolean> removeViewer(final Player player) {
        return change(() -> {
            if (isVisibleByDefault() || !canSee(player)) return false;
            npc.hideNpcFromPlayer(player);
            npc.getVisibilityManager().removeSpecificPlayer(player.getUniqueId());
            return true;
        });
    }

    @Override
    public Optional<Skin> getSkin() {
        return option(NpcOption.SKIN).map(NpcSkin::getSkin).map(skin -> new Skin(skin.value(), skin.signature()));
    }

    @Override
    public Effect<Boolean> setSkin(@Nullable final Skin skin) {
        return change(() -> {
            if (Objects.equals(skin, getSkin().orElse(null))) return false;
            npc.setOption(NpcOption.SKIN, skin == null
                    ? null
                    : NpcSkin.of(
                            new de.eisi05.npc.api.objects.Skin(null, skin.value(), skin.signature())
                    ));
            return true;
        });
    }

    @Override
    public ItemStack getItem(final EquipmentSlot slot) {
        return option(NpcOption.EQUIPMENT)
                .map(items -> items.get(slot))
                .map(ItemStack::clone)
                .orElseGet(ItemStack::empty);
    }

    @Override
    public Effect<Boolean> setItem(final EquipmentSlot slot, @Nullable final ItemStack item) {
        final var copy = item != null ? item.clone() : ItemStack.empty();
        return change(() -> {
            if (copy.equals(getItem(slot))) return false;
            final var items = new HashMap<>(option(NpcOption.EQUIPMENT).orElseGet(Map::of));
            if (copy.isEmpty()) items.remove(slot);
            else items.put(slot, copy.clone());
            npc.setOption(NpcOption.EQUIPMENT, items);
            if (copy.isEmpty()) npc.reload();
            return true;
        });
    }

    @Override
    public Optional<NamedTextColor> getGlowColor() {
        return option(NpcOption.GLOWING).map(ChatFormat::getTextFormat)
                .filter(NamedTextColor.class::isInstance).map(NamedTextColor.class::cast);
    }

    @Override
    public Effect<Boolean> setGlowColor(@Nullable final NamedTextColor color) {
        return change(() -> {
            if (Objects.equals(color, getGlowColor().orElse(null))) return false;
            npc.setOption(NpcOption.GLOWING,
                    color != null ? ChatFormat.valueOf(color.toString().toUpperCase(Locale.ROOT)) : null);
            return true;
        });
    }

    @Override
    public double getLookRange() {
        return option(NpcOption.LOOK_AT_PLAYER).orElse(0d);
    }

    @Override
    public Effect<Boolean> setLookRange(final double range) {
        return change(() -> {
            if (range == getLookRange()) return false;
            npc.setOption(NpcOption.LOOK_AT_PLAYER, range);
            return true;
        });
    }

    @Override
    public boolean isCollidable() {
        return option(NpcOption.COLLISION).orElse(true);
    }

    @Override
    public Effect<Boolean> setCollidable(final boolean collidable) {
        return change(() -> {
            if (collidable == isCollidable()) return false;
            npc.setOption(NpcOption.COLLISION, collidable);
            return true;
        });
    }

    @Override
    public boolean isListed() {
        return option(NpcOption.SHOW_TAB_LIST).orElse(true);
    }

    @Override
    public Effect<Boolean> setListed(final boolean listed) {
        return change(() -> {
            if (listed == isListed()) return false;
            npc.setOption(NpcOption.SHOW_TAB_LIST, listed);
            npc.reload();
            return true;
        });
    }

    @Override
    public double getScale() {
        return option(NpcOption.SCALE).orElse(1d);
    }

    @Override
    public Effect<Boolean> setScale(final double scale) {
        return change(() -> {
            if (scale == getScale()) return false;
            npc.setOption(NpcOption.SCALE, scale);
            return true;
        });
    }

    private <T> Optional<T> option(final NpcOption<T, ?> option) {
        return Optional.ofNullable(npc.getOption(option));
    }

    private Effect<Boolean> change(final Callable<Boolean> change) {
        return Effect.defer(() -> Effect.on(PaperEffects.region(getLocation()), () -> {
            if (!change.call()) return false;
            if (npc.isSaved()) npc.save();
            return true;
        }));
    }
}
