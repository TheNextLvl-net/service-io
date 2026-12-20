package net.thenextlvl.service.plugin.commands;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.thenextlvl.service.Controller;
import net.thenextlvl.service.plugin.ServicePlugin;
import net.thenextlvl.service.plugin.commands.arguments.ControllerArgumentType;
import net.thenextlvl.service.plugin.commands.brigadier.BrigadierCommand;
import net.thenextlvl.service.plugin.converter.ConversionReport;
import net.thenextlvl.service.plugin.converter.Converter;
import net.thenextlvl.service.plugin.converter.Converters;
import org.bukkit.command.CommandSender;

import java.text.DecimalFormat;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

final class ServiceConvertCommand extends BrigadierCommand {
    private static final int MAX_DETAILS = 5;

    private final AtomicBoolean conversionRunning = new AtomicBoolean(false);

    private ServiceConvertCommand(final ServicePlugin plugin) {
        super(plugin, "convert", "service.convert");
    }

    public static LiteralArgumentBuilder<CommandSourceStack> create(final ServicePlugin plugin) {
        final var command = new ServiceConvertCommand(plugin);
        return command.create()
                .then(command.converter("banks", Converters.banks()))
                .then(command.converter("characters", Converters.characters()))
                .then(command.converter("chat", Converters.chat()))
                .then(command.converter("economy", Converters.economy()))
                .then(command.converter("groups", Converters.groups()))
                .then(command.converter("holograms", Converters.holograms()))
                .then(command.converter("permissions", Converters.permissions()));
    }

    private <C extends Controller> LiteralArgumentBuilder<CommandSourceStack> converter(final String name, final Converters.Entry<C> entry) {
        return Commands.literal(name).then(converter(entry.type(), entry.factory()));
    }

    private <C extends Controller> ArgumentBuilder<CommandSourceStack, ?> converter(final Class<C> type, final Converters.ConverterFactory<C> factory) {
        return Commands.argument("source", new ControllerArgumentType<>(plugin, type, (c, e) -> true))
                .then(Commands.argument("target", new ControllerArgumentType<>(plugin, type, (context, controller) ->
                                !context.getLastChild().getArgument("source", type).equals(controller)))
                        .executes(context -> convert(context, type, factory)));
    }

    private void report(final CommandSender sender, final ConversionReport report, final String time) {
        final var logger = plugin.getComponentLogger();
        if (report.isBlocked()) {
            final var blockers = report.blockers();
            plugin.bundle().sendMessage(sender, "service.convert.blocked", Placeholder.parsed("count", String.valueOf(blockers.size())));
            blockers.forEach(blocker -> logger.warn("Conversion blocked: {}", blocker));
            details(sender, blockers);
            return;
        }

        final var warnings = report.warnings();
        final var failures = report.failures();
        warnings.forEach(warning -> logger.warn("Conversion warning: {}", warning));
        failures.forEach(failure -> logger.error("Failed to convert {}", failure.item(), failure.cause()));

        final var resolvers = new TagResolver[]{
                Placeholder.parsed("time", time),
                Placeholder.parsed("warnings", String.valueOf(warnings.size())),
                Placeholder.parsed("failures", String.valueOf(failures.size()))
        };
        if (!failures.isEmpty()) {
            plugin.bundle().sendMessage(sender, "service.convert.incomplete", resolvers);
            details(sender, failures.stream().map(failure -> failure.item() + ": " + failure.cause().getMessage()).toList());
        } else if (!warnings.isEmpty()) {
            plugin.bundle().sendMessage(sender, "service.convert.done-warnings", resolvers);
            details(sender, warnings);
        } else plugin.bundle().sendMessage(sender, "service.convert.done", resolvers);
    }

    private void details(final CommandSender sender, final List<String> lines) {
        lines.stream().limit(MAX_DETAILS).forEach(line -> plugin.bundle().sendMessage(sender, "service.convert.detail",
                Placeholder.unparsed("detail", line)));
        if (lines.size() > MAX_DETAILS) plugin.bundle().sendMessage(sender, "service.convert.more",
                Placeholder.parsed("count", String.valueOf(lines.size() - MAX_DETAILS)));
    }

    private <C extends Controller> int convert(final CommandContext<CommandSourceStack> context, final Class<C> type, final Converters.ConverterFactory<C> factory) {
        final var sender = context.getSource().getSender();

        final var source = context.getArgument("source", type);
        final var target = context.getArgument("target", type);

        if (source.equals(target)) {
            plugin.bundle().sendMessage(sender, "service.convert.source-target");
            return 0;
        }

        if (!conversionRunning.compareAndSet(false, true)) {
            plugin.bundle().sendMessage(sender, "service.convert.running");
            return 0;
        }

        plugin.getServer().getAsyncScheduler().runNow(plugin, scheduledTask -> {
            final var now = System.currentTimeMillis();
            Converter<C> converter = null;
            CompletableFuture<Void> conversion;
            try {
                plugin.bundle().sendMessage(sender, "service.convert.start",
                        Placeholder.parsed("source", source.getName()),
                        Placeholder.parsed("target", target.getName()));
                converter = factory.create(plugin, source, target);
                conversion = converter.convert();
            } catch (final Throwable throwable) {
                conversion = CompletableFuture.failedFuture(throwable);
            }
            final var report = converter != null ? converter.report() : null;
            conversion.whenComplete((unused, throwable) -> {
                try {
                    final var time = new DecimalFormat("0.000").format((System.currentTimeMillis() - now) / 1000d);
                    if (throwable != null || report == null) {
                        plugin.bundle().sendMessage(sender, "service.convert.failed", Placeholder.parsed("time", time));
                        plugin.getComponentLogger().error("Data conversion failed after {} seconds", time, throwable);
                    } else report(sender, report, time);
                } finally {
                    conversionRunning.set(false);
                }
            });
        });
        return Command.SINGLE_SUCCESS;
    }
}
