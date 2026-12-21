package net.thenextlvl.service.providers.fancynpcs;

import de.oliver.fancynpcs.api.FancyNpcsPlugin;
import de.oliver.fancynpcs.api.Npc;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.thenextlvl.effect.Effect;
import net.thenextlvl.service.character.Character;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.NullMarked;

import java.util.Collection;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

@NullMarked
public record FancyCharacter(Npc npc) implements Character {
    @Override
    public Effect<Boolean> teleportAsync(final Location location) {
        return Effect.of(() -> {
            move(location);
            return true;
        });
    }

    private void move(final Location location) {
        npc().getData().setLocation(location);
        npc().moveForAll(false);
    }

    @Override
    public Component getDisplayName() {
        return MiniMessage.miniMessage().deserialize(npc.getData().getDisplayName());
    }

    @Override
    public Optional<Entity> getEntity() {
        return Optional.empty();
    }

    @Override
    public EntityType getType() {
        return npc().getData().getType();
    }

    @Override
    public Optional<Location> getLocation() {
        return Optional.ofNullable(npc().getData().getLocation());
    }

    @Override
    public Optional<World> getWorld() {
        return getLocation().map(Location::getWorld);
    }

    @Override
    public boolean isInvulnerable() {
        return false;
    }

    @Override
    public void remove() {
        npc().removeForAll();
        FancyNpcsPlugin.get().getNpcManager().removeNpc(npc());
    }

    @Override
    public void setCollidable(final boolean collidable) {
        npc().getData().setCollidable(collidable);
    }

    @Override
    public boolean isSpawned() {
        return npc().getData().isSpawnEntity();
    }

    @Override
    public boolean isTablistEntryHidden() {
        return !npc().getData().isShowInTab();
    }

    @Override
    public boolean spawn(final Location location) {
        if (isSpawned()) return false;
        npc().getData().setLocation(location);
        npc().getData().setSpawnEntity(true);
        npc().spawnForAll();
        return true;
    }

    @Override
    public void lookAt(final Entity entity) {
        lookAt(entity.getLocation());
    }

    @Override
    public void lookAt(final Location target) {
        final var location = npc().getData().getLocation().clone();
        final var direction = location.setDirection(target.clone().subtract(location).toVector());
        move(direction);
    }

    @Override
    public boolean despawn() {
        if (!isSpawned()) return false;
        npc().getData().setSpawnEntity(false);
        npc().removeForAll();
        return true;
    }

    @Override
    public boolean isCollidable() {
        return npc().getData().isCollidable();
    }

    @Override
    public boolean respawn() {
        npc().getData().setSpawnEntity(true);
        npc().removeForAll();
        npc().spawnForAll();
        return true;
    }

    @Override
    public void setDisplayName(final Component displayName) {
        npc().getData().setDisplayName(MiniMessage.miniMessage().serialize(displayName));
        npc().updateForAll();
    }

    @Override
    public void setInvulnerable(final boolean invulnerable) {
    }

    @Override
    public void setTablistEntryHidden(final boolean hidden) {
        npc().getData().setShowInTab(!hidden);
    }

    @Override
    public String getName() {
        return npc().getData().getName();
    }

    @Override
    public boolean isPersistent() {
        return npc().isSaveToFile();
    }

    @Override
    public boolean persist() {
        if (!isPersistent()) return false;
        FancyNpcsPlugin.get().getNpcManager().saveNpcs(true);
        return true;
    }

    @Override
    public boolean setPersistent(final boolean persistent) {
        if (isPersistent() == persistent) return false;
        npc().setSaveToFile(persistent);
        return true;
    }

    @Override
    public @Unmodifiable Set<Player> getTrackedBy() {
        return npc().getIsVisibleForPlayer().keySet().stream()
                .map(Bukkit::getPlayer)
                .filter(Objects::nonNull)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public @Unmodifiable Set<UUID> getViewers() {
        return npc().getIsVisibleForPlayer().entrySet().stream()
                .filter(Map.Entry::getValue)
                .map(Map.Entry::getKey)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public boolean addViewer(final UUID player) {
        final var viewer = Bukkit.getPlayer(player);
        if (viewer == null || !canSee(viewer)) return false;
        return spawnFor(viewer);
    }

    private boolean spawnFor(final Player viewer) {
        if (!Bukkit.isPrimaryThread()) {
            npc().spawn(viewer);
            return true;
        }
        try {
            FancyNpcsPlugin.get().getNpcThread().submit(() -> npc().spawn(viewer)).get(5, TimeUnit.SECONDS);
            return true;
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (final TimeoutException e) {
            return false;
        } catch (final ExecutionException e) {
            throw new IllegalStateException("FancyNpcs failed to spawn " + npc().getData().getName() + " for " + viewer.getName(), e.getCause());
        }
    }

    @Override
    public boolean addViewers(final Collection<UUID> players) {
        return players.stream().map(this::addViewer).reduce(false, Boolean::logicalOr);
    }

    @Override
    public boolean isTrackedBy(final Player player) {
        return npc().getIsVisibleForPlayer().containsKey(player.getUniqueId());
    }

    @Override
    public boolean isViewer(final UUID player) {
        return getViewers().contains(player);
    }

    @Override
    public boolean canSee(final Player player) {
        final var plugin = FancyNpcsPlugin.get();
        final var data = npc().getData();
        if (!data.getVisibility().canSee(player, npc())) return false;
        final var distance = getDisplayRange();
        if (distance == 0 || !data.isSpawnEntity()) return false;

        final var location = getLocation().orElse(null);
        if (location == null || !player.getWorld().equals(location.getWorld())) return false;
        if (distance != Integer.MAX_VALUE && location.distanceSquared(player.getLocation()) > distance * distance)
            return false;

        final var attribute = plugin.getAttributeManager().getAttributeByName(EntityType.PLAYER, "invisible");
        final var hidden = plugin.getFancyNpcConfig().isSkipInvisibleNpcs()
                && data.getAttributes().getOrDefault(attribute, "false").equalsIgnoreCase("true")
                && !data.isGlowing()
                && data.getEquipment().isEmpty();
        return !hidden;
    }

    @Override
    public boolean isVisibleByDefault() {
        return true;
    }

    @Override
    public boolean removeViewer(final UUID player) {
        final var viewer = Bukkit.getPlayer(player);
        if (viewer == null || !isTrackedBy(viewer)) return false;
        npc().remove(viewer);
        return true;
    }

    @Override
    public boolean removeViewers(final Collection<UUID> players) {
        return players.stream().map(this::removeViewer).reduce(false, Boolean::logicalOr);
    }

    @Override
    public double getDisplayRange() {
        final var distance = npc().getData().getVisibilityDistance();
        return distance >= 0 ? distance : FancyNpcsPlugin.get().getFancyNpcConfig().getVisibilityDistance();
    }

    @Override
    public void setDisplayRange(final double range) {
        npc().getData().setVisibilityDistance((int) Math.ceil(range));
    }

    @Override
    public boolean setVisibleByDefault(final boolean visible) {
        return false;
    }
}
