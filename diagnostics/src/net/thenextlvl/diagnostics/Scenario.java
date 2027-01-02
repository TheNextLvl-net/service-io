package net.thenextlvl.diagnostics;

import dev.nonswag.effect.Effect;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.Unmodifiable;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A named, described sequence of steps that checks one aspect of a subject, such as the account lifecycle of an
 * economy provider. Scenarios are immutable; build one with {@link #builder(String, String)} and register it with
 * {@link Diagnostics#register(Scenario)}.
 * <p>
 * A run of a scenario evaluates its {@link Requirement requirements}, runs its setup and test steps in order until
 * one does not pass, and then always runs its cleanup steps. Every step must finish within its deadline, the setup
 * and test steps together within the scenario's {@link #deadline()}, and the cleanup steps together within the
 * {@link #cleanupDeadline()}.
 *
 * @since 3.0.0
 */
public final class Scenario {
    /**
     * The deadline of a step that does not declare one: 30 seconds.
     *
     * @since 3.0.0
     */
    public static final Duration DEFAULT_STEP_DEADLINE = Duration.ofSeconds(30);

    private final String subject;
    private final String name;
    private final String description;
    private final Impact impact;
    private final List<Requirement<?>> requirements;
    private final List<Step> setup;
    private final List<Step> steps;
    private final List<Step> cleanup;
    private final Duration deadline;
    private final Duration cleanupDeadline;
    private final @Nullable Duration declaredDeadline;
    private final @Nullable Duration declaredCleanupDeadline;
    private final Duration stepDeadline;
    private final List<Step> declaredSteps;

    private Scenario(final Builder builder, final Impact impact) {
        this.subject = builder.subject;
        this.name = builder.name;
        this.description = builder.description;
        this.impact = impact;
        this.requirements = List.copyOf(builder.requirements);
        final var stepDeadline = builder.stepDeadline;
        final List<Step> resolved = builder.steps.stream()
                .map(step -> step.declaredDeadline() != null ? step : step.withDeadline(stepDeadline))
                .toList();
        this.setup = resolved.stream().filter(step -> step.phase() == Phase.SETUP).toList();
        this.steps = resolved.stream().filter(step -> step.phase() == Phase.TEST).toList();
        this.cleanup = resolved.stream().filter(step -> step.phase() == Phase.CLEANUP).toList();
        this.deadline = builder.deadline != null ? builder.deadline
                : sum(setup).plus(sum(steps));
        this.cleanupDeadline = builder.cleanupDeadline != null ? builder.cleanupDeadline : sum(cleanup);
        this.declaredDeadline = builder.deadline;
        this.declaredCleanupDeadline = builder.cleanupDeadline;
        this.stepDeadline = stepDeadline;
        this.declaredSteps = List.copyOf(builder.steps);
    }

    private static Duration sum(final List<Step> steps) {
        return steps.stream().map(Step::deadline).reduce(Duration.ZERO, Duration::plus);
    }

    /**
     * Starts building a scenario.
     *
     * @param subject what the scenario checks, used to group scenarios; scenarios of the same subject never run at
     *                the same time. For example {@code "economy: SomeEconomy"}
     * @param name    the name of the scenario, unique within its subject, such as {@code "account lifecycle"}
     * @return a new builder
     * @since 3.0.0
     */
    @Contract(value = "_, _ -> new", pure = true)
    public static Builder builder(final String subject, final String name) {
        return new Builder(requireText(subject, "subject"), requireText(name, "name"));
    }

    private static String requireText(final String value, final String what) {
        Objects.requireNonNull(value, what);
        if (value.isBlank()) throw new IllegalArgumentException(what + " must not be blank");
        return value;
    }

    /**
     * Returns the subject of the scenario.
     *
     * @return the subject
     * @since 3.0.0
     */
    @Contract(pure = true)
    public String subject() {
        return subject;
    }

    /**
     * Returns the name of the scenario.
     *
     * @return the name
     * @since 3.0.0
     */
    @Contract(pure = true)
    public String name() {
        return name;
    }

    /**
     * Returns what the scenario checks, in a sentence.
     *
     * @return the description, empty if none was given
     * @since 3.0.0
     */
    @Contract(pure = true)
    public String description() {
        return description;
    }

    /**
     * Returns what the scenario does to the data of its subject.
     *
     * @return the impact
     * @since 3.0.0
     */
    @Contract(pure = true)
    public Impact impact() {
        return impact;
    }

    /**
     * Returns the preconditions evaluated before the setup.
     *
     * @return the requirements, in order
     * @since 3.0.0
     */
    @Contract(pure = true)
    public @Unmodifiable List<Requirement<?>> requirements() {
        return requirements;
    }

    /**
     * Returns the steps of a phase.
     *
     * @param phase {@link Phase#SETUP}, {@link Phase#TEST} or {@link Phase#CLEANUP}
     * @return the steps, in order; empty for {@link Phase#REQUIREMENT}
     * @since 3.0.0
     */
    @Contract(pure = true)
    public @Unmodifiable List<Step> steps(final Phase phase) {
        return switch (phase) {
            case REQUIREMENT -> List.of();
            case SETUP -> setup;
            case TEST -> steps;
            case CLEANUP -> cleanup;
        };
    }

    /**
     * Returns how long the setup and test steps may take together.
     *
     * @return the deadline; by default the sum of their step deadlines
     * @since 3.0.0
     */
    @Contract(pure = true)
    public Duration deadline() {
        return deadline;
    }

    /**
     * Returns how long the cleanup steps may take together.
     *
     * @return the deadline; by default the sum of their step deadlines
     * @since 3.0.0
     */
    @Contract(pure = true)
    public Duration cleanupDeadline() {
        return cleanupDeadline;
    }

    /**
     * Returns a builder with everything this scenario declares, to derive variants, for example one per provider.
     *
     * @return a new builder
     * @since 3.0.0
     */
    @Contract(value = "-> new", pure = true)
    public Builder toBuilder() {
        return new Builder(subject, name, description, impact, requirements, declaredSteps, stepDeadline,
                declaredDeadline, declaredCleanupDeadline);
    }

    @Override
    @Contract(pure = true)
    public String toString() {
        return "Scenario[" + subject + " / " + name + "]";
    }

    /**
     * Builds a {@link Scenario}. Builders are immutable: every method returns a new builder, so a builder can be
     * shared as a template.
     *
     * <pre>{@code
     * Scenario.builder("economy: " + provider, "balance lookup")
     *         .description("Loads the balance of a random account")
     *         .readOnly()
     *         .step("load balance", scope -> economy.balance(UUID.randomUUID()))
     *         .within(Duration.ofSeconds(5))
     *         .build();
     * }</pre>
     *
     * @since 3.0.0
     */
    public static final class Builder {
        private final String subject;
        private final String name;
        private final String description;
        private final @Nullable Impact impact;
        private final List<Requirement<?>> requirements;
        private final List<Step> steps;
        private final Duration stepDeadline;
        private final @Nullable Duration deadline;
        private final @Nullable Duration cleanupDeadline;

        private Builder(final String subject, final String name) {
            this(subject, name, "", null, List.of(), List.of(), DEFAULT_STEP_DEADLINE, null, null);
        }

        private Builder(
                final String subject, final String name, final String description, @Nullable final Impact impact,
                final List<Requirement<?>> requirements, final List<Step> steps, final Duration stepDeadline,
                @Nullable final Duration deadline, @Nullable final Duration cleanupDeadline
        ) {
            this.subject = subject;
            this.name = name;
            this.description = description;
            this.impact = impact;
            this.requirements = List.copyOf(requirements);
            this.steps = List.copyOf(steps);
            this.stepDeadline = stepDeadline;
            this.deadline = deadline;
            this.cleanupDeadline = cleanupDeadline;
        }

        /**
         * Sets the subject, for example to reuse a template for another provider.
         *
         * @param subject what the scenario checks
         * @return a new builder
         * @since 3.0.0
         */
        @Contract(value = "_ -> new", pure = true)
        public Builder subject(final String subject) {
            return new Builder(requireText(subject, "subject"), name, description, impact, requirements, steps,
                    stepDeadline, deadline, cleanupDeadline);
        }

        /**
         * Sets what the scenario checks, in a sentence.
         *
         * @param description the description
         * @return a new builder
         * @since 3.0.0
         */
        @Contract(value = "_ -> new", pure = true)
        public Builder description(final String description) {
            return new Builder(subject, name, Objects.requireNonNull(description, "description"), impact, requirements,
                    steps, stepDeadline, deadline, cleanupDeadline);
        }

        /**
         * Declares what the scenario does to the data of its subject. Every scenario must declare its impact.
         *
         * @param impact the impact
         * @return a new builder
         * @since 3.0.0
         */
        @Contract(value = "_ -> new", pure = true)
        public Builder impact(final Impact impact) {
            return new Builder(subject, name, description, Objects.requireNonNull(impact, "impact"), requirements,
                    steps, stepDeadline, deadline, cleanupDeadline);
        }

        /**
         * Declares that the scenario only reads, like {@code impact(Impact.READ_ONLY)}.
         *
         * @return a new builder
         * @since 3.0.0
         */
        @Contract(value = "-> new", pure = true)
        public Builder readOnly() {
            return impact(Impact.READ_ONLY);
        }

        /**
         * Declares that the scenario creates disposable state and removes it in its cleanup, like
         * {@code impact(Impact.SELF_CLEANING)}.
         *
         * @return a new builder
         * @since 3.0.0
         */
        @Contract(value = "-> new", pure = true)
        public Builder selfCleaning() {
            return impact(Impact.SELF_CLEANING);
        }

        /**
         * Declares that the scenario touches real data and must only run on explicit request, like
         * {@code impact(Impact.MUTATING)}.
         *
         * @return a new builder
         * @since 3.0.0
         */
        @Contract(value = "-> new", pure = true)
        public Builder mutating() {
            return impact(Impact.MUTATING);
        }

        /**
         * Adds a precondition. The scenario is skipped if it is not met.
         *
         * @param requirement the requirement
         * @return a new builder
         * @since 3.0.0
         */
        @Contract(value = "_ -> new", pure = true)
        public Builder requires(final Requirement<?> requirement) {
            final var more = new ArrayList<>(requirements);
            more.add(Objects.requireNonNull(requirement, "requirement"));
            return new Builder(
                    subject, name, description, impact, more, steps, stepDeadline, deadline, cleanupDeadline
            );
        }

        /**
         * Adds a setup step, which prepares what the test steps need.
         *
         * @param name   the name of the step
         * @param action the work of the step
         * @return a new builder
         * @since 3.0.0
         */
        @Contract(value = "_, _ -> new", pure = true)
        public Builder setup(final String name, final StepAction<?> action) {
            return add(new Step(requireText(name, "name"), Phase.SETUP, null, null, null, action));
        }

        /**
         * Adds a setup step whose value is stored under a key for later steps.
         *
         * @param name   the name of the step
         * @param key    where to store the value; a step that produces {@code null} fails
         * @param action the work of the step
         * @param <T>    the type of the value
         * @return a new builder
         * @since 3.0.0
         */
        @Contract(value = "_, _, _ -> new", pure = true)
        public <T> Builder setup(final String name, final Key<T> key, final StepAction<? extends T> action) {
            return add(new Step(
                    requireText(name, "name"), Phase.SETUP, null, Objects.requireNonNull(key, "key"), null, action
            ));
        }

        /**
         * Adds a test step.
         *
         * @param name   the name of the step
         * @param action the work of the step
         * @return a new builder
         * @since 3.0.0
         */
        @Contract(value = "_, _ -> new", pure = true)
        public Builder step(final String name, final StepAction<?> action) {
            return add(new Step(requireText(name, "name"), Phase.TEST, null, null, null, action));
        }

        /**
         * Adds a test step whose value is stored under a key for later steps.
         *
         * @param name   the name of the step
         * @param key    where to store the value; a step that produces {@code null} fails
         * @param action the work of the step
         * @param <T>    the type of the value
         * @return a new builder
         * @since 3.0.0
         */
        @Contract(value = "_, _, _ -> new", pure = true)
        public <T> Builder step(final String name, final Key<T> key, final StepAction<? extends T> action) {
            return add(new Step(
                    requireText(name, "name"), Phase.TEST, null, Objects.requireNonNull(key, "key"), null, action
            ));
        }

        /**
         * Adds a test step without an effect of its own, which runs on an async worker.
         *
         * @param name  the name of the step
         * @param check the check
         * @return a new builder
         * @since 3.0.0
         */
        @Contract(value = "_, _ -> new", pure = true)
        public Builder check(final String name, final Check check) {
            Objects.requireNonNull(check, "check");
            return step(name, scope -> Effect.run(() -> check.run(scope)));
        }

        /**
         * Adds a cleanup step. Cleanup steps always run after the setup and test steps, even after a failure or a
         * timeout, and each one runs even if an earlier one failed. They must cope with state that was never
         * created; prefer {@link #cleanup(String, Key, CleanupAction)}.
         *
         * @param name   the name of the step
         * @param action the work of the step
         * @return a new builder
         * @since 3.0.0
         */
        @Contract(value = "_, _ -> new", pure = true)
        public Builder cleanup(final String name, final StepAction<?> action) {
            return add(new Step(requireText(name, "name"), Phase.CLEANUP, null, null, null, action));
        }

        /**
         * Adds a cleanup step for a value an earlier step stored under a key. If nothing was stored, there is nothing
         * to clean up and the step is skipped.
         *
         * @param name   the name of the step
         * @param key    the key of the value to clean up
         * @param action removes it
         * @param <T>    the type of the value
         * @return a new builder
         * @since 3.0.0
         */
        @Contract(value = "_, _, _ -> new", pure = true)
        public <T> Builder cleanup(final String name, final Key<T> key, final CleanupAction<? super T> action) {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(action, "action");
            return add(new Step(requireText(name, "name"), Phase.CLEANUP, null, null, key,
                    scope -> action.run(scope.get(key))));
        }

        /**
         * Sets the deadline of the step added last.
         *
         * @param deadline how long that step may take
         * @return a new builder
         * @throws IllegalStateException if no step was added yet
         * @since 3.0.0
         */
        @Contract(value = "_ -> new", pure = true)
        public Builder within(final Duration deadline) {
            requirePositive(deadline);
            if (steps.isEmpty())
                throw new IllegalStateException("within() applies to the step added last, but there is none");
            final var changed = new ArrayList<>(steps);
            changed.set(changed.size() - 1, changed.getLast().withDeadline(deadline));
            return new Builder(subject, name, description, impact, requirements, changed, stepDeadline,
                    this.deadline, cleanupDeadline);
        }

        /**
         * Runs the step added last only if a condition holds when it is the step's turn, for example a feature
         * of the provider. Otherwise the step is {@link Status#SKIPPED skipped} with the reason, and the scenario
         * goes on with the next step. A condition that throws fails the step.
         *
         * <pre>{@code
         * .step("group membership", scope -> joinGroup(scope.get(USER)))
         * .onlyIf(scope -> controller.hasFeature(Groups.class), "the provider has no groups")
         * }</pre>
         *
         * @param condition whether the step runs
         * @param reason    why the step is skipped otherwise
         * @return a new builder
         * @throws IllegalStateException if no step was added yet
         * @since 3.0.0
         */
        @Contract(value = "_, _ -> new", pure = true)
        public Builder onlyIf(final StepCondition condition, final String reason) {
            Objects.requireNonNull(condition, "condition");
            requireText(reason, "reason");
            if (steps.isEmpty())
                throw new IllegalStateException("onlyIf() applies to the step added last, but there is none");
            final var changed = new ArrayList<>(steps);
            changed.set(changed.size() - 1, changed.getLast().withCondition(condition, reason));
            return new Builder(subject, name, description, impact, requirements, changed, stepDeadline,
                    deadline, cleanupDeadline);
        }

        /**
         * Sets the deadline of steps that do not set their own with {@link #within(Duration)}. Defaults to
         * {@link #DEFAULT_STEP_DEADLINE}.
         *
         * @param deadline how long each of those steps may take
         * @return a new builder
         * @since 3.0.0
         */
        @Contract(value = "_ -> new", pure = true)
        public Builder stepDeadline(final Duration deadline) {
            requirePositive(deadline);
            return new Builder(subject, name, description, impact, requirements, steps, deadline, this.deadline,
                    cleanupDeadline);
        }

        /**
         * Sets how long the setup and test steps may take together. Defaults to the sum of their deadlines.
         *
         * @param deadline the deadline
         * @return a new builder
         * @since 3.0.0
         */
        @Contract(value = "_ -> new", pure = true)
        public Builder deadline(final Duration deadline) {
            requirePositive(deadline);
            return new Builder(subject, name, description, impact, requirements, steps, stepDeadline, deadline,
                    cleanupDeadline);
        }

        /**
         * Sets how long the cleanup steps may take together. Defaults to the sum of their deadlines.
         *
         * @param deadline the deadline
         * @return a new builder
         * @since 3.0.0
         */
        @Contract(value = "_ -> new", pure = true)
        public Builder cleanupDeadline(final Duration deadline) {
            requirePositive(deadline);
            return new Builder(subject, name, description, impact, requirements, steps, stepDeadline, this.deadline,
                    deadline);
        }

        /**
         * Builds the scenario.
         *
         * @return a new scenario
         * @throws IllegalStateException if no impact was declared, there is no setup or test step, or a
         *                               {@link Impact#SELF_CLEANING self-cleaning} scenario has no cleanup step
         * @since 3.0.0
         */
        @Contract(value = "-> new", pure = true)
        public Scenario build() {
            final var declared = impact;
            if (declared == null) throw new IllegalStateException("Scenario '" + name
                    + "' must declare its impact: readOnly(), selfCleaning() or mutating()");
            if (steps.stream().noneMatch(step -> step.phase() != Phase.CLEANUP)) {
                throw new IllegalStateException("Scenario '" + name + "' has no setup or test step");
            }
            if (declared == Impact.SELF_CLEANING && steps.stream().noneMatch(step -> step.phase() == Phase.CLEANUP)) {
                throw new IllegalStateException("Self-cleaning scenario '" + name + "' has no cleanup step");
            }
            return new Scenario(this, declared);
        }

        private Builder add(final Step step) {
            final var more = new ArrayList<>(steps);
            more.add(step);
            return new Builder(subject, name, description, impact, requirements, more, stepDeadline, deadline,
                    cleanupDeadline);
        }

        private static void requirePositive(final Duration deadline) {
            Objects.requireNonNull(deadline, "deadline");
            if (deadline.isNegative() || deadline.isZero()) {
                throw new IllegalArgumentException("deadline must be positive: " + deadline);
            }
        }
    }
}
