package net.thenextlvl.service.plugin.commands.brigadier;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.thenextlvl.service.plugin.ServicePlugin;

public abstract class BrigadierCommand {
    protected final ServicePlugin plugin;

    private final String permission;
    private final String name;

    protected BrigadierCommand(final ServicePlugin plugin, final String name, final String permission) {
        this.plugin = plugin;
        this.permission = permission;
        this.name = name;
    }

    protected LiteralArgumentBuilder<CommandSourceStack> create() {
        return Commands.literal(name).requires(this::canUse);
    }

    protected boolean canUse(final CommandSourceStack source) {
        return source.getSender().hasPermission(permission);
    }
}
