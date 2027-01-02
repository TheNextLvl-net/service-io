package net.thenextlvl.service.plugin.wrapper.service.model;

import dev.nonswag.effect.Effect;
import net.milkbowl.vault2.chat.Chat;
import net.milkbowl.vault2.permission.Permission;
import net.thenextlvl.service.permission.Group;
import org.bukkit.World;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;

@NullMarked
public final class VaultUnlockedGroup extends LegacyHolder implements Group {
    private final Permission permission;
    private final @Nullable Chat chat;
    private final String name;

    public VaultUnlockedGroup(
            final Permission permission, @Nullable final Chat chat, final String name, @Nullable final World world
    ) {
        super(world);
        this.permission = permission;
        this.chat = chat;
        this.name = name;
    }

    private Chat chat() {
        if (chat == null) throw new IllegalStateException("There is no chat provider");
        return chat;
    }

    @Override
    protected boolean hasChat() {
        return chat != null;
    }

    @Override
    protected boolean has(final String permission) {
        return this.permission.groupHas(worldName(), name, permission);
    }

    @Override
    protected boolean add(final String permission) {
        return this.permission.groupAdd(worldName(), name, permission);
    }

    @Override
    protected boolean remove(final String permission) {
        return this.permission.groupRemove(worldName(), name, permission);
    }

    @Override
    protected @Nullable String prefix() {
        return chat().getGroupPrefix(worldName(), name);
    }

    @Override
    protected void prefix(@Nullable final String prefix) {
        chat().setGroupPrefix(worldName(), name, prefix);
    }

    @Override
    protected @Nullable String suffix() {
        return chat().getGroupSuffix(worldName(), name);
    }

    @Override
    protected void suffix(@Nullable final String suffix) {
        chat().setGroupSuffix(worldName(), name, suffix);
    }

    @Override
    protected @Nullable String info(final String key) {
        return chat().getGroupInfoString(worldName(), name, key, null);
    }

    @Override
    protected void info(final String key, @Nullable final String value) {
        chat().setGroupInfoString(worldName(), name, key, value);
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public Group in(final World world) {
        return new VaultUnlockedGroup(permission, chat, name, world);
    }

    @Override
    public Effect<Boolean> exists() {
        return Effect.of(() -> Arrays.stream(permission.getGroups()).anyMatch(name::equalsIgnoreCase));
    }
}
