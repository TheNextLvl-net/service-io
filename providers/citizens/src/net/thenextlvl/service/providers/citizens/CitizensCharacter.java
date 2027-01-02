package net.thenextlvl.service.providers.citizens;

import dev.nonswag.effect.Effect;
import net.citizensnpcs.api.event.DespawnReason;
import net.citizensnpcs.api.npc.NPC;
import net.citizensnpcs.api.trait.Trait;
import net.citizensnpcs.api.trait.trait.MobType;
import net.citizensnpcs.api.trait.trait.PlayerFilter;
import net.citizensnpcs.api.trait.trait.Spawned;
import net.citizensnpcs.trait.AttributeTrait;
import net.citizensnpcs.trait.CurrentLocation;
import net.citizensnpcs.trait.LookClose;
import net.citizensnpcs.trait.ScoreboardTrait;
import net.citizensnpcs.trait.SkinTrait;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.Feature;
import net.thenextlvl.service.character.Character;
import net.thenextlvl.service.character.Skin;
import net.thenextlvl.service.character.feature.Collision;
import net.thenextlvl.service.character.feature.Equipment;
import net.thenextlvl.service.character.feature.Glowing;
import net.thenextlvl.service.character.feature.Invulnerability;
import net.thenextlvl.service.character.feature.LookAtPlayers;
import net.thenextlvl.service.character.feature.Scale;
import net.thenextlvl.service.character.feature.Skinnable;
import net.thenextlvl.service.character.feature.TabList;
import net.thenextlvl.service.character.feature.ViewDistance;
import net.thenextlvl.service.feature.Persistence;
import net.thenextlvl.service.feature.Viewers;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * An NPC of Citizens. Most properties belong to traits, which are only added when a property is set.
 */
@NullMarked
record CitizensCharacter(NPC npc)
        implements Character, Persistence, Viewers, ViewDistance, Skinnable, Equipment,
        Glowing, LookAtPlayers, Collision, TabList, Invulnerability, Scale {
    private static final UUID NOBODY = new UUID(0, 0);

    @Override
    public <T extends Feature> Optional<T> getFeature(final Class<T> type) {
        if ((type == Skinnable.class || type == TabList.class) && getType() != EntityType.PLAYER)
            return Optional.empty();
        if ((type == Equipment.class || type == Scale.class) && !getType().isAlive()) return Optional.empty();
        return Character.super.getFeature(type);
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Stream.of(npc, npc.getEntity()).filter(type::isInstance).map(type::cast).findFirst();
    }

    @Override
    public String getId() {
        return npc.getUniqueId().toString();
    }

    @Override
    public EntityType getType() {
        return trait(MobType.class).map(MobType::getType).orElse(EntityType.PLAYER);
    }

    @Override
    public Component getDisplayName() {
        if (!npc.data().get(NPC.Metadata.NAMEPLATE_VISIBLE, true)) return Component.empty();
        final var name = npc.getRawName().replace('§', '&');
        return name.matches("(?i).*&[0-9a-fk-orx].*") ? LegacyComponentSerializer.legacyAmpersand().deserialize(name)
                : MiniMessage.miniMessage().deserialize(name);
    }

    /**
     * {@inheritDoc}
     * <p>
     * An NPC always has a name in Citizens, so it is only hidden if the display name is empty.
     */
    @Override
    public Effect<Boolean> setDisplayName(final Component name) {
        return change(() -> {
            if (name.compact().equals(getDisplayName().compact())) return false;
            final var visible = !name.equals(Component.empty());
            if (visible) npc.setName(MiniMessage.miniMessage().serialize(name));
            if (visible != npc.data().get(NPC.Metadata.NAMEPLATE_VISIBLE, true))
                npc.data().setPersistent(NPC.Metadata.NAMEPLATE_VISIBLE, visible);
            return true;
        });
    }

    @Override
    public Location getLocation() {
        return Objects.requireNonNull(location(npc), "The NPC was never spawned or its world is not loaded");
    }

    /**
     * Returns the location Citizens keeps for the NPC, which is up to a tick old. The entity itself is only asked on
     * the thread that owns it, because Folia refuses it anywhere else.
     */
    static @Nullable Location location(final NPC npc) {
        final var entity = npc.getEntity();
        if (entity != null && Bukkit.isOwnedByCurrentRegion(entity)) return npc.getStoredLocation();
        final var location = npc.getTraitNullable(CurrentLocation.class);
        return location != null ? location.getLocation() : null;
    }

    @Override
    public Effect<Boolean> teleport(final Location location) {
        final var target = location.clone();
        return Effect.defer(() -> {
            if (target.equals(getLocation())) return Effect.succeed(false);
            final var entity = npc.getEntity();
            if (entity == null) return change(() -> {
                npc.getOrAddTrait(CurrentLocation.class).setLocation(target.clone());
                return true;
            });
            return Effect.on(PaperEffects.entity(entity), () -> entity.teleportAsync(target))
                    .flatMap(teleport -> Effect.fromFuture(() -> teleport))
                    .tap(teleported -> {
                        if (teleported) npc.getOrAddTrait(CurrentLocation.class).setLocation(target.clone());
                    });
        });
    }

    /**
     * {@inheritDoc}
     * <p>
     * An NPC whose chunk is not loaded has no entity, but counts as spawned.
     */
    @Override
    public boolean isSpawned() {
        if (trait(Spawned.class).map(Spawned::shouldSpawn).orElse(false)) return true;
        final var entity = npc.getEntity();
        return entity != null && Bukkit.isOwnedByCurrentRegion(entity) && npc.isSpawned();
    }

    @Override
    public Effect<Boolean> setSpawned(final boolean spawned) {
        return change(() -> {
            if (spawned == isSpawned()) return false;
            npc.getOrAddTrait(Spawned.class).setSpawned(spawned);
            if (spawned) npc.spawn(getLocation());
            else npc.despawn(DespawnReason.PLUGIN);
            return true;
        });
    }

    @Override
    public boolean canSee(final Player player) {
        return !npc.isHiddenFrom(player);
    }

    @Override
    public boolean isPersistent() {
        return npc.data().get(NPC.Metadata.SHOULD_SAVE, true);
    }

    /**
     * {@inheritDoc}
     * <p>
     * Citizens leaves an NPC in its file when it is no longer saved, and brings it back after a restart.
     */
    @Override
    public Effect<Boolean> setPersistent(final boolean persistent) {
        return change(() -> {
            if (persistent == isPersistent()) return false;
            if (!persistent)
                throw new UnsupportedOperationException(
                        "Citizens cannot remove an NPC from its file without deleting it"
                );
            npc.data().setPersistent(NPC.Metadata.SHOULD_SAVE, true);
            return true;
        });
    }

    /**
     * {@inheritDoc}
     * <p>
     * Citizens also shows an NPC to everyone if it is limited to certain players, but none were ever added.
     */
    @Override
    public boolean isVisibleByDefault() {
        return trait(PlayerFilter.class)
                .map(filter -> filter.isDenylist()
                        || filter.getPlayerUUIDs() == null
                                && filter.getGroups() == null && filter.getPermissions() == null)
                .orElse(true);
    }

    /**
     * {@inheritDoc}
     * <p>
     * The players of a filter are either those who see the NPC or those who do not, so they are removed. Citizens does
     * not save a filter without players and would show the NPC to everyone after a restart, so one that does not exist
     * is added.
     */
    @Override
    public Effect<Boolean> setVisibleByDefault(final boolean visible) {
        return change(() -> {
            if (visible == isVisibleByDefault()) return false;
            final var filter = npc.getOrAddTrait(PlayerFilter.class);
            filter.clear();
            if (visible) filter.setDenylist();
            else {
                filter.setAllowlist();
                filter.addPlayer(NOBODY);
            }
            filter.recalculate();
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
            if (isVisibleByDefault() || canSee(player)) return false;
            npc.getOrAddTrait(PlayerFilter.class).addPlayer(player.getUniqueId());
            return true;
        });
    }

    @Override
    public Effect<Boolean> removeViewer(final Player player) {
        return change(() -> {
            if (isVisibleByDefault() || !canSee(player)) return false;
            npc.getOrAddTrait(PlayerFilter.class).removePlayer(player.getUniqueId());
            return !canSee(player);
        });
    }

    @Override
    public Optional<Integer> getViewDistance() {
        return Optional.ofNullable(npc.data().get(NPC.Metadata.TRACKING_RANGE));
    }

    @Override
    public Effect<Boolean> setViewDistance(@Nullable final Integer distance) {
        return change(() -> {
            if (Objects.equals(distance, getViewDistance().orElse(null))) return false;
            if (distance == null) npc.data().remove(NPC.Metadata.TRACKING_RANGE);
            else npc.data().setPersistent(NPC.Metadata.TRACKING_RANGE, distance);
            respawn();
            return true;
        });
    }

    @Override
    public Optional<Skin> getSkin() {
        return trait(SkinTrait.class).filter(trait -> trait.getTexture() != null && trait.getSignature() != null)
                .map(trait -> new Skin(trait.getTexture(), trait.getSignature()));
    }

    @Override
    public Effect<Boolean> setSkin(@Nullable final Skin skin) {
        return change(() -> {
            if (Objects.equals(skin, getSkin().orElse(null))) return false;
            final var trait = npc.getOrAddTrait(SkinTrait.class);
            if (skin != null) {
                final var name = UUID.nameUUIDFromBytes(skin.value().getBytes(StandardCharsets.UTF_8)).toString();
                trait.setSkinPersistent(name, skin.signature(), skin.value());
            } else {
                trait.clearTexture();
                respawn();
            }
            return true;
        });
    }

    @Override
    public ItemStack getItem(final EquipmentSlot slot) {
        return trait(net.citizensnpcs.api.trait.trait.Equipment.class)
                .flatMap(equipment -> citizens(slot).map(equipment::get))
                .map(ItemStack::clone).orElseGet(ItemStack::empty);
    }

    @Override
    public Effect<Boolean> setItem(final EquipmentSlot slot, @Nullable final ItemStack item) {
        final var copy = item != null ? item.clone() : ItemStack.empty();
        return change(() -> {
            final var target = citizens(slot)
                    .orElseThrow(() -> new UnsupportedOperationException("Citizens has no slot " + slot));
            if (copy.equals(getItem(slot))) return false;
            npc.getOrAddTrait(net.citizensnpcs.api.trait.trait.Equipment.class)
                    .set(target, copy.isEmpty() ? null : copy.clone());
            return true;
        });
    }

    private static Optional<net.citizensnpcs.api.trait.trait.Equipment.EquipmentSlot> citizens(
            final EquipmentSlot slot
    ) {
        return Arrays.stream(net.citizensnpcs.api.trait.trait.Equipment.EquipmentSlot.values())
                .filter(value -> value.toBukkit() == slot).findFirst();
    }

    @Override
    @SuppressWarnings("deprecation")
    public Optional<NamedTextColor> getGlowColor() {
        if (!npc.data().get(NPC.Metadata.GLOWING, false)) return Optional.empty();
        return trait(ScoreboardTrait.class).map(ScoreboardTrait::getColor)
                .map(color -> NamedTextColor.NAMES.value(color.name().toLowerCase(Locale.ROOT)))
                .or(() -> Optional.of(NamedTextColor.WHITE));
    }

    @Override
    @SuppressWarnings("deprecation")
    public Effect<Boolean> setGlowColor(@Nullable final NamedTextColor color) {
        return change(() -> {
            if (Objects.equals(color, getGlowColor().orElse(null))) return false;
            npc.data().setPersistent(NPC.Metadata.GLOWING, color != null);
            if (color != null) npc.getOrAddTrait(ScoreboardTrait.class)
                    .setColor(ChatColor.valueOf(color.toString().toUpperCase(Locale.ROOT)));
            return true;
        });
    }

    @Override
    public double getLookRange() {
        return trait(LookClose.class).filter(LookClose::isEnabled).map(LookClose::getRange).orElse(0d);
    }

    @Override
    public Effect<Boolean> setLookRange(final double range) {
        return change(() -> {
            if (range == getLookRange()) return false;
            final var look = npc.getOrAddTrait(LookClose.class);
            look.lookClose(range > 0);
            if (range > 0) look.setRange(range);
            return true;
        });
    }

    @Override
    public boolean isCollidable() {
        return npc.data().get(NPC.Metadata.COLLIDABLE, !npc.isProtected());
    }

    @Override
    public Effect<Boolean> setCollidable(final boolean collidable) {
        return change(() -> {
            if (collidable == isCollidable()) return false;
            npc.data().setPersistent(NPC.Metadata.COLLIDABLE, collidable);
            return true;
        });
    }

    @Override
    public boolean isListed() {
        return !npc.shouldRemoveFromTabList();
    }

    @Override
    public Effect<Boolean> setListed(final boolean listed) {
        return change(() -> {
            if (listed == isListed()) return false;
            npc.data().setPersistent(NPC.Metadata.REMOVE_FROM_TABLIST, !listed);
            respawn();
            return true;
        });
    }

    @Override
    public boolean isInvulnerable() {
        return npc.isProtected();
    }

    @Override
    public Effect<Boolean> setInvulnerable(final boolean invulnerable) {
        return change(() -> {
            if (invulnerable == isInvulnerable()) return false;
            npc.setProtected(invulnerable);
            return true;
        });
    }

    @Override
    public double getScale() {
        return trait(AttributeTrait.class).map(trait -> trait.getAttributeValue(Attribute.SCALE)).orElse(1d);
    }

    @Override
    public Effect<Boolean> setScale(final double scale) {
        return change(() -> {
            if (scale == getScale()) return false;
            npc.getOrAddTrait(AttributeTrait.class).setAttributeValue(Attribute.SCALE, scale);
            return true;
        });
    }

    private void respawn() {
        if (!npc.isSpawned()) return;
        final var location = getLocation();
        if (npc.despawn(DespawnReason.PENDING_RESPAWN)) npc.spawn(location);
    }

    private <T extends Trait> Optional<T> trait(final Class<T> type) {
        return Optional.ofNullable(npc.getTraitNullable(type));
    }

    private Effect<Boolean> change(final Callable<Boolean> change) {
        return Effect.defer(() -> Effect.on(PaperEffects.region(getLocation()), change));
    }
}
