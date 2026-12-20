package net.thenextlvl.service.plugin.diagnostics;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.thenextlvl.diagnostics.Diagnostics;
import net.thenextlvl.diagnostics.Report;
import net.thenextlvl.diagnostics.ReportSink;
import net.thenextlvl.diagnostics.Status;
import net.thenextlvl.i18n.ComponentBundle;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Remembers the latest report of each scenario and tells administrators with {@value #PERMISSION} about the problems
 * when they join.
 */
public final class ProblemNotifier implements ReportSink, Listener {
    /**
     * The permission to be told about problems on join.
     */
    public static final String PERMISSION = "service.diagnostics.notify";
    private static final int SHOWN = 5;

    private final Map<ScenarioId, Report> latest = new ConcurrentHashMap<>();
    private final Diagnostics diagnostics;
    private final ComponentBundle bundle;

    ProblemNotifier(final Diagnostics diagnostics, final ComponentBundle bundle) {
        this.diagnostics = diagnostics;
        this.bundle = bundle;
    }

    /**
     * Skipped reports say nothing about the scenario, so they do not replace the report of an earlier run.
     */
    @Override
    public void scenarioFinished(final Report report) {
        if (report.status() == Status.SKIPPED) return;
        latest.put(new ScenarioId(report.subject(), report.scenario()), report.normalized());
    }

    /**
     * Returns the latest problem of every scenario that is still registered, most severe first.
     *
     * @return the problems
     */
    public List<Report> problems() {
        final var registered = diagnostics.scenarios().stream()
                .map(scenario -> new ScenarioId(scenario.subject(), scenario.name()))
                .toList();
        latest.keySet().retainAll(registered);
        return latest.values().stream()
                .filter(Report::isProblem)
                .sorted(Comparator.comparing(Report::status).reversed()
                        .thenComparing(Report::subject)
                        .thenComparing(Report::scenario))
                .toList();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(final PlayerJoinEvent event) {
        final var player = event.getPlayer();
        if (!player.hasPermission(PERMISSION)) return;
        final var problems = problems();
        if (problems.isEmpty()) return;
        bundle.sendMessage(player, "service.diagnostics.notify.header",
                Placeholder.parsed("count", String.valueOf(problems.size())));
        problems.stream().limit(SHOWN).forEach(report -> bundle.sendMessage(player, "service.diagnostics.notify.problem",
                Placeholder.unparsed("subject", report.subject()),
                Placeholder.unparsed("scenario", report.scenario()),
                Placeholder.component("status", Messages.status(bundle, player, report.status())),
                Placeholder.unparsed("message", Objects.requireNonNullElse(report.message(), ""))));
        if (problems.size() > SHOWN) bundle.sendMessage(player, "service.diagnostics.notify.more",
                Placeholder.parsed("count", String.valueOf(problems.size() - SHOWN)));
        bundle.sendMessage(player, "service.diagnostics.notify.hint");
    }

    private record ScenarioId(String subject, String scenario) {
    }
}
