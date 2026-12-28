package net.thenextlvl.effect;

import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Runs effects with the same key one after another, in the order they arrive. Effects with different keys do not wait
 * for each other.
 * <p>
 * Use it when something is read, changed and written back in separate steps. Unlike a {@link java.util.concurrent.locks.Lock}
 * it can be held across several steps and threads, and waiting for it does not block a thread:
 * <pre>{@code
 * private final KeyedLock<UUID> locks = new KeyedLock<>();
 *
 * Effect<Integer> addPoint(UUID player) {
 *     return locks.run(player, Effect.async(() -> database.load(player))
 *             .thenAsync(points -> database.save(player, points + 1)));
 * }
 * }</pre>
 * The effect must not use the same key again, it would wait for itself. It should also not contain steps for the server
 * thread: if that thread awaits another effect with the same key, both wait until the await times out.
 *
 * @param <K> the type of the keys, which are compared with {@link Object#equals(Object)}
 */
public final class KeyedLock<K> {
    private final Map<K, ArrayDeque<Ticket>> queues = new HashMap<>();

    /**
     * Runs an effect once every effect that came before it with the same key has ended.
     *
     * @param key    what the effect must be alone with
     * @param effect the effect to run
     * @param <T>    the type of the value
     * @return a new effect
     */
    @CheckReturnValue
    @Contract(value = "_, _ -> new", pure = true)
    public <T extends @Nullable Object> Effect<T> run(final K key, final Effect<T> effect) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(effect, "effect");
        return Effect.defer(() -> {
            final var ticket = new Ticket();
            return enter(key, ticket).andThen(effect).ensuring(() -> leave(key, ticket));
        });
    }

    private Effect<@Nullable Void> enter(final K key, final Ticket ticket) {
        return Effect.callback(resume -> {
            ticket.resume = resume;
            final boolean first;
            synchronized (queues) {
                final var queue = queues.computeIfAbsent(key, ignored -> new ArrayDeque<>());
                first = queue.isEmpty();
                queue.add(ticket);
            }
            if (first) resume.accept(Exit.success(null));
            return null;
        });
    }

    /**
     * Also called for an effect that was interrupted while it waited, or before it started to wait.
     * <p>
     * The next effect continues on a thread of its own, so that a long queue neither delays the effect that leaves nor
     * grows its stack.
     */
    private void leave(final K key, final Ticket ticket) {
        final Consumer<Exit<@Nullable Void>> next;
        synchronized (queues) {
            final var queue = queues.get(key);
            if (queue == null) return;
            final var held = queue.peek() == ticket;
            queue.remove(ticket);
            if (queue.isEmpty()) queues.remove(key);
            if (!held || queue.isEmpty()) return;
            next = Objects.requireNonNull(queue.element().resume);
        }
        Thread.startVirtualThread(() -> next.accept(Exit.success(null)));
    }

    private static final class Ticket {
        private @Nullable Consumer<Exit<@Nullable Void>> resume;
    }
}
