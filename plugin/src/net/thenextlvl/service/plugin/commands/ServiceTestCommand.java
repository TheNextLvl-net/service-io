package net.thenextlvl.service.plugin.commands;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.thenextlvl.diagnostics.Selection;
import net.thenextlvl.effect.Cause;
import net.thenextlvl.effect.Exit;
import net.thenextlvl.service.Controller;
import net.thenextlvl.service.blocklog.BlockLogController;
import net.thenextlvl.service.character.CharacterController;
import net.thenextlvl.service.economy.EconomyController;
import net.thenextlvl.service.economy.bank.BankController;
import net.thenextlvl.service.hologram.HologramController;
import net.thenextlvl.service.permission.PermissionController;
import net.thenextlvl.service.placeholder.PlaceholderController;
import net.thenextlvl.service.plugin.ServicePlugin;
import net.thenextlvl.service.plugin.commands.arguments.ControllerArgumentType;
import net.thenextlvl.service.plugin.commands.brigadier.BrigadierCommand;
import net.thenextlvl.service.plugin.diagnostics.PluginDiagnostics;
import net.thenextlvl.service.protection.ProtectionController;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.function.Function;

/**
 * {@code /service test}: runs the diagnostics of every provider, of the default or a named provider of a service, or
 * of a subject, and shows the reports to the sender. Scenarios that change real data only run with
 * {@code --mutating}.
 */
final class ServiceTestCommand extends BrigadierCommand {
    private static final String MUTATING = "--mutating";
    private static final Map<String, Class<? extends Controller>> SERVICES = Map.of(
            "bank", BankController.class,
            "block-log", BlockLogController.class,
            "character", CharacterController.class,
            "economy", EconomyController.class,
            "hologram", HologramController.class,
            "permission", PermissionController.class,
            "placeholder", PlaceholderController.class,
            "protection", ProtectionController.class
    );

    private ServiceTestCommand(final ServicePlugin plugin) {
        super(plugin, "test", "service.test");
    }

    public static LiteralArgumentBuilder<CommandSourceStack> create(final ServicePlugin plugin) {
        final var command = new ServiceTestCommand(plugin);
        var builder = command.withMutating(command.create(), mutating -> context -> command.all(context, mutating))
                .then(command.subject());
        for (final var entry : SERVICES.entrySet()) {
            builder = builder.then(command.service(entry.getKey(), entry.getValue()));
        }
        return builder;
    }

    private <B extends ArgumentBuilder<CommandSourceStack, B>> B withMutating(
            final B builder, final Function<Boolean, Command<CommandSourceStack>> command
    ) {
        return builder.executes(command.apply(false)).then(Commands.literal(MUTATING).executes(command.apply(true)));
    }

    private LiteralArgumentBuilder<CommandSourceStack> subject() {
        final var subject = Commands.argument("subject", StringArgumentType.string()).suggests((context, builder) -> {
            plugin.diagnostics().diagnostics().subjects().stream()
                    .sorted()
                    .map(StringArgumentType::escapeIfRequired)
                    .filter(name -> name.toLowerCase().contains(builder.getRemainingLowerCase()))
                    .forEach(builder::suggest);
            return builder.buildFuture();
        });
        return Commands.literal("subject").then(withMutating(subject, mutating -> context -> {
            final var name = StringArgumentType.getString(context, "subject");
            return run(context, Selection.subject(name), Component.text(name), mutating);
        }));
    }

    private <C extends Controller> LiteralArgumentBuilder<CommandSourceStack> service(final String name, final Class<C> type) {
        final var argument = new ControllerArgumentType<>(plugin, type, (context, controller) -> true);
        final var provider = withMutating(Commands.argument("provider", argument), mutating -> context ->
                provider(context, context.getArgument("provider", type), mutating));
        return withMutating(Commands.literal(name), mutating -> context -> {
            final var controller = plugin.getServer().getServicesManager().load(type);
            if (controller != null) return provider(context, controller, mutating);
            final var sender = context.getSource().getSender();
            plugin.bundle().sendMessage(sender, "service.missing",
                    Placeholder.component("service", ServiceInfoCommand.translate(plugin, sender, type)));
            return 0;
        }).then(provider);
    }

    private int all(final CommandContext<CommandSourceStack> context, final boolean mutating) {
        final var target = plugin.bundle().component("service.test.all", context.getSource().getSender());
        return run(context, Selection.all(), target, mutating);
    }

    private int provider(final CommandContext<CommandSourceStack> context, final Controller controller, final boolean mutating) {
        final var subject = plugin.diagnostics().subject(controller);
        if (subject.isPresent())
            return run(context, Selection.subject(subject.get()), Component.text(subject.get()), mutating);
        plugin.bundle().sendMessage(context.getSource().getSender(), "service.test.none",
                Placeholder.component("target", Component.text(controller.getName())));
        return 0;
    }

    private int run(final CommandContext<CommandSourceStack> context, final Selection selection, final Component target, final boolean mutating) {
        final var sender = context.getSource().getSender();
        final var diagnostics = plugin.diagnostics();
        final var count = diagnostics.diagnostics().scenarios(selection).size();
        if (count == 0) {
            plugin.bundle().sendMessage(sender, "service.test.none", Placeholder.component("target", target));
            return 0;
        }
        if (mutating) plugin.bundle().sendMessage(sender, "service.test.mutating.warning");
        plugin.bundle().sendMessage(sender, "service.test.started",
                Placeholder.parsed("count", String.valueOf(count)),
                Placeholder.component("target", target));
        final var player = sender instanceof final Player requester ? requester.getUniqueId() : null;
        diagnostics.run(selection, diagnostics.commandOptions(mutating),
                PluginDiagnostics.commandSink(plugin.bundle(), sender, mutating),
                player).onExit(exit -> {
                    if (!(exit instanceof Exit.Failure<?>(
                            final var cause
                    )) || cause.kind() == Cause.Kind.INTERRUPTION) return;
                    plugin.bundle().sendMessage(sender, "service.test.failed",
                            Placeholder.unparsed("reason", String.valueOf(cause.error().getMessage())));
                    plugin.getComponentLogger().error("The diagnostics run for {} could not be completed", sender.getName(), cause.error());
                });
        return Command.SINGLE_SUCCESS;
    }
}
