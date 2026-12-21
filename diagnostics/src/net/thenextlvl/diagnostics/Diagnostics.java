package net.thenextlvl.diagnostics;

import net.thenextlvl.effect.Effect;
import org.jetbrains.annotations.CheckReturnValue;
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.List;
import java.util.Set;

/**
 * The registry of scenarios and report sinks, and the entry point for running them.
 * <p>
 * Runs never fail and never hang: every scenario ends with a {@link Report}, whatever its steps do, and the run
 * ends with a {@link RunReport} at the latest shortly after its deadline plus the longest cleanup. Problems always
 * reach the registered {@link ReportSink sinks}, or the log if there is none.
 *
 * <pre>{@code
 * var diagnostics = Diagnostics.create();
 * diagnostics.addSink(ReportSink.logging(System.getLogger("diagnostics")));
 * diagnostics.register(scenario);
 * diagnostics.schedule(Schedule.after(Duration.ofSeconds(30)).every(Duration.ofMinutes(30))).runAsync();
 * }</pre>
 */
public interface Diagnostics {
    /**
     * Creates an empty registry.
     *
     * @return a new registry
     */
    @Contract(value = "-> new", pure = true)
    static Diagnostics create() {
        return new SimpleDiagnostics();
    }

    /**
     * Registers a scenario. Runs that start afterwards include it if their selection does.
     *
     * @param scenario the scenario
     * @return removes the scenario again
     * @throws IllegalArgumentException if a scenario with the same subject and name is registered
     */
    Registration register(Scenario scenario);

    /**
     * Removes a scenario. Runs that already started still evaluate it.
     *
     * @param scenario the scenario
     * @return whether it was registered
     */
    boolean unregister(Scenario scenario);

    /**
     * Removes every scenario of a subject, for example when a provider is unloaded.
     *
     * @param subject the subject
     * @return how many scenarios were removed
     */
    int unregisterSubject(String subject);

    /**
     * Returns the registered scenarios in registration order.
     *
     * @return a snapshot of the scenarios
     */
    @Contract(pure = true)
    List<Scenario> scenarios();

    /**
     * Returns the registered scenarios a selection selects, in registration order.
     *
     * @param selection the selection
     * @return a snapshot of the selected scenarios
     */
    @Contract(pure = true)
    List<Scenario> scenarios(Selection selection);

    /**
     * Returns the subjects of the registered scenarios in registration order.
     *
     * @return a snapshot of the subjects
     */
    @Contract(pure = true)
    Set<String> subjects();

    /**
     * Adds a sink that receives the reports of every run.
     *
     * @param sink the sink
     * @return removes the sink again
     */
    Registration addSink(ReportSink sink);

    /**
     * Returns an effect that evaluates the selected scenarios with {@link RunOptions#defaults() default options}.
     *
     * @param selection which scenarios to evaluate
     * @return an effect producing the report of the run
     * @see #run(Selection, RunOptions, ReportSink)
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    Effect<RunReport> run(Selection selection);

    /**
     * Returns an effect that evaluates the selected scenarios.
     *
     * @param selection which scenarios to evaluate
     * @param options   how to evaluate them
     * @return an effect producing the report of the run
     * @see #run(Selection, RunOptions, ReportSink)
     */
    @CheckReturnValue
    @Contract(value = "_, _ -> new", pure = true)
    Effect<RunReport> run(Selection selection, RunOptions options);

    /**
     * Returns an effect that evaluates the selected scenarios and also reports to one extra sink, for example the
     * sender of a command.
     * <p>
     * Each run takes a snapshot of the registered scenarios and sinks when it starts. Subjects are evaluated in
     * parallel, up to {@link RunOptions#parallelism()}; the scenarios of one subject run one after another, and a
     * subject another run is evaluating at the same time is skipped. {@link Impact#MUTATING Mutating} scenarios can
     * change state that other subjects share, so they run afterwards, one at a time. Scenarios whose impact exceeds
     * {@link RunOptions#maxImpact()} are skipped. The effect never fails; it is only interrupted if it is cancelled,
     * in which case the running scenarios still clean up and report.
     *
     * @param selection which scenarios to evaluate
     * @param options   how to evaluate them
     * @param sink      an additional sink for this run only
     * @return an effect producing the report of the run
     */
    @CheckReturnValue
    @Contract(value = "_, _, _ -> new", pure = true)
    Effect<RunReport> run(Selection selection, RunOptions options, ReportSink sink);

    /**
     * Returns an effect that evaluates the {@link Selection#backgroundSafe() background-safe} scenarios on a
     * schedule: once after its delay, and again after each interval if it has one, until the effect is cancelled.
     * Mutating scenarios never run this way, whatever the schedule's options allow. Run it with
     * {@code runAsync()} and cancel the handle when the plugin is disabled.
     *
     * @param schedule when to run
     * @return an effect that runs until cancelled, or ends after the single run of a schedule without interval
     */
    @CheckReturnValue
    @Contract(value = "_ -> new", pure = true)
    Effect<@Nullable Void> schedule(Schedule schedule);

    /**
     * Returns the scenarios that are running right now, in any run, including those that are cleaning up.
     *
     * @return a snapshot of the running scenarios
     */
    @Contract(pure = true)
    List<Scenario> running();

    /**
     * Blocks until no scenario is running, at most for {@code timeout}, for example to let cleanups finish before the
     * effect runtime is closed. Cancel the runs first; a cancelled scenario still runs its cleanup.
     * <p>
     * While it waits, steps of the running scenarios that need the context of the calling thread run on the calling
     * thread, so a plugin that waits on the server thread when it is disabled does not block cleanups that need the
     * server thread. Steps that were already queued for that context before the wait started still wait for it.
     *
     * @param timeout how long to wait at most
     * @return the scenarios still running when the time ran out or the calling thread was interrupted; empty if
     * every scenario finished and was reported
     */
    List<Scenario> awaitIdle(Duration timeout);
}
