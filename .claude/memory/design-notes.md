# elevator: design notes

> **Charter — rationale, history, open threads. The *why*, not the *what*.**
> This file owns the narrative: design decisions and their motivations,
> methodology assessment, open architectural threads, Q&A captured from
> sessions, comparisons to reference projects, and pointers to ADRs (if the
> project maintains `doc/decisions/`).
>
> - Update when a decision is made and its *why* is worth remembering — or
>   when an open thread is opened, closed, or revised.
> - Current facts (what something is, where it lives, which class owns it)
>   belong in `project-context.md` or `project-context-extended.md`. If you
>   catch yourself writing a fact table here, move it.
> - Pointers to reference files (§-ref style) are welcome so this file can
>   stay focused on reasoning while still being navigable.

## What the demo has to show

- the intention (the scenario) directly traceable in code;
- the difference between use case logic and domain logic;
- how a domain state machine relates to a use case;
- graceful behaviour under concurrency, with optimistically versioned state.

## Settled

### Steps are methods, the system is an actor

Each scenario step is a `void` method of the input port, named almost verbatim after the
step. The use case orchestrates the presentation through an output port and returns
nothing to the controller. The system under discussion is an actor in its own right:
`system*` steps are discrete interactions, not subroutines of the steps a person
initiates. A `@Scheduled` thread acts for it.

### Which system step is due is derived, never stored

Each system step has a guard over the domain state (`Elevator`, `Rider`, `Floor`) and
does nothing when it is false.

- No stored markers such as `Anna_1a_done`: they are shadow state which drifts from the
  models.
- No step numbers and no step graph in the database: inserting or reordering a step would
  break it.
- Facts such as `doorsOpenedAt` or `arrivesAt` are domain state. The test for any field:
  would it still matter if the use case were rewritten with different steps?

### No security, one browser tab

The demo has no authentication and no security port. An interaction names its actor in its
method (`person*`, `system*`) and asserts nothing: access control would add a mechanism
the demo does not set out to show.

One emitter is active at a time, for one browser tab, so there is no `clientId` and no
registry. More clients may come later; what they need (a key per client, shared state
broadcast to all, a person's own outcomes sent only to them) is decided then.

Concurrency does not wait for a second client: the scheduler and the one rider already
write the same elevator.

### PostgreSQL holds the versioned state

PostgreSQL with Flyway and Spring Data JDBC, the setup of the sibling demo `pos-clean`. The
version of an aggregate is then a column checked by the write itself, so a conflict in the
demo is one a real database reports.

### Transport and page

- The controller returns the `SseEmitter` once, to open the channel. The presenter writes
  to it.
- Plain HTML, SVG and CSS. Cross-section view: floors as horizontal lines, the shaft left
  of centre, a car on cables, stick figures or avatars for people.
- Call buttons on each floor (floor 1 only up, floor 5 only down), lit when pressed. The
  car's panel is fixed at the bottom of the screen, not inside the moving car.
- The car moves by CSS transition, without `setInterval`.
- First version: one rider, one long-lived emitter, no reconnect handling.

## Recommended, to follow unless there is a good reason not to

### Behaviour

- The scheduler calls the `system*` methods one after another, each in its own
  transaction on freshly loaded state. Correctness does not depend on the order: if
  swapping two calls matters, a guard is missing a condition.
- Success is presented only after the commit.
- A system step which loses a version conflict gives up and is evaluated again on the
  next tick. A rider's action is retried, or a named conflict outcome is presented.
- The door and panel buttons live inside the `Elevator` aggregate. Otherwise pressing
  "open" and closing the doors can both commit (write skew).

### Guards, a starting sketch

| System step | Due when | Effect which makes the guard false |
|---|---|---|
| registers call | a floor button is lit and the floor is not among the stops | adds the stop |
| moves elevator | doors closed, not moving, a stop is elsewhere | sets moving and `arrivesAt` |
| records arrival | moving and `arrivesAt` has passed | updates the floor, stops moving |
| opens doors | idle, doors closed, current floor is among the stops | opens the doors, removes the stop, unlights the buttons |
| closes doors | doors open long enough and "open" not pressed | closes the doors |

The guards have to be checked against each other. Once the doors open, the call button
and the stop must be cleared together, or a guard fires again.

### Page

- A button press is a `POST` answered with no content; every visible change arrives over
  SSE.
- A new connection replaces the previous emitter: a page reload already opens a second
  one.
- Named events, one `move` per floor with its duration. JavaScript sets
  `transform: translateY(...)` on the car's SVG group with a `linear` transition. The
  server owns timing and arrival.
- Riders are drawn inside the car's group so that they move with it. An SVG `clipPath`
  keeps the long cable inside the shaft.
- The panel is labelled "Inside the elevator: Anna" and disabled when she is not aboard.
- A snapshot of the state is sent when the page connects.
- `new SseEmitter(0L)` will do at first. Timeouts and heartbeats come with reconnect
  support.

### Tests

- A scenario test with a controllable clock which reads like the use case: it calls each
  step and asserts after it. Extensions are short variations.
- A check over the reachable states: no two conflicting guards true together, and no
  unfinished ride with neither a system step due nor an actor able to act.
- Teaching exercise: move the door button to an aggregate of its own, show the write
  skew, move it back.

## Where this meets the methodology

- **No actor assertion.** `clean-ddd-core.md` §3 asks every interaction a person initiates
  to assert its actor through a security port. This demo leaves that out on purpose. For
  the system's own steps the methodology asks for no assertion anyway.
- **A step which is not due presents nothing (open).** `clean-ddd-core.md` §Presentation
  is terminal wants exactly one `present*` on every path, and a guard which returns early
  makes none. The same question arises for a system step which loses a version conflict.
  Either it is a named exception, for a system step no actor is waiting on, or the
  outcome is presented and the presenter renders nothing.
- **The elevator is contested.** The scheduler and the riders write the same aggregate, so
  `persistence-and-transactions.md` points to the transaction block which returns a loss
  value, with the reaction as a plain statement after it. That value is where "give up"
  and "retry or present the conflict" part ways.

## Open questions

- What exactly are the main scenario steps and the extensions? For each step: actor,
  guard or precondition, effect.
- Do the floor call buttons live in `Floor` or in `Elevator`? Registering and clearing a
  call may otherwise span two aggregates.
- The same question for boarding, which involves both `Rider` and `Elevator`.
- May a system step which is not due, or which loses a version conflict, end without
  presenting anything? (§Where this meets the methodology)
- When a rider's action loses a version conflict, is it retried, or is the rider shown
  that it lost? The answer may differ from one step to another.

## Order of work

Agree on the scenario first. Then a thin slice for one rider: domain, use case and
scenario test, then SSE and the SVG page. The conflict demonstrations come after that,
and several clients perhaps later.
