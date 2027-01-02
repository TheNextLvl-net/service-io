package net.thenextlvl.service.providers.customnpcs;

import dev.foxikle.customnpcs.api.NPC;
import dev.foxikle.customnpcs.api.Pose;
import dev.foxikle.customnpcs.conditions.Selector;
import dev.foxikle.customnpcs.internal.interfaces.InternalNpc;
import dev.nonswag.effect.Effect;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.thenextlvl.effect.paper.PaperEffects;
import net.thenextlvl.service.character.Character;
import net.thenextlvl.service.character.Skin;
import net.thenextlvl.service.character.feature.Equipment;
import net.thenextlvl.service.character.feature.Skinnable;
import net.thenextlvl.service.feature.Persistence;
import net.thenextlvl.service.hologram.line.TextLine;
import org.bukkit.Location;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.stream.Stream;

/**
 * An NPC of CustomNPCs. It shows a changed name, skin or item only after it is spawned again, which is also what the
 * plugin does when someone edits an NPC.
 */
@NullMarked
record CustomNpcCharacter(
        CustomNpcsStorage storage,
        InternalNpc npc
) implements Character, Persistence, Skinnable, Equipment {
    /**
     * Returns the lines above the NPC that show a name.
     */
    static List<String> write(final Component name) {
        return new ArrayList<>(new TextLine(name).split().stream()
                .map(line -> MiniMessage.miniMessage().serialize(line.text())).toList());
    }

    @Override
    public <T> Optional<T> unwrap(final Class<T> type) {
        return Stream.concat(Stream.of(npc, new NPC(npc)), entity().stream())
                .filter(type::isInstance).map(type::cast).findFirst();
    }

    @Override
    public String getId() {
        return npc.getUniqueID().toString();
    }

    @Override
    public EntityType getType() {
        return EntityType.PLAYER;
    }

    /**
     * {@inheritDoc}
     * <p>
     * CustomNPCs has any number of lines above an NPC, which are one name with line breaks.
     */
    @Override
    public Component getDisplayName() {
        return Component.join(JoinConfiguration.newlines(), npc.getSettings().getRawHolograms().stream()
                .map(MiniMessage.miniMessage()::deserialize).toList());
    }

    @Override
    public Effect<Boolean> setDisplayName(final Component name) {
        return edit(() -> {
            final var lines = write(name);
            if (lines.equals(write(getDisplayName()))) return false;
            npc.getSettings().setHolograms(lines);
            apply();
            return true;
        });
    }

    @Override
    public Location getLocation() {
        return npc.getSpawnLoc().clone();
    }

    @Override
    public Effect<Boolean> teleport(final Location location) {
        final var target = location.clone();
        return edit(() -> {
            if (target.equals(getLocation())) return false;
            if (!target.getWorld().equals(npc.getWorld()))
                throw new UnsupportedOperationException("CustomNPCs cannot move an NPC to another world");
            if (!isSpawned() || npc.getSettings().getPose() == Pose.SITTING) {
                npc.setSpawnLoc(target.clone());
                apply();
                return true;
            }
            npc.teleport(target.clone());
            npc.setYRotation(target.getYaw());
            npc.setXRotation(target.getPitch());
            return true;
        });
    }

    @Override
    public boolean isSpawned() {
        return entity().isPresent();
    }

    /**
     * {@inheritDoc}
     * <p>
     * CustomNPCs spawns all NPCs again after a restart.
     */
    @Override
    public Effect<Boolean> setSpawned(final boolean spawned) {
        return change(() -> {
            if (spawned == isSpawned()) return false;
            if (spawned) spawn();
            else npc.remove();
            return true;
        });
    }

    /**
     * {@inheritDoc}
     * <p>
     * An NPC can have conditions a player has to meet, such as a permission.
     */
    @Override
    public boolean canSee(final Player player) {
        if (!isSpawned() || !player.getWorld().equals(npc.getWorld())) return false;
        final var conditions = npc.evaluateInjectionConditions(player).values();
        return conditions.isEmpty()
                || (npc.getInjectionSelector() == Selector.ALL
                        ? !conditions.contains(false)
                        : conditions.contains(true));
    }

    @Override
    public boolean isPersistent() {
        return npc.getSettings().isResilient();
    }

    @Override
    public Effect<Boolean> setPersistent(final boolean persistent) {
        if (!persistent) return change(() -> {
            if (!isPersistent()) return false;
            npc.getSettings().setResilient(false);
            return true;
        }).flatMap(changed -> changed ? storage.remove(npc) : Effect.succeed(false));
        return Effect.defer(() -> isPersistent()
                ? Effect.succeed(false)
                : storage.loaded().andThen(edit(() -> {
                    if (isPersistent()) return false;
                    npc.getSettings().setResilient(true);
                    return true;
                })));
    }

    /**
     * {@inheritDoc}
     * <p>
     * CustomNPCs 1.9 keeps skins in another way than 1.8, so this reads the skin of the entity.
     */
    @Override
    public Optional<Skin> getSkin() {
        return Skin.of(player().getPlayerProfile()).filter(skin -> !skin.value().isEmpty());
    }

    @Override
    public Effect<Boolean> setSkin(@Nullable final Skin skin) {
        return edit(() -> {
            if (Objects.equals(skin, getSkin().orElse(null))) return false;
            if (skin == null) npc.getSettings().setSkinData("", "", "");
            else npc.getSettings().setSkinData(skin.signature(), skin.value(), "API Skin");
            npc.updateSkin();
            apply();
            return true;
        });
    }

    @Override
    public ItemStack getItem(final EquipmentSlot slot) {
        final var equipment = npc.getEquipment();
        final var item = switch (slot) {
            case HEAD -> equipment.getHead();
            case CHEST -> equipment.getChest();
            case LEGS -> equipment.getLegs();
            case FEET -> equipment.getBoots();
            case HAND -> equipment.getHand();
            case OFF_HAND -> equipment.getOffhand();
            default -> null;
        };
        return item != null ? item.clone() : ItemStack.empty();
    }

    @Override
    public Effect<Boolean> setItem(final EquipmentSlot slot, @Nullable final ItemStack item) {
        final var copy = item != null ? item.clone() : ItemStack.empty();
        return edit(() -> {
            final var equipment = npc.getEquipment().clone();
            switch (slot) {
                case HEAD -> equipment.setHead(copy.clone());
                case CHEST -> equipment.setChest(copy.clone());
                case LEGS -> equipment.setLegs(copy.clone());
                case FEET -> equipment.setBoots(copy.clone());
                case HAND -> equipment.setHand(copy.clone());
                case OFF_HAND -> equipment.setOffhand(copy.clone());
                default -> throw new UnsupportedOperationException("CustomNPCs has no slot " + slot);
            }
            if (copy.equals(getItem(slot))) return false;
            npc.setEquipment(equipment);
            apply();
            return true;
        });
    }

    /**
     * Returns the player that is in the world for the NPC, if it is spawned.
     */
    private Optional<Player> entity() {
        return Optional.of(player()).filter(player -> player.isInWorld() && !player.isDead());
    }

    /**
     * Returns the player that the NPC is in terms of the server, which has no name in the API. Finding it by its ID only works on
     * the main thread and while it is spawned.
     */
    private Player player() {
        try {
            return (Player) npc.getClass().getMethod("getBukkitEntity").invoke(npc);
        } catch (final ReflectiveOperationException e) {
            throw new IllegalStateException("CustomNPCs changed what an NPC is", e);
        }
    }

    private void apply() {
        if (!isSpawned()) return;
        npc.remove();
        spawn();
    }

    /**
     * Spawns the NPC. The plugin deletes an NPC it still knows, and saves one that is saved, which {@link CustomNpcsStorage} does
     * instead.
     */
    private void spawn() {
        final var persistent = isPersistent();
        storage.plugin().npcs.remove(npc.getUniqueID());
        npc.getSettings().setResilient(false);
        try {
            npc.createNPC();
        } finally {
            npc.getSettings().setResilient(persistent);
        }
    }

    private Effect<Boolean> change(final Callable<Boolean> change) {
        return Effect.defer(() -> Effect.on(PaperEffects.region(getLocation()), change));
    }

    private Effect<Boolean> edit(final Callable<Boolean> edit) {
        return change(edit).flatMap(changed -> changed && isPersistent() ? storage.save(npc) : Effect.succeed(changed));
    }
}
