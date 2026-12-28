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

The project is set up: build, packages, database, architecture test. There is no domain,
use case or UI code. Next: agree on the main scenario and its extensions (see
`design-notes.md` §Open questions).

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
| Schema | Flyway (`spring-boot-starter-flyway`), `src/main/resources/db/migration`; no migration written yet |
| Persistence adapter | Spring Data JDBC (`spring-boot-starter-data-jdbc`) + MapStruct 1.6.3 |

## Package structure

Root package `com.github.elevator` (holds `ElevatorApplication`). Each package below
holds only its `package-info.java` for now.

| Package | Content |
|---|---|
| `core.model` | the domain, one sub-package per aggregate root |
| `core.port` | output ports, one sub-package per kind of operation; no presenter ports |
| `core.usecase` | one sub-package per summary goal: input port, use case, presenter output port |
| `infrastructure.config` | composition root |
| `infrastructure.adapter.web` | controllers, SSE presenters, the one open emitter |
| `infrastructure.adapter.scheduling` | the scheduled thread acting for the system |
| `infrastructure.adapter.persistence` | versioned state |
| `infrastructure.adapter.transaction` | transaction demarcation |

The page and its assets go under `src/main/resources/static/`.

`ArchitectureTest` enforces: core depends on neither infrastructure nor Spring, use
cases do not depend on each other, adapters do not depend on each other.

## Commands

- Database: `docker compose up -d`
- Run: `mvn spring-boot:run` (needs the database), then open port 8080 on localhost
- Unit tests: `mvn test`, without Docker
- All tests: `mvn verify`, needs a running Docker daemon, not the compose database

## Repo workflow

- Public repository on github.com, remote `origin`. Default branch `main`, integration
  branch `dev`.
- `claude/<issue>_short_description` from `dev`, pull request into `dev`.
