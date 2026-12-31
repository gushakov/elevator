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

"Clock ticks" is implemented, with calls only: a scheduled thread ticks, the elevator
says which transition is due, and the car starts, passes floors, stops, opens its doors
and closes them. The page shows the moving car and the doors. The elevator is one row
under one version, which the person and the clock both write, and every event carries it.
Nobody can enter the car yet. Next: entering, selecting a destination, exiting (see
`design-notes.md` §Order of work).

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
| situation | what the car is doing: stopped with its doors closed, stopped with its doors open, or moving |
| direction | the way the car travels, or travelled last |
| transition | a change the elevator makes by itself; at most one is due at any instant |
| travel time | how long the car takes from one floor to the next: 2 s |
| dwell time | how long the doors stay open: 4 s |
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
| clock ticks | the clock, through the scheduled thread | nothing | `clockTicks()` |

## Requests and events

| Request | Interaction | Answer |
|---|---|---|
| `GET /elevator/events` | person walks up to the elevator | the event stream |
| `POST /elevator/calls`, parameter `floor` | person calls the elevator | 204, no content |

| Event | Data | Presenter method |
|---|---|---|
| `snapshot` | the elevator | `presentElevatorAsItStands` |
| `call-pending` | the elevator | `presentCallPending` |
| `car-started` | the elevator | `presentCarStarted` |
| `floor-passed` | the elevator | `presentFloorPassed` |
| `car-stopped` | the elevator | `presentCarStopped` |
| `doors-opened` | the elevator | `presentDoorsOpened` |
| `doors-closed` | the elevator | `presentDoorsClosed` |
| `failure` | `{"message":"..."}` | `presentCallNotRegistered`, `presentInvalidParametersError`, `presentError` |
| none | | `presentNothingDue`; `presentTransitionDeferred` and `presentTickFailed`, which are logged |

The elevator, stopped and moving:

```json
{"version":7,"carFloor":4,"doors":"open","travel":null,"pendingCalls":[2]}
{"version":9,"carFloor":1,"doors":"closed","travel":{"toFloor":2,"millisLeft":1400,"millisPerFloor":2000},"pendingCalls":[4]}
```

## Transitions

| Transition | Method of `Elevator` | Scenario steps |
|---|---|---|
| `START_CAR` | `startCar(now)` | 2, 9 |
| `PASS_FLOOR` | `passFloor(now)` | 3, 10 |
| `STOP_CAR` | `stopCar(now)` | 4, 11 |
| `OPEN_DOORS` | `openDoors(now)` | 5, 12 |
| `CLOSE_DOORS` | `closeDoors(now)` | 8, 14 |

`Elevator.transitionDueAt(now)` names the one which is due, if any. The table of guards and
effects is in `design-notes.md` §The transitions.

## Settings

| Property | Value | Meaning |
|---|---|---|
| `elevator.clock.ticking` | `true` | whether the scheduled thread exists; `false` in every `*IT` but one |
| `elevator.clock.tick-millis` | `100` | the delay from the end of a tick to the start of the next |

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
| Schema | Flyway (`spring-boot-starter-flyway`), `src/main/resources/db/migration`; one table, `elevator`, with one row (`V2.0`, `V2.1`) |
| Scheduling | Spring's `@Scheduled` with a fixed delay, on Boot's own task scheduler |
| Persistence adapter | Spring Data JDBC (`spring-boot-starter-data-jdbc`) + MapStruct 1.6.3 |

## Package structure

Root package `com.github.elevator` (holds `ElevatorApplication`).

| Package | Content | Holds today |
|---|---|---|
| `core.model` | the domain; a sub-package per aggregate root | `InvalidDomainObjectError`, `DomainValidation`, `elevator.Elevator`, `elevator.Floor`, `elevator.Situation`, `elevator.Direction`, `elevator.Transition`, `elevator.TransitionNotDueError` |
| `core.port` | output ports, one sub-package per kind of operation; no presenter ports | `ErrorHandlingPresenterOutputPort`, `persistence.PersistenceGatewayOutputPort`, `transaction.TransactionOperationsOutputPort`, `time.TimeOperationsOutputPort`, `concurrency.OptimisticLockingError` |
| `core.usecase` | one sub-package per summary goal: input port, use case, presenter output port | `ride.PersonTakesElevatorRide{InputPort,UseCase,PresenterOutputPort}` |
| `infrastructure.config` | composition root | `UseCaseConfig` |
| `infrastructure.adapter.web` | controllers, SSE presenters, the one open emitter | `ElevatorController`, `SsePersonTakesElevatorRidePresenter`, `OpenEmitter`, `ElevatorEvent`, `FailureEvent` |
| `infrastructure.adapter.scheduling` | the scheduled thread which calls "clock ticks" | `TickingClock` |
| `infrastructure.adapter.time` | the time, read from the system | `SystemTimeAdapter` |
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
