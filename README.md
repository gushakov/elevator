Elevator with Clean DDD
---

A small, visual demonstration of the Clean DDD approach with Cockburn-Jacobson use cases. An elevator serves five
floors, and the use case is *Person takes elevator ride*.

### What this project is meant to show

- **The scenario, readable in code.** Each step the person takes is a method of the input port, named after the
  step. The steps of the system are the outcomes of one interaction, "clock ticks", which a scheduled thread calls:
  they are readable as transitions and as presenter methods.
- **Use case logic and domain logic, side by side.** What the elevator can do belongs to the domain; what happens
  next in the ride belongs to the use case.
- **Graceful behaviour under concurrency.** The person and the scheduled thread act on the same elevator, whose
  state is versioned optimistically.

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

The car moves. Calling the elevator from a floor lights the call button of that floor. On the next tick of the clock
the car starts towards it, passes or stops floor by floor, opens its doors, and closes them four seconds later. A page
which is opened while the car is under way shows it where it is.

The elevator is stored as one row under one version, which the person and the clock both write. A call which loses a
version conflict is made again; a tick which loses one gives up, and the next tick decides again. The page draws only
a state which is newer than the one it shows.

Not written yet: entering the car, selecting a destination and exiting. The design so far, and the questions which
are still open, are in
[.claude/memory/design-notes.md](.claude/memory/design-notes.md).
