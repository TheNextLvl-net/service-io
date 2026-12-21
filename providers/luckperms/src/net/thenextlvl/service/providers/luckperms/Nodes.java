package net.thenextlvl.service.providers.luckperms;

import net.luckperms.api.context.ContextSet;
import net.luckperms.api.node.Node;
import net.luckperms.api.node.NodeType;
import net.luckperms.api.node.types.MetaNode;
import net.luckperms.api.query.QueryOptions;
import org.jspecify.annotations.NullMarked;

import java.util.function.Predicate;

/**
 * Changes the nodes of a LuckPerms permission holder so that each key holds a single value per context.
 */
@NullMarked
final class Nodes {
    private Nodes() {
    }

    /**
     * Replaces every value of the meta key in the context of the given options with the given value.
     *
     * @return whether the new value was added
     */
    static boolean setMeta(final net.luckperms.api.model.PermissionHolder holder, final QueryOptions options, final String key, final String value) {
        return replace(holder, options, meta(key), MetaNode.builder(key, value).context(options.context()).build());
    }

    /**
     * Removes every value of the meta key in the context of the given options.
     *
     * @return whether a value was removed
     */
    static boolean removeMeta(final net.luckperms.api.model.PermissionHolder holder, final QueryOptions options, final String key) {
        return remove(holder, options.context(), meta(key));
    }

    /**
     * Removes the nodes that match the filter in the context of the given options, then adds the given node.
     *
     * @return whether the node was added
     */
    static boolean replace(final net.luckperms.api.model.PermissionHolder holder, final QueryOptions options, final Predicate<? super Node> filter, final Node node) {
        remove(holder, options.context(), filter);
        return holder.data().add(node).wasSuccessful();
    }

    /**
     * Removes the nodes that match the filter in the given context.
     *
     * @return whether a node was removed
     */
    static boolean remove(final net.luckperms.api.model.PermissionHolder holder, final ContextSet context, final Predicate<? super Node> filter) {
        final var matching = holder.data().toCollection().stream()
                .filter(node -> node.getContexts().equals(context) && filter.test(node))
                .toList();
        matching.forEach(node -> holder.data().remove(node));
        return !matching.isEmpty();
    }

    /**
     * Checks whether a node that matches the filter exists in the given context.
     *
     * @return whether such a node exists
     */
    static boolean has(final net.luckperms.api.model.PermissionHolder holder, final ContextSet context, final Predicate<? super Node> filter) {
        return holder.data().toCollection().stream().anyMatch(node -> node.getContexts().equals(context) && filter.test(node));
    }

    /**
     * Matches the nodes whose key is the given permission, whatever their value or type, so that {@code group.<name>}
     * matches the inheritance node.
     *
     * @param permission the permission
     * @return the filter
     */
    static Predicate<Node> permission(final String permission) {
        return node -> node.getKey().equalsIgnoreCase(permission);
    }

    /**
     * Matches the prefix nodes with the given priority.
     *
     * @param priority the priority
     * @return the filter
     */
    static Predicate<Node> prefix(final int priority) {
        return NodeType.PREFIX.predicate(node -> node.getPriority() == priority);
    }

    /**
     * Matches the suffix nodes with the given priority.
     *
     * @param priority the priority
     * @return the filter
     */
    static Predicate<Node> suffix(final int priority) {
        return NodeType.SUFFIX.predicate(node -> node.getPriority() == priority);
    }

    private static Predicate<Node> meta(final String key) {
        return NodeType.META.predicate(node -> node.getMetaKey().equalsIgnoreCase(key));
    }
}
