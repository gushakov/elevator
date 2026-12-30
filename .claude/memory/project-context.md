# elevator: project context (short)

> **Charter — current facts, scannable index.**
> This file owns the **quick-reference** view of the project as it exists *today*:
> stack, top-level package layout, entry points, run/test commands, repo workflow,
> and any short fact tables (glossary, use-case index, profile table, key files)
> that earn their place by being scannable.
>
> - Update when a stack version changes, a new top-level package appears, a use
>   case is added or renamed, or a run/test command changes.
> - Do **not** put rationale, history, or architectural discussion here. Those
>   belong in `design-notes.md`.
> - Do **not** put recipes or long-form conventions here. Those belong in
>   `project-context-extended.md`.
> - Do **not** keep a per-issue changelog or "Recent Changes" log here. Change
>   history is git's job; memory holds the distilled current state. See
>   `session-wrap-up.md` §"Memory is not a changelog".

## What this project is

A public demo of Clean DDD on one use case, *PersonTakesElevatorRide*: an elevator
serves five floors, shown live in the browser.

## Status

The first vertical is implemented end to end, on the `Elevator` aggregate: the page, the
emitter, "person walks up to the elevator" and "person calls the elevator". The elevator
is one row under one version, and every event carries it. Nothing serves a call yet, so a
lit call button stays lit and the car does not move. Next: the second half of "clock
ticks", from the transitions to the moving car (see `design-notes.md` §Order of work).

## Glossary

| Term | Meaning |
|---|---|
| person | the primary actor, whether waiting on a floor or aboard |
| elevator | the system under discussion: car, doors, buttons, control |
| car | the part which moves and carries the person |
| floor | one of the five levels the car serves, numbered 1 to 5 |
| call button | the one button on a floor |
| call | a request, made from a floor, for the car to come there |
| panel | the fixture with the destination buttons, used from inside the car |
| destination button | a numbered button of the panel |
| destination | a request, made from inside the car, to be taken to a floor |
| pending | said of a call or a destination which the car has not served yet |
| clock | the actor which makes time pass for the elevator: it ticks, and it can be read |
| tick | one beat of the clock, which is one run of the scheduled thread |

## Interactions

All of *PersonTakesElevatorRide* (`core.usecase.ride`). The main scenario is in
`project-context-extended.md`.

| Interaction | Initiated by | Passed | Input-port method |
|---|---|---|---|
| person walks up to the elevator | person, on opening the page | nothing | `personWalksUpToElevator()` |
| person calls the elevator | person | a floor | `personCallsElevator(int floor)` |
| person enters the car | person | to be decided | not implemented |
| person selects a destination | person | a floor | not implemented |
| person exits the car | person | to be decided | not implemented |
| clock ticks | the clock, through the scheduled thread | nothing | `clockTicks()`, not implemented |

## Requests and events

| Request | Interaction | Answer |
|---|---|---|
| `GET /elevator/events` | person walks up to the elevator | the event stream |
| `POST /elevator/calls`, parameter `floor` | person calls the elevator | 204, no content |

| Event | Data | Presenter method |
|---|---|---|
| `snapshot` | the elevator | `presentElevatorAsItStands` |
| `call-pending` | the elevator | `presentCallPending` |
| `failure` | `{"message":"..."}` | `presentCallNotRegistered`, `presentInvalidParametersError`, `presentError` |

The elevator is `{"version":7,"carFloor":1,"pendingCalls":[2,4]}`.

## Stack

| Concern | Value |
|---|---|
| Java | 25 |
| Spring Boot | 4.2.1 (`spring-boot-starter-parent`) |
| Build | Maven (no Maven wrapper in the repository) |
| Web | Spring MVC on Tomcat (`spring-boot-starter-webmvc`); `SseEmitter` comes with it, no other SSE dependency |
| UI | plain HTML, SVG, CSS, a little JavaScript; no template engine, no WebJars |
| Lombok | Boot-managed, annotation processor configured |
| Tests | JUnit, `spring-boot-starter-webmvc-test` (MockMvc), ArchUnit 1.5.1, Testcontainers (PostgreSQL) for `*IT` |
| Security | none: no authentication, no actor assertion |
| Database | PostgreSQL 15.12 from `docker-compose.yaml` (host port **5434**, database `elevatordb`) |
| Schema | Flyway (`spring-boot-starter-flyway`), `src/main/resources/db/migration`; one table, `elevator`, with one row (`V2.0`) |
| Persistence adapter | Spring Data JDBC (`spring-boot-starter-data-jdbc`) + MapStruct 1.6.3 |

## Package structure

Root package `com.github.elevator` (holds `ElevatorApplication`).

| Package | Content | Holds today |
|---|---|---|
| `core.model` | the domain; a sub-package per aggregate root | `InvalidDomainObjectError`, `DomainValidation`, `elevator.Elevator`, `elevator.Floor` |
| `core.port` | output ports, one sub-package per kind of operation; no presenter ports | `ErrorHandlingPresenterOutputPort`, `persistence.PersistenceGatewayOutputPort`, `transaction.TransactionOperationsOutputPort`, `concurrency.OptimisticLockingError` |
| `core.usecase` | one sub-package per summary goal: input port, use case, presenter output port | `ride.PersonTakesElevatorRide{InputPort,UseCase,PresenterOutputPort}` |
| `infrastructure.config` | composition root | `UseCaseConfig` |
| `infrastructure.adapter.web` | controllers, SSE presenters, the one open emitter | `ElevatorController`, `SsePersonTakesElevatorRidePresenter`, `OpenEmitter`, `ElevatorEvent`, `FailureEvent` |
| `infrastructure.adapter.scheduling` | the scheduled thread which calls "clock ticks" | nothing yet |
| `infrastructure.adapter.persistence` | the stored state | `JdbcPersistenceGatewayAdapter`, `ElevatorRepository`, `ElevatorDbEntity`, `PersistenceMapper` |
| `infrastructure.adapter.transaction` | transaction demarcation | `SpringTransactionAdapter` |

The page is `src/main/resources/static/`: `index.html` (the SVG), `elevator.css`,
`elevator.js`.

`ArchitectureTest` enforces: core depends on neither infrastructure nor Spring, use
cases do not depend on each other, adapters do not depend on each other, the transaction
adapter does not depend on the persistence port.

## Commands

- Database: `docker compose up -d`
- Run: `mvn spring-boot:run` (needs the database), then open port 8080 on localhost
- Unit tests: `mvn test`, without Docker
- All tests: `mvn verify`, needs a running Docker daemon, not the compose database

## Repo workflow

- Public repository on github.com, remote `origin`. Default branch `main`, integration
  branch `dev`.
- `claude/<issue>_short_description` from `dev`, pull request into `dev`.
