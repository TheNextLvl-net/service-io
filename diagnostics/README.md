# Diagnostics

Diagnostics check services on a running server. A **scenario** is a named sequence of steps, each one an `Effect` with a deadline.

## Testing the providers on a server

Install ServiceIO-Diagnostics next to ServiceIO. It brings scenarios for every category of services and runs them when you ask for it:

| Command                              | What it tests                            |
| ------------------------------------ | ---------------------------------------- |
| `/service-test`                      | Every provider                           |
| `/service-test <service> [provider]` | The best or the given provider           |
| `/service-test subject <subject>`    | One subject, also those of other plugins |

The scenarios create and delete accounts, groups, holograms and more, so use a test server if you can. Scenarios that change real players or data only run with `--mutating` at the end. The permission is `service.test`.

## Adding scenarios of your plugin

ServiceIO-Diagnostics registers its `Diagnostics` in Bukkit's `ServicesManager`. Compile against `net.thenextlvl.services:diagnostics` and the ServiceIO API, and declare the plugin `ServiceIO-Diagnostics` as an optional dependency that loads before yours:

```java
private Registration registration;

@Override
public void onEnable() {
    if (getServer().getPluginManager().isPluginEnabled("ServiceIO-Diagnostics")) registration = Scenarios.register(this);
}

@Override
public void onDisable() {
    if (registration != null) registration.unregister();
}
```

`Scenarios` is a class of yours that calls `getServicesManager().load(Diagnostics.class).register(...)`. Keep it separate, since the classes only exist if the plugin is installed. Choose a subject that names your plugin or provider.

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

  Runs only execute mutating scenarios if they are told to.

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

A scenario must be able to run again and again without leaving a trace or changing its own outcome:

- Create disposable state under random ids, and check first that nothing exists for them.
- Remove everything in keyed cleanup steps, and add a last cleanup step that checks that it is really gone.
- Never touch real data in a `readOnly()` or `selfCleaning()` scenario.
- Keep messages free of random values on success. Two runs of an idempotent scenario should have equal `report.normalized()` reports. That is easy to assert in a unit test against a fake service.

## Running

```java
Diagnostics diagnostics = Diagnostics.create();
diagnostics.addSink(ReportSink.logging(System.getLogger("ServiceIO")));

// including mutating scenarios, with an extra sink for the command sender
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
