# elevator: project context (extended)

> **Charter — deep reference for current facts, recipes, conventions.**
> This file owns the **on-demand deep reference** for what exists today: domain
> model overview, use-case inventory, infrastructure adapters, persistence /
> security / frontend / test specifics, code conventions (Lombok shape, mapper
> wiring, naming patterns), end-to-end recipes, and recorded methodology
> deviations.
>
> - Update when a convention changes, a pattern is added, a new adapter family
>   appears, or a recipe needs revising.
> - Facts only. Rationale ("why we chose X over Y") belongs in `design-notes.md`.
> - Quick-reference one-liners belong in `project-context.md`, not here.

## Use case: PersonTakesElevatorRide

Agreed. Step 1 is implemented, with "person walks up to the elevator". The example in
brackets: the person is on floor 4, the car at floor 1, the destination is floor 2.

**Precondition:** the person stands on a floor; the car is stopped at another floor with
its doors closed; nothing is pending.

| # | Actor | Step | Carried out by |
|---|---|---|---|
| 1 | person | calls the elevator from their floor [4] | person calls the elevator |
| 2 | system | starts the car towards the pending call [up] | clock ticks |
| 3 | system | the car reaches the next floor; nothing is pending there, it continues [2, then 3] | clock ticks |
| 4 | system | the car reaches the next floor; a call is pending there, it stops [4] | clock ticks |
| 5 | system | opens the doors; the call is served | clock ticks |
| 6 | person | enters the car | person enters the car |
| 7 | person | selects a destination [2] | person selects a destination |
| 8 | system | closes the doors | clock ticks |
| 9 | system | starts the car towards the pending destination [down] | clock ticks |
| 10 | system | the car reaches the next floor; nothing is pending there, it continues [3] | clock ticks |
| 11 | system | the car reaches the next floor; a destination is pending there, it stops [2] | clock ticks |
| 12 | system | opens the doors; the destination is served | clock ticks |
| 13 | person | exits the car | person exits the car |
| 14 | system | closes the doors | clock ticks |

**Postcondition:** the person stands on the destination floor; the car is stopped there
with its doors closed; nothing is pending.

- Steps 3 and 10 repeat once per floor passed, and not at all between adjacent floors.
- Each system step is one transition, applied by one run of "clock ticks".
- "Person walks up to the elevator" is not a step: it presents the current state when the
  page opens.
- Extensions are not agreed yet (`design-notes.md` §Open questions).

## Conventions

- Value and data classes use Lombok (`@Value`, `@Builder` on the constructor), never
  Java records.
- Line endings are LF (`.gitattributes`), except Windows scripts. A new binary file type
  needs its own `binary` line there before the first such file is added.
- A use case is a prototype bean of `UseCaseConfig`, typed as its input port. A controller
  holds an `ObjectProvider` of it and takes a new instance per request.
- An interaction which writes: literals to model objects, a load of the elevator, one
  method of it, one `txOps.doInTransactionWithResult` block with the save and nothing
  else, then one presentation as the next statement.
- The block returns an outcome type which is private to the interaction: a sealed
  interface nested in the use case, with a `@Value` class for the commit, which carries
  the elevator as stored, and a one-constant enum for the loss.
- The gateway returns the elevator as stored from a save. The presenter is given that
  one, never the one which was passed to the save: only the stored one has the new
  version.
- "Person calls the elevator" attempts a call three times (`CALL_ATTEMPTS`), each attempt
  with a fresh load, then presents `presentCallNotRegistered`. A call which is pending
  already opens no transaction.
- `Elevator` has no identity. It is equal by state, the version excluded.
- No interaction asserts its actor (`design-notes.md` §No security, one browser tab).

## Web adapter

- One controller method calls one interaction and answers nothing about its outcome.
- `OpenEmitter` holds the one emitter. `open()` replaces and completes the previous one.
  `send(...)` never throws: with no emitter, or a dead one, the event is dropped and
  logged. A presenter therefore never throws back into a use case.
- The interaction of `GET /elevator/events` runs before the controller returns the
  emitter. `SseEmitter` keeps what is sent early and writes it, in order, when the
  response starts.
- The presenter is a singleton. Every event about the elevator carries the same data,
  `ElevatorEvent`: the whole elevator and its version, serialised as JSON. Only `failure`
  differs: it carries a message (`FailureEvent`). Events are named in kebab case after the
  fact they state.
- No event is named `error`: an `EventSource` raises `error` itself when its connection
  fails, and a listener could not tell the two apart.
- The page has one function which draws, `draw(elevator)`. It ignores a state whose
  version is not above the highest one drawn, lights exactly the pending calls and places
  the car at its floor. Nothing is drawn on a click.
- The highest version drawn is set back to 0 on the `open` event of the `EventSource`,
  which the browser also raises when it reconnects by itself.
- The page closes its stream on `pagehide`. Otherwise the browser aborts it on unload and
  reports it in the console as interrupted. A page restored from the back/forward cache
  reloads itself, since its stream is closed.
- The SVG draws each floor in its own coordinates (origin at the left end of its floor
  line, 100 units per floor). The car's group sits inside a group clipped to the shaft. It
  is drawn at floor 1, and the script moves it with `translateY`, 100 units per floor.

## Persistence adapter

- `elevator`: one row, `id` 1 by a check constraint, with `version`, `car_floor` and
  `pending_calls`, an `integer[]` which a check keeps within the five floors. The mapper
  writes the floors in ascending order.
- `ElevatorDbEntity` carries `@Version` on a primitive `long`. Spring Data JDBC takes a
  version of 0 for a row which is not stored yet and inserts it, so the migration seeds
  the row at version 1. An `Elevator` built in a test without a version must not be
  saved through the real gateway.
- The entity is a `@Value` class. The framework sets the new version through the
  `@With` wither of that field. MapStruct takes the wither for a setter, hence the
  ignored target `withVersion` in `PersistenceMapper`.
- `saveElevator` catches the framework's `OptimisticLockingFailureException` first and
  raises `OptimisticLockingError`. The broad catch after it would otherwise wrap the
  conflict as a fault of the store.
- A read wraps the framework's fault, a row which does not make a valid model object and
  a missing row into `PersistenceOperationsError`.

## Transaction adapter

- One method, `doInTransactionWithResult(action, onLockDetected)`. It catches
  `OptimisticLockingError` outside the `TransactionTemplate`, so after the rollback, and
  returns the caller's loss value.
- It refuses to run inside an active transaction (`TransactionOperationsError`) and
  without a loss value (`NullPointerException`).
- `OptimisticLockingError` is in `core.port.concurrency`, which both ports use and neither
  owns.

## Database

- **Development database**: `docker-compose.yaml`, service `db`, container `elevator-db`,
  named volume `postgres-data`. `spring.datasource.*` in `application.yaml` points at it.
- **Read-only role**: `.claude/init-pg-readonly.sql` is mounted into the container's init
  directory and creates `claude_readonly`. It runs only when the data volume is empty: a
  change to the script needs the volume recreated (`docker compose down -v`).
- **MCP**: `.mcp.json` declares the `postgres` server with that role, for reading the
  schema only.
- **Flyway** migrates at startup. Versions are `V<major>.<minor>`: a new slice takes a new
  major number.

## Tests

- A class named `*Test` runs in the `test` phase and needs no Docker. A class named `*IT`
  runs in the `verify` phase and starts the application context.
- Every `@SpringBootTest` class is an `*IT` and extends `AbstractPostgresIT`, which owns
  one throwaway PostgreSQL container for the whole run. Its image tag follows
  `docker-compose.yaml`.
- `PersistenceSetupIT` pins the setup: the datasource is PostgreSQL and Flyway has nothing
  pending. It also covers the start of the context.
- An `*IT` which calls the gateway alone is `@Transactional` at class level, so each test
  is rolled back (`JdbcPersistenceGatewayAdapterIT`).
- An `*IT` in which a transaction block runs cannot be `@Transactional`: the block refuses
  to join the test's transaction. It extends `AbstractCommittingIT`, commits, and the
  base class puts the row back after each test (`ElevatorControllerIT`,
  `SpringTransactionAdapterIT`).
- `ElevatorControllerIT` holds the real gateway under `@MockitoSpyBean`. A test makes a
  call lose a version conflict by having the spy save somebody else's call after a load
  of the interaction, before the load returns. The conflict is then reported by
  PostgreSQL. The answer is stubbed after the stream is opened: opening it loads too.
- The same class reads events as name and JSON data (`SentEvent`) and asserts on fields
  with JsonPath, not on the text of the JSON.
- Use case tests mock every port and stub the transaction port through
  `TransactionPortStubs.runActionsInline`, which runs the action inline like the adapter
  and returns the loss value when the action raises `OptimisticLockingError`.
- Not covered by a test: that `V2.0` carries over the calls which were pending, and the
  version check of the page.
- `ElevatorControllerIT` reads the events from the response of the opening request:
  `mockMvc.perform(get("/elevator/events"))`, `request().asyncStarted()`, then
  `getResponse().getContentAsString()` after each further request.
- `walkingUpToTheElevatorSendsTheSnapshot...` pins the early-send behaviour of
  `SseEmitter` on the framework version in use.

## Architecture test

- When a rule is added, prove that it bites: add a throwaway class which violates it, see
  the failure, then delete the source *and* its `.class` under `target/classes`.

## Recipe: leak scan before publishing

Everything Git would publish is scanned, not only `.claude/`. The fragments below are
generic; replace each `<placeholder>` when running the command. Never write the real
strings into a tracked file: the ready-to-run command is in `CLAUDE.local.md`.

```bash
git ls-files -co --exclude-standard -z | xargs -0 grep -nIiE \
  '\b[A-Z]:[\\/]|/c/|\.jdks|<user name>|<institution>|<internal host>|<internal tool or project>'
git check-ignore CLAUDE.local.md .claude/settings.local.json
git config user.email
```

- The first command lists nothing but this recipe.
- The second prints both paths.
- The third prints the author's public address, never an institutional one: the address
  is published with every commit.
