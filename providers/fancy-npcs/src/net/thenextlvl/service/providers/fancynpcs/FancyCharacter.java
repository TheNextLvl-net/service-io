package net.thenextlvl.service.providers.fancynpcs;

import de.oliver.fancynpcs.api.FancyNpcsPlugin;
import de.oliver.fancynpcs.api.Npc;
import de.oliver.fancynpcs.api.NpcData;
import de.oliver.fancynpcs.api.data.property.NpcVisibility;
import de.oliver.fancynpcs.api.data.property.NpcVisibility.ManualNpcVisibility;
import de.oliver.fancynpcs.api.utils.NpcEquipmentSlot;
import dev.nonswag.effect.Context;
import dev.nonswag.effect.Effect;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.action.ClickAction;
import net.thenextlvl.service.action.ClickType;
import net.thenextlvl.service.character.Character;
import net.thenextlvl.service.character.Skin;
import net.thenextlvl.service.character.feature.ClickActions;
import net.thenextlvl.service.character.feature.Collision;
import net.thenextlvl.service.character.feature.Equipment;
import net.thenextlvl.service.character.feature.Glowing;
import net.thenextlvl.service.character.feature.LookAtPlayers;
import net.thenextlvl.service.character.feature.Scale;
import net.thenextlvl.service.character.feature.Skinnable;
import net.thenextlvl.service.character.feature.TabList;
import net.thenextlvl.service.character.feature.ViewDistance;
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

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;

/**
 * An NPC of FancyNpcs, which has no entity on the server. FancyNpcs only shows and hides NPCs on its own thread, so
 * changes run there as well.
 */
@NullMarked
record FancyCharacter(Npc npc)
        implements Character, Persistence, Viewers, ViewDistance, Skinnable, Equipment, Glowing,
        LookAtPlayers, Collision, TabList, Scale, ClickActions {
    private static final String NO_NAME = "<empty>";
    private static final int DEFAULT_DISTANCE = -1;

    static Context context() {
        return Context.of("FancyNpcs", FancyNpcsPlugin.get().getNpcThread());
    }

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
        return npc.getData().getId();
    }

    @Override
    public EntityType getType() {
        return npc.getData().getType();
    }

    @Override
    public Component getDisplayName() {
        final var name = npc.getData().getDisplayName();
        return name.equalsIgnoreCase(NO_NAME) ? Component.empty() : MiniMessage.miniMessage().deserialize(name);
    }

    @Override
    public Effect<Boolean> setDisplayName(final Component name) {
        return change(() -> {
            if (name.compact().equals(getDisplayName().compact())) return false;
            npc.getData().setDisplayName(
                    name.equals(Component.empty()) ? NO_NAME : MiniMessage.miniMessage().serialize(name)
            );
            npc.updateForAll();
            return true;
        });
    }

    @Override
    public Location getLocation() {
        return npc.getData().getLocation().clone();
    }

    @Override
    public Effect<Boolean> teleport(final Location location) {
        final var target = location.clone();
        return change(() -> {
            final var before = getLocation();
            if (target.equals(before)) return false;
            npc.getData().setLocation(target.clone());
            if (target.getWorld().equals(before.getWorld())) npc.moveForAll(false);
            else respawn();
            return true;
        });
    }

    @Override
    public boolean isSpawned() {
        return npc.getData().isSpawnEntity();
    }

    @Override
    public Effect<Boolean> setSpawned(final boolean spawned) {
        return change(() -> {
            if (spawned == isSpawned()) return false;
            npc.getData().setSpawnEntity(spawned);
            respawn();
            return true;
        });
    }

    @Override
    public boolean canSee(final Player player) {
        return npc.getData().getVisibility().canSee(player, npc);
    }

    @Override
    public boolean isPersistent() {
        return npc.isSaveToFile();
    }

    /**
     * {@inheritDoc}
     * <p>
     * FancyNpcs only removes a saved NPC from disk when it is unregistered.
     */
    @Override
    public Effect<Boolean> setPersistent(final boolean persistent) {
        return change(() -> {
            if (persistent == isPersistent()) return false;
            final var manager = FancyNpcsPlugin.get().getNpcManager();
            if (!persistent) manager.removeNpc(npc);
            npc.setSaveToFile(persistent);
            if (!persistent) manager.registerNpc(npc);
            npc.setDirty(true);
            return true;
        });
    }

    @Override
    public boolean isVisibleByDefault() {
        return npc.getData().getVisibility() == NpcVisibility.ALL;
    }

    /**
     * {@inheritDoc}
     * <p>
     * FancyNpcs counts everyone who sees the NPC as a viewer, so it is hidden from them first.
     */
    @Override
    public Effect<Boolean> setVisibleByDefault(final boolean visible) {
        return change(() -> {
            if (visible == isVisibleByDefault()) return false;
            npc.removeForAll();
            npc.getData().setVisibility(visible ? NpcVisibility.ALL : NpcVisibility.MANUAL);
            npc.checkAndUpdateVisibilityForAll();
            return true;
        });
    }

    @Override
    public @Unmodifiable Set<Player> getViewers() {
        if (npc.getData().getVisibility() != NpcVisibility.MANUAL) return Set.of();
        return Bukkit.getOnlinePlayers().stream().filter(this::canSee).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public Effect<Boolean> addViewer(final Player player) {
        return change(() -> {
            if (npc.getData().getVisibility() != NpcVisibility.MANUAL || canSee(player)) return false;
            ManualNpcVisibility.addDistantViewer(npc, player.getUniqueId());
            npc.checkAndUpdateVisibility(player);
            return true;
        });
    }

    @Override
    public Effect<Boolean> removeViewer(final Player player) {
        return change(() -> {
            if (npc.getData().getVisibility() != NpcVisibility.MANUAL || !canSee(player)) return false;
            ManualNpcVisibility.removeDistantViewer(npc, player.getUniqueId());
            npc.remove(player);
            return true;
        });
    }

    @Override
    public Optional<Integer> getViewDistance() {
        return Optional.of(npc.getData().getVisibilityDistance()).filter(distance -> distance >= 0);
    }

    @Override
    public Effect<Boolean> setViewDistance(@Nullable final Integer distance) {
        return change(() -> {
            if (Objects.equals(distance, getViewDistance().orElse(null))) return false;
            npc.getData().setVisibilityDistance(distance != null ? distance : DEFAULT_DISTANCE);
            npc.checkAndUpdateVisibilityForAll();
            return true;
        });
    }

    @Override
    public Optional<Skin> getSkin() {
        return Optional.ofNullable(npc.getData().getSkinData())
                .filter(skin -> skin.hasTexture() && skin.getTextureSignature() != null)
                .map(skin -> new Skin(skin.getTextureValue(), skin.getTextureSignature()));
    }

    @Override
    public Effect<Boolean> setSkin(@Nullable final Skin skin) {
        return change(() -> {
            if (Objects.equals(skin, getSkin().orElse(null))) return false;
            npc.getData().setSkinData(skin != null ? FancySkins.write(skin) : null);
            respawn();
            return true;
        });
    }

    @Override
    public ItemStack getItem(final EquipmentSlot slot) {
        return fancy(slot).map(npc.getData().getEquipment()::get).map(ItemStack::clone).orElseGet(ItemStack::empty);
    }

    @Override
    public Effect<Boolean> setItem(final EquipmentSlot slot, @Nullable final ItemStack item) {
        final var copy = item != null ? item.clone() : ItemStack.empty();
        return change(() -> {
            final var target = fancy(slot)
                    .orElseThrow(() -> new UnsupportedOperationException("FancyNpcs has no slot " + slot));
            if (copy.equals(getItem(slot))) return false;
            npc.getData().addEquipment(target, copy.clone());
            npc.updateForAll();
            return true;
        });
    }

    private static Optional<NpcEquipmentSlot> fancy(final EquipmentSlot slot) {
        return Optional.ofNullable(switch (slot) {
            case HAND -> NpcEquipmentSlot.MAINHAND;
            case OFF_HAND -> NpcEquipmentSlot.OFFHAND;
            case HEAD -> NpcEquipmentSlot.HEAD;
            case CHEST -> NpcEquipmentSlot.CHEST;
            case LEGS -> NpcEquipmentSlot.LEGS;
            case FEET -> NpcEquipmentSlot.FEET;
            default -> null;
        });
    }

    @Override
    public Optional<NamedTextColor> getGlowColor() {
        return Optional.of(npc.getData()).filter(NpcData::isGlowing).map(NpcData::getGlowingColor);
    }

    @Override
    public Effect<Boolean> setGlowColor(@Nullable final NamedTextColor color) {
        return change(() -> {
            if (Objects.equals(color, getGlowColor().orElse(null))) return false;
            npc.getData().setGlowing(color != null);
            if (color != null) npc.getData().setGlowingColor(color);
            npc.updateForAll();
            return true;
        });
    }

    @Override
    public double getLookRange() {
        if (!npc.getData().isTurnToPlayer()) return 0;
        final var distance = npc.getData().getTurnToPlayerDistance();
        return distance >= 0 ? distance : FancyNpcsPlugin.get().getFancyNpcConfig().getTurnToPlayerDistance();
    }

    @Override
    public Effect<Boolean> setLookRange(final double range) {
        return change(() -> {
            final var distance = (int) Math.ceil(range);
            if (distance == getLookRange()) return false;
            npc.getData().setTurnToPlayer(distance > 0);
            if (distance > 0) npc.getData().setTurnToPlayerDistance(distance);
            else npc.moveForAll(false);
            return true;
        });
    }

    @Override
    public boolean isCollidable() {
        return npc.getData().isCollidable();
    }

    @Override
    public Effect<Boolean> setCollidable(final boolean collidable) {
        return change(() -> {
            if (collidable == isCollidable()) return false;
            npc.getData().setCollidable(collidable);
            npc.updateForAll();
            return true;
        });
    }

    @Override
    public boolean isListed() {
        return npc.getData().isShowInTab();
    }

    @Override
    public Effect<Boolean> setListed(final boolean listed) {
        return change(() -> {
            if (listed == isListed()) return false;
            npc.getData().setShowInTab(listed);
            respawn();
            return true;
        });
    }

    @Override
    public double getScale() {
        return npc.getData().getScale();
    }

    @Override
    public Effect<Boolean> setScale(final double scale) {
        return change(() -> {
            if ((float) scale == npc.getData().getScale()) return false;
            npc.getData().setScale((float) scale);
            npc.updateForAll();
            return true;
        });
    }

    @Override
    public @Unmodifiable Map<ClickType, List<ClickAction>> getClickActions() {
        return FancyActions.read(npc.getData());
    }

    @Override
    public Effect<Boolean> setClickActions(final Map<ClickType, ? extends List<? extends ClickAction>> actions) {
        final var copy = FancyActions.copy(actions);
        return change(() -> FancyActions.write(npc.getData(), copy));
    }

    private void respawn() {
        npc.removeForAll();
        npc.checkAndUpdateVisibilityForAll();
    }

    private static Effect<Boolean> change(final Callable<Boolean> change) {
        return Effect.defer(() -> Effect.on(context(), change));
    }
}
