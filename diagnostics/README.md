# Diagnostics

Diagnostics check services before something goes wrong. A **scenario** is a named sequence of steps, each one an `Effect` with a deadline. ServiceIO runs the safe scenarios in the background, at startup and then at an interval, and runs all of them on request. Every problem reaches the server owner: a failed or timed-out step, a skipped run, and above all a cleanup that could not remove what a scenario created. The design and its trade-offs are in [ADR 18](../docs/adr/0018-diagnostics.md); the effect API is explained in the [effect README](../effect/README.md).

## Getting the instance in ServiceIO

ServiceIO creates one `Diagnostics` instance when it is enabled and registers it in Bukkit's `ServicesManager`, the same way it exposes its services. The type comes with the ServiceIO API (`net.thenextlvl:service-io`), which depends on this module. Load it in `onEnable`, after ServiceIO was enabled (declare ServiceIO as a dependency that loads before your plugin), and unregister your scenarios in `onDisable`:

```java
private Registration registration;

@Override
public void onEnable() {
    var diagnostics = getServer().getServicesManager().load(Diagnostics.class);
    if (diagnostics != null) registration = diagnostics.register(lifecycle(bank));
}

@Override
public void onDisable() {
    if (registration != null) registration.unregister();
}
```

ServiceIO runs your scenarios with its own: the background-safe ones in the background, all of them with `/service test`, and `/service test subject <subject>` for one subject. Their problems reach the console and administrators with `service.diagnostics.notify`. Choose a subject that names your plugin or service, such as `"bank: MyBank"`; ServiceIO's own subjects are `<service>: <provider>` for the services it knows, for example `"economy: EssentialsX"`.

## Writing a scenario

Say your plugin provides a bank, and its API looks like this:

```java
interface Bank {
    String name();
    Effect<Optional<BigDecimal>> balance(UUID account);
    Effect<UUID> create(UUID account);
    Effect<BigDecimal> deposit(UUID account, BigDecimal amount);
    Effect<Boolean> delete(UUID account);
}
```

This scenario creates a disposable account, deposits into it, checks the balance and removes the account again:

```java
static final Key<UUID> ID = Key.of("id");
static final Key<UUID> ACCOUNT = Key.of("account");

Scenario lifecycle(Bank bank) {
    return Scenario.builder("economy: " + bank.name(), "account lifecycle")
            .description("Creates a disposable account, deposits into it and deletes it")
            .selfCleaning()
            .setup("pick an unused id", ID, scope -> {
                var id = UUID.randomUUID();
                return bank.balance(id).map(balance -> {
                    Expect.absent(balance, "account for a random id");
                    return id;
                });
            })
            .step("create account", ACCOUNT, scope -> bank.create(scope.get(ID)))
            .step("deposit 10", scope -> bank.deposit(scope.get(ACCOUNT), BigDecimal.TEN))
            .within(Duration.ofSeconds(5))
            .step("balance is 10", scope -> bank.balance(scope.get(ACCOUNT))
                    .map(balance -> Expect.equal(BigDecimal.TEN, Expect.present(balance, "balance"), "balance")))
            .cleanup("delete account", ACCOUNT, id -> bank.delete(id)
                    .tap(deleted -> Expect.that(deleted, "account " + id + " could not be deleted")))
            .cleanup("account is gone", ACCOUNT, id -> bank.balance(id)
                    .tap(balance -> Expect.absent(balance, "account " + id)))
            .build();
}
```

Register it and keep the registration to remove it when your plugin is disabled:

```java
Registration registration = diagnostics.register(lifecycle(bank));
// onDisable
registration.unregister();
```

### The parts

- **Subject and name.** The subject groups scenarios, for example `economy: <provider>`. Scenarios of one subject run one after another, never at the same time. The name is unique within the subject.
- **Impact** must be declared:
  - `readOnly()` only reads.
  - `selfCleaning()` creates disposable state and removes it; it needs at least one cleanup step.
  - `mutating()` touches real data and only runs when someone explicitly asks for it.

  Background runs execute read-only and self-cleaning scenarios only.

- **Steps** run in order. `setup` prepares, `step` checks, and `check` is a step without an effect (`scope -> Expect.that(...)`). A step passes if its effect succeeds in time. The first step that fails or times out ends the scenario, and later steps are reported as not run.
- **Optional steps.** `.onlyIf(scope -> ..., "reason")` after a step runs it only if the condition holds, for example a capability the provider claims. Otherwise the step is `SKIPPED` with the reason and the scenario goes on. A condition that throws fails the step.
- **Deadlines.** Each step gets 30 seconds unless `.within(...)` follows it, or `.stepDeadline(...)` changes the default. The setup and test steps together must finish within `.deadline(...)`, which defaults to the sum of their deadlines. Cleanup has its own `.cleanupDeadline(...)`.
- **Shared state.** `step(name, key, action)` stores the step's value under a `Key`. Later steps read it with `scope.get(key)`, and cleanup reads it with `scope.find(key)`. Each run starts with an empty scope.
- **Cleanup always runs**, after a failure, a timeout, or a cancelled run. Every cleanup step runs, even if an earlier one failed. `cleanup(name, key, action)` only runs if the key was stored, so it never tries to delete an account that was never created. A failed cleanup gives the scenario the status `CLEANUP_FAILED`, the most visible status, because something may have been left behind.
- **Requirements** are preconditions. `.requires(Requirement.when("online player", ..., "no player is online"))` skips the scenario with that reason when the condition is false. `Requirement.present(...)` and `Requirement.of(name, effect)` also provide a value, which steps read with `scope.get(requirement)`.
- **Checks.** `Expect.that`, `equal`, `present`, `absent` and `fail` throw a `CheckFailure` with a readable message. Any other exception also fails the step; unchecked ones are reported as unexpected.

### Where steps run

Every step starts on an async worker. Use `Effect.sync(...)` or `Effect.on(context, ...)` inside a step for work that needs the server thread or an entity's thread. A step that blocks a thread still times out, but it keeps that thread busy until it returns.

### Keeping scenarios idempotent

A scenario must be able to run every few minutes without leaving a trace or changing its own outcome:

- Create disposable state under random ids, and check first that nothing exists for them.
- Remove everything in keyed cleanup steps, and add a last cleanup step that checks that it is really gone.
- Never touch real data in a `readOnly()` or `selfCleaning()` scenario.
- Keep messages free of random values on success. Two runs of an idempotent scenario should have equal `report.normalized()` reports. That is easy to assert in a unit test against a fake service.

## Running

```java
Diagnostics diagnostics = Diagnostics.create();
diagnostics.addSink(ReportSink.logging(System.getLogger("ServiceIO")));

// in the background: 30 seconds after start, then every 30 minutes
Handle<?> background = diagnostics.schedule(
        Schedule.after(Duration.ofSeconds(30)).every(Duration.ofMinutes(30))).runAsync();
background.cancel(); // onDisable

// on request, including mutating scenarios, with an extra sink for the command sender
diagnostics.run(Selection.subject("economy: " + bank.name()), RunOptions.defaults().allowMutating(), senderSink)
        .fork();
```

`RunOptions` sets the parallelism across subjects (4), the deadline of the whole run (5 minutes), the deadline of each requirement (10 seconds) and the highest impact allowed (`SELF_CLEANING`). A run never fails and never hangs: every selected scenario gets a `Report`, including scenarios that never started because the run ran out of time. Each report reaches every sink, and with no sink registered, problems go to the log. `TextFormat` renders reports as plain text:

```
[FAILED] economy: SomeBank / account lifecycle (1.2s): step 'deposit 10' failed: the bank is closed
  passed     setup    pick an unused id (2ms)
  passed     step     create account (12ms)
  failed     step     deposit 10 (3ms): the bank is closed
  skipped    step     balance is 10: not run because an earlier step did not pass
  passed     cleanup  delete account (5ms)
  passed     cleanup  account is gone (1ms)
```
