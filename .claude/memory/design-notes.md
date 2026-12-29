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

### The contrast which makes it worth doing

An elevator is not a natural fit for a design driven by use cases. In a business
conversation such as Process Sale (the sibling demo `pos-clean`), every step of the system
answers a stimulus from an actor, inside the interaction which that actor started: the
order of the steps lives in the conversation. Here most steps of the system answer to
nobody. They are due because of state and elapsed time, so their order lives in a state
machine. The demo shows that contrast instead of hiding it.

## Settled

### Vocabulary

The glossary is in `project-context.md`. The reasons:

- **`person`, not "rider".** Riding is true only between entering and exiting; whoever
  calls the elevator is not riding yet. Waiting or aboard is state, not identity.
  "Passenger", the trade word, covers waiting too, but `person` matches the name of the
  use case and claims no role the system could verify.
- **`elevator` is not `car`.** The elevator is the whole installation, the system under
  discussion. The car is what moves. The person calls the elevator, the car arrives, the
  person enters the car.
- **`call` and `destination`.** A call button on a floor produces a call. A destination
  button on the panel produces a destination. "Floor button" is banned: it reads as
  either, and an earlier version of these notes used it for the call button.
- **Steps name the request, not the gesture**: "calls the elevator", not "presses the
  button".

### One call button per floor

No up and down. The direction of a call only lets a car under way ignore a call meant for
the other direction, which needs more traffic than one car and one person produce. A call
is a floor. The distinction may come back later.

### The person's steps are methods, the system's steps are outcomes of "time passes"

Each step the person initiates is a `void` method of the input port, named almost
verbatim after the step. The use case orchestrates the presentation through an output
port and returns nothing to the controller.

The system has one interaction, "time passes". A scheduled thread calls it and passes
nothing. The use case loads the state, determines the one transition which is due now
(start the car, pass a floor, stop, open the doors, close the doors, or none), applies it
in one transaction and presents the matching outcome. One transition per tick.

Why one interaction and not one per system step:

- A method per system step, called on every tick and guarded, is a poll, not an
  interaction. The only thing a metronome delivers is "time has passed".
- The scheduler is a driving adapter. It may not choose which step to invoke, because that
  choice needs the state. With one interaction it has nothing to choose.
- One function which returns one transition makes the transitions mutually exclusive by
  construction. Separate guards would have to be proven so.

Consequences:

- The system's lines of the scenario are traceable as transitions and as presenter
  methods, not as input-port methods.
- The person's interactions only register intent. The system acts on the next tick, so
  the two threads still contend for the same state.

Rejected:

- **A message queue between the adapters and the use case.** Someone must decide what to
  enqueue. If it is the page, the decision has leaked into the browser. If it is an
  interaction naming its successor, that is a step graph and a stored "what is due". A
  message can be stale when it is consumed, so the state has to be checked again anyway.
  A single consumer also serialises every write, which removes the concurrency the demo
  sets out to show. It is the mailbox of the actor model, not a contrast with it.
- **The page playing the hardware**, reporting "the car reached a floor" when an
  animation ends. It is legitimate for physical facts, but starting the car and closing
  the doors are decisions, and the server would no longer own the timing.

### What is due is derived, never stored

The transition which is due follows from the state and the current time.

- No stored markers such as `Anna_1a_done`: they are shadow state which drifts.
- No step numbers and no step graph in the database: inserting or reordering a step would
  break it.
- Facts such as "the doors opened at" or "the car reaches the next floor at" are domain
  state. The test for any field: would it still matter if the use case were rewritten
  with different steps?

### No aggregate structure yet

The interactions are identified first, then what each one is passed, then what has to be
persisted between them. Aggregates are named when the interactions show which data
changes together. Until then `Elevator`, `Floor` and the like are vocabulary, not
commitments.

What has to be persisted, as far as the main scenario shows:

- the floors with a pending call;
- the pending destinations;
- the car's floor, whether it is moving, its direction, and when it reaches the next
  floor;
- whether the doors are open, and when they opened.

### The car moves floor by floor

A trip is not one departure and one arrival. Each time the car reaches a floor, the
system decides on freshly loaded state whether it stops there or passes.

- A call made while the car is under way needs no handling of its own. It is registered
  like any other and counts if it was registered before the car reached that floor.
- Deciding once per trip would require working out where the car is in the middle of an
  animation, and retargeting that animation.
- It is also how a real controller works: it decides at a slowdown point before each
  floor.

Consequences:

- Direction is a fact about the car, not about a button. With several floors pending, the
  car keeps going one way before it reverses.
- Stopping and opening the doors are separate transitions. A call made from the floor
  where the car already stands is then served by the ordinary "opens the doors".
- A call or a destination is served when the doors open, not when the car stops. Cleared
  on stopping, nothing would tell the doors to open.
- Calls are anonymous: the car may stop for nobody.

### No security, one browser tab

The demo has no authentication and no security port. An interaction names its actor in its
method and asserts nothing: access control would add a mechanism the demo does not set
out to show.

One emitter is active at a time, for one browser tab, so there is no `clientId` and no
registry. More clients may come later; what they need (a key per client, shared state
broadcast to all, a person's own outcomes sent only to them) is decided then.

Concurrency does not wait for a second client: the scheduled thread and the one person
already write the same state.

### PostgreSQL holds the versioned state

PostgreSQL with Flyway and Spring Data JDBC, the setup of the sibling demo `pos-clean`. A
version is then a column checked by the write itself, so a conflict in the demo is one a
real database reports.

### Transport and page

- The controller returns the `SseEmitter` once, to open the channel. The presenter writes
  to it.
- The snapshot is presented while the opening request is still being handled, before the
  controller has returned the emitter. That is safe. The documentation is silent, but the
  source of `ResponseBodyEmitter` is not: a `send` made before the emitter is initialised
  is kept, and replayed in order, under the emitter's lock, once the return value handler
  initialises it. An early `complete()` is kept the same way. An early `send` cannot fail
  for its caller: a failure surfaces when the kept events are written, in the framework's
  own error handling. An integration test pins this on the version in use.
- The event which reports a failure is named `failure`. `error` is taken: an
  `EventSource` raises it for a broken connection, to the same listeners.
- Plain HTML, SVG and CSS. Cross-section view: floors as horizontal lines, the shaft left
  of centre, a car on cables, stick figures or avatars for people.
- One call button on each floor, lit while its call is pending. The car's panel is fixed
  at the bottom of the screen, not inside the moving car.
- The car moves by CSS transition, without `setInterval`.
- First version: one person, one long-lived emitter, no reconnect handling.

### The first vertical

Two interactions, built end to end before the rest is designed in detail. Together they
exercise the whole path: request, use case, transaction, write, presentation after the
commit, event, change on the page. A reload then proves persistence.

- **Person walks up to the elevator.** Opening the page. Registering the emitter is
  plumbing and stays in the web adapter. The snapshot reads state, so it goes through the
  core. It is passed nothing and writes nothing.
- **Person calls the elevator.** It is passed one floor and nothing about the person: the
  system cannot know who pressed. It registers a pending call, and registering one twice
  changes nothing. It presents the call button of that floor as lit, on both paths. It
  does not start the car or open the doors: that is for "time passes".

Implemented. What was decided on the way:

- **One row per pending call, the floor as primary key, no version.** The primary key is
  the detector: calls from two floors never conflict, and two from the same floor
  converge. A set kept in one row would lose a call under a concurrent write unless it
  were versioned, and a versioned row would name an aggregate before "time passes" has
  shown what changes together. It would also force the retry-or-present question now.
- **The use case has one path, not two.** It does not read before it writes: a read
  followed by an insert has no detector of its own and would only narrow the window. So
  "registering twice changes nothing" lives in the contract of the port and in the
  insert, not in a method of the model. This is the price of the provisional storage.
- **The presenter states what is true, `presentCallPending`**, not what was done. A call
  "registered" would be false the second time.
- **No `Call` type.** A call is a floor, so the pending calls are a `Set<Floor>`.
  `Floor` sits directly in `core.model`: no aggregate claims it yet.
- **The page draws only what the slice drives**, plus a car which does not move. There is
  no person and no panel: whereabouts and destinations are not state yet. That the floors
  are five is written twice, in `Floor` and in the drawing.

Accepted knowingly: where the pending calls are stored is provisional. "Time passes"
reads the whole state and will probably pull everything it reads under one version.

## Recommended, to follow unless there is a good reason not to

### Behaviour

- Success is presented only after the commit.
- A tick which loses a version conflict gives up. The next tick decides again on fresh
  state.
- A person's action which loses a version conflict is retried, or a named conflict
  outcome is presented.
- Whatever "closes the doors" reads is written under the same version as whatever a
  door-open button writes. Otherwise pressing "open" and closing the doors can both commit
  (write skew).
- The arrival at the next floor is computed from the previous planned arrival, not from
  the moment the tick ran, so that lateness does not accumulate.

### Transitions, a starting sketch

| Transition | Due when | Effect |
|---|---|---|
| starts the car | stopped, doors closed, nothing pending at its floor, something pending elsewhere | sets the direction, moving, and the arrival at the next floor |
| passes a floor | moving, the arrival has passed, nothing pending at the floor reached | updates the floor, sets the next arrival |
| stops | moving, the arrival has passed, something pending at the floor reached | updates the floor, stops moving |
| opens the doors | stopped, doors closed, something pending at its floor | opens the doors, records when, serves the call and the destination of that floor |
| closes the doors | the doors have been open for the dwell time | closes the doors |

To check when "time passes" is designed: at most one row is true in any state, and a
moving car always has something pending ahead of it. The second holds as long as nothing
can be cancelled.

### Page

- A button press is a `POST` answered with no content; every visible change arrives over
  SSE.
- A new connection replaces the previous emitter: a page reload already opens a second
  one.
- Named events, one `move` per floor with its duration. JavaScript sets
  `transform: translateY(...)` on the car's SVG group with a `linear` transition. The
  server owns timing and arrival.
- A person aboard is drawn inside the car's group and so moves with it. An SVG `clipPath`
  keeps the long cable inside the shaft.
- The panel is labelled "Inside the elevator: Anna" and disabled when she is not aboard.
- A snapshot of the state is sent when the page connects.
- `new SseEmitter(0L)` will do at first. Timeouts and heartbeats come with reconnect
  support.

Untested risk: if a passed floor is noticed only on the tick after its arrival time, the
car may pause visibly at every floor. A short tick should hide it.

### Tests

- A scenario test with a controllable clock which reads like the use case: it calls each
  step of the person, lets time pass, and asserts after each. Extensions are short
  variations.
- A check over the reachable states: no unfinished ride with neither a transition due nor
  an actor able to act.
- Teaching exercise: put the door-open button under a version of its own, show the write
  skew, move it back.

## Where this meets the methodology

- **No actor assertion.** `clean-ddd-core.md` §3 asks every interaction a person initiates
  to assert its actor through a security port. This demo leaves that out on purpose.
- **A step of the system is not a method.** `clean-ddd-core.md` §Cockburn-Jacobson
  concepts maps an interaction to a `void` method of the input port. The system's lines of
  the scenario get none: they are internal state changes behind the one interaction "time
  passes". This is the contrast the demo is about, not an oversight.
- **Where the choice of the transition lives.** It reads as a state machine, hence as
  domain logic. But `clean-ddd-core.md` §Aggregate emergence starts from procedural use
  cases over simple data structures, and moves behaviour into an aggregate once the use
  cases have shown where it belongs. The honest first version may therefore be a private
  step of the use case. To decide when "time passes" is designed.
- **A tick on which nothing is due presents nothing (open).** `clean-ddd-core.md`
  §Presentation is terminal wants exactly one `present*` on every path. The same question
  arises for a tick which loses a version conflict. Either it is a named exception, for an
  interaction no actor is waiting on, or the outcome is presented and the presenter
  renders nothing.
- **An invalid floor is a presented outcome.** `clean-ddd-core.md` §6 has the input port
  accept the floor as a literal and build the value object inside the interaction, as a
  checkpoint which presents invalid parameters. That the page cannot send a bad floor does
  not change the shape.
- **The state is contested.** The scheduled thread and the person write the same state,
  so `persistence-and-transactions.md` points to the transaction block which returns a
  loss value, with the reaction as a plain statement after it. That value is where "give
  up" and "retry or present the conflict" part ways.

## Open questions

- **Name of the time-triggered interaction.** `clean-ddd-core.md` §Interaction method
  names gives `system` as the actor of a step run on a schedule. The discussion called the
  actor "the clock". One of the two has to be chosen, with its predicate.
- **A call made from the floor where the car stands with its doors open.** The first
  vertical registers it regardless, so the doors will close and reopen for it. Avoiding
  that means "calls the elevator" reads the car's state. Revisit with "time passes".
- **The doors close whether or not a destination was selected?** Proposed: yes, by time
  alone, with "the doors close before a destination is selected" as an extension. The
  author wants to come back to it.
- **The rule for the direction** when floors are pending both above and below the car.
- **What is written under one version**, and so which aggregates there are. Pending
  calls, pending destinations, the car and the doors are all read by "time passes".
- **Is the person's whereabouts state of the system?** The page needs it, and so does the
  panel. Entering and exiting have preconditions over the car and the doors.
- **The remaining extensions**: the doors close before the person enters; the person
  selects the floor the car is on; a call from any floor at any time.
- **When a person's action loses a version conflict**, is it retried, or is the person
  shown that it lost? The answer may differ from one step to another.
- **A snapshot can be overtaken.** "Walks up to the elevator" reads the state, then
  presents it. An event presented by another thread between the two reaches the page
  first, and the snapshot which follows does not contain it. With one tab and no tick the
  window is hardly reachable. "Time passes" makes it real: an order between the snapshot
  and the events is needed, or the page must be able to tell a stale snapshot.
- **A presenter which cannot reach the page stays silent.** `OpenEmitter` drops the event
  and logs. Nobody is waiting on the other end, but an interaction then ends with no
  presentation the person could see. To revisit with reconnect support.

## Order of work

1. The first vertical: the page, the emitter, "person walks up to the elevator", "person
   calls the elevator". Done.
2. "Time passes", walked through on paper first: it decides the shape of the state.
3. Entering, selecting a destination, exiting.
4. The conflict demonstrations, and several clients perhaps later.
