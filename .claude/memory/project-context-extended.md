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
| 2 | system | starts the car towards the pending call [up] | time passes |
| 3 | system | the car reaches the next floor; nothing is pending there, it continues [2, then 3] | time passes |
| 4 | system | the car reaches the next floor; a call is pending there, it stops [4] | time passes |
| 5 | system | opens the doors; the call is served | time passes |
| 6 | person | enters the car | person enters the car |
| 7 | person | selects a destination [2] | person selects a destination |
| 8 | system | closes the doors | time passes |
| 9 | system | starts the car towards the pending destination [down] | time passes |
| 10 | system | the car reaches the next floor; nothing is pending there, it continues [3] | time passes |
| 11 | system | the car reaches the next floor; a destination is pending there, it stops [2] | time passes |
| 12 | system | opens the doors; the destination is served | time passes |
| 13 | person | exits the car | person exits the car |
| 14 | system | closes the doors | time passes |

**Postcondition:** the person stands on the destination floor; the car is stopped there
with its doors closed; nothing is pending.

- Steps 3 and 10 repeat once per floor passed, and not at all between adjacent floors.
- Each system step is one transition, applied by one run of "time passes".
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
- An interaction which writes: literals to model objects, one `txOps.doInTransaction`
  block with the write set and nothing else, then one presentation as the next statement.
- No interaction asserts its actor (`design-notes.md` §No security, one browser tab).

## Web adapter

- One controller method calls one interaction and answers nothing about its outcome.
- `OpenEmitter` holds the one emitter. `open()` replaces and completes the previous one.
  `send(...)` never throws: with no emitter, or a dead one, the event is dropped and
  logged. A presenter therefore never throws back into a use case.
- The interaction of `GET /elevator/events` runs before the controller returns the
  emitter. `SseEmitter` keeps what is sent early and writes it, in order, when the
  response starts.
- The presenter is a singleton. It maps model objects to one small `@Value` class per
  event, serialised as JSON. Events are named in kebab case after the fact they state.
- No event is named `error`: an `EventSource` raises `error` itself when its connection
  fails, and a listener could not tell the two apart.
- The page lights a call button only on `snapshot` or `call-pending`, never on the click.
- The page closes its stream on `pagehide`. Otherwise the browser aborts it on unload and
  reports it in the console as interrupted. A page restored from the back/forward cache
  reloads itself, since its stream is closed.
- The SVG draws each floor in its own coordinates (origin at the left end of its floor
  line, 100 units per floor). The car's group sits inside a group clipped to the shaft.

## Persistence adapter

- `pending_call`: one row per pending call, the floor as primary key.
- `PendingCallRepository.insertIfAbsent` is an annotated `insert ... on conflict do
  nothing`. `save()` cannot be used: the key is always set, so Spring Data JDBC would
  issue an update.
- A read wraps both the framework's fault and a row which does not make a valid model
  object into `PersistenceOperationsError`.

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
- An `*IT` which writes is `@Transactional` at class level, so each test is rolled back.
  MockMvc handles a request on the test's thread, so an interaction's transaction joins
  the test's. `JdbcPersistenceGatewayAdapterIT.noCallIsPendingAtFirst` relies on it.
- Use case tests mock every port and stub the transaction port through
  `TransactionPortStubs.runActionsInline`, which runs the action inline like the adapter.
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
