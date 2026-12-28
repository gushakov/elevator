Elevator with Clean DDD
---

A small, visual demonstration of the Clean DDD approach with Cockburn-Jacobson use cases. An elevator serves five
floors, and the use case is *Person takes elevator ride*.

### What this project is meant to show

- **The scenario, readable in code.** Each step of the use case is a method of its input port, named after the step
  and the actor who takes it. The system is an actor too.
- **Use case logic and domain logic, side by side.** What the elevator can do belongs to the domain; what happens
  next in the ride belongs to the use case.
- **Graceful behaviour under concurrency.** The rider and the system act on the same elevator, whose state is
  versioned optimistically.

### Stack

- Java 25, Spring Boot 4
- Spring MVC, with server-sent events (`SseEmitter`) for everything the page shows
- Plain HTML, SVG and CSS
- PostgreSQL, with the schema managed by Flyway

### Running locally

Requirements: JDK 25, Maven and Docker.

```bash
docker compose up -d      # PostgreSQL on localhost:5434
mvn spring-boot:run       # http://localhost:8080
```

`mvn verify` runs the integration tests against a throwaway PostgreSQL container (Testcontainers): it needs a
running Docker daemon, not the database above. `mvn test` runs the unit tests alone, without Docker.

### Status

The project is set up, and the use case is not written yet: the application starts but has no page to show. The
design so far, and the questions which are still open, are in
[.claude/memory/design-notes.md](.claude/memory/design-notes.md).
