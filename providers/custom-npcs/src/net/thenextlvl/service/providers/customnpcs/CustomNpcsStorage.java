package net.thenextlvl.service.providers.customnpcs;

import dev.foxikle.customnpcs.internal.CustomNPCs;
import dev.foxikle.customnpcs.internal.interfaces.InternalNpc;
import dev.foxikle.customnpcs.internal.storage.StorableNPC;
import dev.nonswag.effect.Effect;
import net.thenextlvl.effect.paper.PaperEffects;
import org.bukkit.Bukkit;
import org.jspecify.annotations.NullMarked;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;

/**
 * Saves NPCs one after the other. CustomNPCs writes its file on another thread and does not wait for the previous write, so
 * two changes in a row can mix in the file, from which it then loads no NPC at all.
 */
@NullMarked
final class CustomNpcsStorage {
    private static final Duration INTERVAL = Duration.ofMillis(250);
    private static final int ATTEMPTS = 40;

    private final CustomNPCs plugin;
    private CompletableFuture<?> saving = CompletableFuture.completedFuture(true);

    CustomNpcsStorage(final CustomNPCs plugin) {
        this.plugin = plugin;
    }

    CustomNPCs plugin() {
        return plugin;
    }

    /**
     * Waits until the plugin loaded its NPCs. Saving one before would replace all others.
     */
    Effect<?> loaded() {
        return loaded(ATTEMPTS);
    }

    private Effect<Boolean> loaded(final int attempts) {
        return Effect.fromFuture(plugin.getStorageManager()::getAllNpcs)
                .flatMap(stored -> Effect.on(PaperEffects.global(), () -> stored.stream()
                        .allMatch(npc -> plugin.getStorageManager().getNPCIds().contains(npc.getUniqueID()))))
                .recover(Exception.class, ignored -> false)
                .flatMap(loaded -> {
                    if (loaded) return Effect.succeed(true);
                    if (attempts == 0)
                        return Effect.fail(new IllegalStateException("CustomNPCs did not load its NPCs"));
                    return Effect.sleep(INTERVAL).flatMap(ignored -> loaded(attempts - 1));
                });
    }

    /**
     * Saves an NPC and completes when it is written.
     */
    Effect<Boolean> save(final InternalNpc npc) {
        return Effect.on(PaperEffects.global(), () -> {
            plugin.getStorageManager().track(new StorableNPC(npc));
            return write();
        }).flatMap(written -> Effect.fromFuture(() -> written)).map(ignored -> true);
    }

    /**
     * Removes an NPC from the file and completes when it is written.
     */
    Effect<Boolean> remove(final InternalNpc npc) {
        return Effect.on(PaperEffects.global(), () -> {
            plugin.getStorageManager().getNPCIds().remove(npc.getUniqueID());
            return write();
        }).flatMap(written -> Effect.fromFuture(() -> written)).map(ignored -> true);
    }

    private CompletableFuture<?> write() {
        saving = saving.isDone()
                ? plugin.getStorageManager().saveNpcs()
                : saving.handle((ignored, failure) -> true)
                        .thenComposeAsync(ignored -> plugin.getStorageManager().saveNpcs(),
                                Bukkit.getScheduler().getMainThreadExecutor(plugin));
        return saving;
    }
}
