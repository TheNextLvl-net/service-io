package net.thenextlvl.service.diagnostics;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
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
import net.thenextlvl.service.protection.ProtectionController;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.jspecify.annotations.NullMarked;

import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * {@code /service-test}: runs the scenarios of every provider, of the default or a named provider of a service, or of a
 * subject, and shows the reports to the sender. Scenarios that change real data only run with {@code --mutating}.
 */
@NullMarked
record ServiceTestCommand(DiagnosticsPlugin plugin) {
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

    static LiteralCommandNode<CommandSourceStack> create(final DiagnosticsPlugin plugin) {
        final var command = new ServiceTestCommand(plugin);
        final var root = withMutating(Commands.literal("service-test")
                        .requires(source -> source.getSender().hasPermission("service.test")),
                mutating -> context -> command.run(context, Selection.all(), "all services", mutating));
        root.then(Commands.literal("subject").then(command.name("subject",
                () -> plugin.diagnostics().subjects().stream(),
                (context, name, mutating) -> command.run(context, Selection.subject(name), name, mutating))));
        SERVICES.forEach((name, type) -> root.then(withMutating(Commands.literal(name),
                mutating -> context -> command.provider(context, name, Stream.ofNullable(
                        plugin.getServer().getServicesManager().load(type)), mutating))
                .then(command.name("provider", () -> command.providers(type).map(Controller::getName),
                        (context, provider, mutating) -> command.provider(context, provider, command.providers(type)
                                .filter(controller -> controller.getName().equals(provider)), mutating)))));
        return root.build();
    }

    private static <B extends ArgumentBuilder<CommandSourceStack, B>> B withMutating(
            final B builder, final Function<Boolean, Command<CommandSourceStack>> command
    ) {
        return builder.executes(command.apply(false)).then(Commands.literal(MUTATING).executes(command.apply(true)));
    }

    private ArgumentBuilder<CommandSourceStack, ?> name(final String argument, final Supplier<Stream<String>> names, final Named command) {
        return withMutating(Commands.argument(argument, StringArgumentType.string()).suggests((context, builder) -> {
            names.get().distinct().sorted()
                    .filter(name -> name.toLowerCase(Locale.ROOT).contains(builder.getRemainingLowerCase()))
                    .map(StringArgumentType::escapeIfRequired)
                    .forEach(builder::suggest);
            return builder.buildFuture();
        }), mutating -> context -> command.run(context, StringArgumentType.getString(context, argument), mutating));
    }

    private <C extends Controller> Stream<C> providers(final Class<C> type) {
        return plugin.getServer().getServicesManager().getRegistrations(type).stream()
                .map(RegisteredServiceProvider::getProvider);
    }

    private int provider(final CommandContext<CommandSourceStack> context, final String name, final Stream<? extends Controller> providers, final boolean mutating) {
        final var subject = providers.findFirst().flatMap(plugin::subject).orElse(null);
        return subject != null ? run(context, Selection.subject(subject), subject, mutating) : none(context, name);
    }

    private static int none(final CommandContext<CommandSourceStack> context, final String target) {
        context.getSource().getSender().sendRichMessage("<red>No diagnostics are registered for <dark_red><target>",
                Placeholder.unparsed("target", target));
        return 0;
    }

    private int run(final CommandContext<CommandSourceStack> context, final Selection selection, final String target, final boolean mutating) {
        final var sender = context.getSource().getSender();
        final var count = plugin.diagnostics().scenarios(selection).size();
        if (count == 0) return none(context, target);
        if (mutating)
            sender.sendRichMessage("<red><dark_red>--mutating</dark_red> also runs scenarios that change real "
                    + "players and data, such as their prefixes, permissions and groups, spawns characters and holograms next to a "
                    + "player, and adds entries to block logs. They undo their changes afterwards, but a failed cleanup can leave "
                    + "changes behind, so check the report");
        sender.sendRichMessage("<gray>Running <green><count></green> diagnostic scenario(s) for <green><target>",
                Placeholder.unparsed("count", String.valueOf(count)),
                Placeholder.unparsed("target", target));
        final var player = sender instanceof final Player requester ? requester.getUniqueId() : null;
        plugin.run(selection, mutating, new CommandSink(sender, mutating), player).onExit(exit -> {
            if (!(exit instanceof Exit.Failure<?>(final var cause)) || cause.kind() == Cause.Kind.INTERRUPTION) return;
            sender.sendRichMessage("<red>The diagnostics could not be completed: <dark_red><reason>",
                    Placeholder.unparsed("reason", String.valueOf(cause.error().getMessage())));
            plugin.getComponentLogger().error("The diagnostics run for {} could not be completed", sender.getName(), cause.error());
        });
        return Command.SINGLE_SUCCESS;
    }

    @FunctionalInterface
    private interface Named {
        int run(CommandContext<CommandSourceStack> context, String name, boolean mutating);
    }
}
