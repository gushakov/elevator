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

### The person's steps are methods, the system's steps are outcomes of "clock ticks"

Each step the person initiates is a `void` method of the input port, named almost
verbatim after the step. The use case orchestrates the presentation through an output
port and returns nothing to the controller.

All the steps of the system sit behind one interaction, "clock ticks", which these notes
called "time passes" until it was named. A scheduled thread calls it and passes nothing.
The use case loads the state, determines the one transition which is due now (start the
car, pass a floor, stop, open the doors, close the doors, or none), applies it in one
transaction and presents the matching outcome. One transition per tick.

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

### The clock is the actor, and it ticks

The time-triggered interaction is "clock ticks", `clockTicks()`. The methodology names
`system` as the actor of a step run on a schedule. It was not chosen here:

- With `system` as its subject, the method would read as a step of the system, which is
  what the section above says it is not.
- With the clock, every method of the input port is a stimulus from outside the system:
  the person does something, or the clock ticks. The steps of the system then appear on
  the presenter port only. The contrast the demo is about shows in two interfaces.
- The scenario keeps "system" as the actor of its steps. The clock initiates the
  interaction which carries them out.

The clock has two faces. It ticks, on the driving side, and passes nothing. It can be
read, on the driven side: the use case asks a port for the time, once per tick.

### What is due is derived, never stored

The transition which is due follows from the state and the current time.

- No stored markers such as `Anna_1a_done`: they are shadow state which drifts.
- No step numbers and no step graph in the database: inserting or reordering a step would
  break it.
- Facts such as "the doors opened at" or "the car reaches the next floor at" are domain
  state. The test for any field: would it still matter if the use case were rewritten
  with different steps?

### One aggregate, `Elevator`, under one version

The interactions were identified first, then what each one is passed, then what has to
be persisted between them. No aggregate was named until "clock ticks" had been walked
tick by tick over the main scenario. The walk showed:

- Every guard reads the same facts: the car's floor, whether it is moving, the doors,
  what is pending, the time. No guard reads anything else.
- No step of the person writes the car or the doors. The person only adds to what is
  pending, and only "opens the doors" removes from it.
- The example takes about 185 ticks, and 11 of them write. A tick with nothing due
  writes nothing.

So there is one aggregate, `Elevator`, stored as one row with one version. It holds:

- the car's floor: where it stands, or the floor it left last;
- one of three situations: stopped with its doors closed, stopped with its doors open
  since an instant, moving and arriving at the next floor at an instant;
- the direction of its current or last travel;
- the pending calls, and the pending destinations once an interaction registers them.

Every interaction which writes loads the elevator, calls one method of it and saves it
under the version. `pending_call` is dropped and its content moves into the row. The
elevator starts with the car at floor 1, its doors closed, the direction up. The row has
been built in two steps, and the pending floors are an array in it (§The first vertical
on the aggregate).

Correctness does not require one version. A call and a transition, interleaved in any
way, give what one of the two serial orders gives, with or without a version: a guard
which reads the pending floors a moment too early decides as if the call had come a
moment later, and only a tick removes what is pending. A conflict between a call and a
tick is therefore an artefact of the boundary, not of the domain. The boundary was
chosen for what it buys:

- The state machine has one state, so the choice of the transition is a method of one
  aggregate (§The choice of the transition lives in the model).
- The version is a total order of everything the page is told (§Every event carries the
  elevator as it stands).
- The contention the demo sets out to show exists between the two actors there are,
  with no contrived second writer.

The price: calling the elevator is no longer one idempotent insert. It becomes load,
change, versioned save, with a reaction to losing (§Losing a version conflict). The
boundary of the aggregate is the boundary of contention, and the demo says so instead of
hiding it.

Rejected: a versioned `Car`, with the pending calls left as one row each. It is the
minimal boundary. The person would then never contend with the tick, and nothing would
order their events.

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
  does not start the car or open the doors: that is for "clock ticks".

Implemented. What was decided on the way:

- **One row per pending call, the floor as primary key, no version.** The primary key is
  the detector: calls from two floors never conflict, and two from the same floor
  converge. A set kept in one row would lose a call under a concurrent write unless it
  were versioned, and a versioned row would name an aggregate before "clock ticks" has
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

Where the pending calls are stored was provisional, and accepted as such. The design of
"clock ticks" decided it: they moved into the elevator's row. The first two decisions
above no longer hold, and the fourth holds in part: `Floor` belongs to the aggregate now
(§The first vertical on the aggregate).

### The first vertical on the aggregate

"Clock ticks" is implemented in two pull requests. The first moved the first vertical
onto `Elevator` and moved nothing else: the car stands still. What was decided on the
way:

- **A field enters the row with the first interaction which reads or writes it.** The
  first pull request stores the version, the pending calls and the car's floor. The
  situation of the car, its two instants and the direction come with the second, in a
  migration of their own: an instant needs the time port, and only "starts the car"
  reads the direction.
- **The car's floor is stored though nothing writes it yet.** "Walks up to the elevator"
  reads it and the page draws it, so the SVG no longer knows where the car is. Left out,
  the state would have been a versioned set of floors.
- **`Elevator` has no identity.** There is one. It is equal by state, with the version
  excluded, so "registering a call twice changes nothing" is a plain comparison.
- **The pending floors are an array column.** It keeps the elevator in one row, and a
  check constraint keeps the floors within the five. A child table would have been a
  second row under the same version; five boolean columns would have written the number
  of floors a third time.
- **Calling the elevator has two paths again.** A call which is pending already is
  presented and nothing is written. The read before the write has a detector now, the
  version. Saving anyway would raise the version for no change, and a person pressing a
  lit button would make a tick lose.
- **The transaction block yields the elevator as stored.** The presenter needs the new
  version, and the model may not compute it. The block therefore returns the
  interaction's own outcome type, with the stored elevator on one side and the loss on
  the other. `Optional<Elevator>` would have been shorter and would not have named the
  loss.
- **The port has the lock-aware block and nothing else.** Every write is made on
  contested state, so the plain block had no caller left.
- **`failure` carries no elevator.** When the load fails there is none to send. It is
  the one event which the page does not draw as a state.
- **The page forgets the highest version on every new connection**, on the `open` event
  and not when it loads: the browser reconnects by itself, and a database which was
  created again starts at version 1.
- **An integration test in which an interaction runs commits.** The block refuses to
  join another transaction, the one of a test included. This is the price of a block
  which can tell its caller that it lost.

### The car moves

The second pull request: the situation, the transitions, the tick, the scheduled thread
and the page. What was decided on the way:

- **The situation is a sum of three cases, each with its own instant.** A flat shape, a
  kind and two instants, would have the constructor refuse what does not fit together.
  The sum cannot write it down at all. One invariant is left to the constructor, the one
  about what is pending: a moving car has something ahead of it.
- **The row has no column for the situation.** It is read from which instant is set. A
  column would say it a second time, and could say something else. The table checks what
  two columns can still say wrongly: both at once.
- **The floor a moving car heads for is derived**, from its floor and its direction.
- **Every transition takes the time, also those which write no instant.** Stopping and
  closing need it for their guard. Each method asks `transitionDueAt` and refuses unless
  it is the one named, so every guard is written once.
- **Nothing due is an absent transition, not a sixth one.** The use case returns early on
  it, like a call which is pending already.
- **One block, two switches.** One switch applies the transition, the block saves, one
  switch presents. Five arms with a block each would read closer to "apply, write,
  present", and would put five transaction blocks in one interaction.
- **The presenter is given the time with the elevator.** A moving car is known by the
  instant of its arrival, and the page needs the time left. The presenter works it out
  from the pair, through a method of the model. A presenter which read a clock would be a
  second source of time, outside the control of a test.
- **A tick presents with the time it read.** The time left is then exact: a whole travel
  time at a start, less the lateness at a pass. It ignores the few milliseconds of the
  transaction, which err the same way as the network does.
- **An interaction of the person reads the time too**, when it presents and for that
  alone: a snapshot or a call can show a moving car.
- **The time is cut to the millisecond where it is read.** Every instant in the model is
  the time of a tick plus whole travel times, so cutting it once is enough for the model,
  the row and the page to agree.
- **The direction is not sent to the page.** Nothing draws it.
- **The page draws from the state alone.** A moving car is first put where the state says
  it is, then moved for the time it has left. A page which opens while the car is under
  way and a page which was open all along show the same thing, by the same path. The
  price: after a pass which was noticed late, the car jumps by up to 5 units, where it
  could have run a little faster.
- **The events of a tick do not clear the status line.** They answer nobody. A failure
  the person was told about would otherwise vanish at the next floor.
- **The doors slide in 150 ms, on the page alone.** The model has doors which are open or
  closed. "Starts the car" can follow "closes the doors" by one tick, so a longer slide
  would show the car leaving with its doors still closing (§Open questions).
- **The scheduled thread exists only where a property says so.** The integration tests
  run with the clock standing still and call "clock ticks" themselves. One test lets it
  tick, to show that the thread is there and calls.

### A tick which fails

A tick which fails is followed by another, 100 ms later, which most likely fails the same
way.

- **It is an outcome of its own, `presentTickFailed`, not `presentError`.** The presenter
  serves both threads. It could not otherwise tell the failure of a tick, which is about
  to be repeated, from the failure of something the person did, which must always be
  shown.
- **The presenter logs the first failure of a run** with its stack trace, counts the
  following ones, and logs one line when a tick presents any other outcome again. What to
  render is the presenter's decision, as for a tick on which nothing is due.
- **It sends no event**, like a deferred transition. A message sent once would stay on
  the page after the elevator had recovered, unless something were sent to take it away.
- **The scheduled thread cannot back off.** "Clock ticks" returns nothing, by design: the
  driving adapter learns no outcome.
- Expected, and not verified: with the database down, each tick waits for the connection
  pool to give up, 30 s by default, so the failures come about twice a minute and not ten
  times a second. The failure which does come ten times a second is one which fails fast
  and stays: a row which cannot be read as an elevator, or a fault in a transition.

### The transitions

The situations and conditions below partition the states, so at most one transition is
due in any state.

| Situation | Condition | Due | Effect |
|---|---|---|---|
| moving | the arrival is not reached | nothing | |
| moving | the arrival is reached, nothing pending at the floor reached | passes a floor | updates the floor, sets the next arrival |
| moving | the arrival is reached, something pending at the floor reached | stops | updates the floor, stops moving |
| stopped, doors open | open for less than the dwell time | nothing | |
| stopped, doors open | the dwell time has elapsed | closes the doors | closes the doors |
| stopped, doors closed | something pending at its floor | opens the doors | opens the doors, records when, serves the call and the destination of that floor |
| stopped, doors closed | nothing pending at its floor, something elsewhere | starts the car | sets the direction, moving, and the arrival at the next floor |
| stopped, doors closed | nothing pending | nothing | |

A moving car always has something pending ahead of it:

- it holds when the car starts, since the direction is chosen towards a pending floor;
- passing a floor preserves it, since the floor passed was not pending;
- nothing pending is removed while the car moves: only "opens the doors" removes, and a
  person only adds.

So the car never runs past the first or the last floor. This holds as long as nothing can
be cancelled.

Two things the first sketch of this table did not say:

- The direction is kept while the car is stopped: the rule for the direction reads it.
- "Moving with nothing pending ahead" is refused when an `Elevator` is constructed, so a
  row in such a state cannot be loaded. "Moving with its doors open" needs no refusal: the
  situation is a sum of three cases, and that one cannot be written (§The car moves).

### The direction

The car keeps its direction while a floor is pending beyond it that way; otherwise it
reverses. The rule is evaluated only by "starts the car". The initial direction is up.

- Nearest first was rejected: it makes the car oscillate, and the car was already meant
  to keep going one way before it reverses (§The car moves floor by floor).
- A car which has been idle for long keeps its last direction as the tie-break. Clearing
  it would add a state, for a case which needs two calls within one tick.

### The choice of the transition lives in the model

`Elevator` answers which transition is due at an instant. It has one method per
transition, and each refuses when it is not due. `clockTicks()` reads the time, loads the
elevator, asks, and then has one branch per transition: apply, write, present. Each
branch is a line of the scenario.

- The methodology starts from procedural use cases and moves behaviour into an aggregate
  on evidence. The walk is that evidence: all five guards read one state and nothing
  else.
- The guards and the effects are laws of the elevator, true under any use case. What
  belongs to the use case is the tick as an interaction: one transition per tick, giving
  up on a conflict, which outcome is presented.
- The check over the reachable states becomes a plain unit test over values, with no
  port mocked: about a thousand states with calls only, when time is left out.

### Every path of a tick presents once

| Outcome | Presenter method | Event |
|---|---|---|
| the car started | `presentCarStarted` | `car-started` |
| a floor was passed | `presentFloorPassed` | `floor-passed` |
| the car stopped | `presentCarStopped` | `car-stopped` |
| the doors opened, the floor is served | `presentDoorsOpened` | `doors-opened` |
| the doors closed | `presentDoorsClosed` | `doors-closed` |
| nothing was due | `presentNothingDue` | none |
| the tick lost a version conflict | `presentTransitionDeferred` | none yet, logged |
| the tick failed | `presentTickFailed` | none, logged once per run of failures |

- A tick on which nothing is due presents that nothing was due, and the presenter
  renders nothing. "Exactly one presentation on every path" has no exception: a use case
  test can then tell "decided that nothing was due" from "fell through", and what to
  render stays the presenter's decision.
- A tick which loses a version conflict presents the transition as deferred. For now the
  presenter logs it. It is the one place where the page could show that a conflict
  happened: its event comes with the conflict demonstrations.
- A tick which fails presents that, and not the error of an interaction (§A tick which
  fails).

### Every event carries the elevator as it stands

Every event carries the whole state of the elevator and its version, the snapshot
included. The name of the event says what just happened.

- The page keeps the highest version it has drawn and ignores anything which is not
  newer. A new connection resets it.
- This answers the snapshot which is overtaken. "Walks up to the elevator" reads the
  state, another thread commits and presents, and the snapshot which follows is older
  than what the page has drawn: it is dropped. So is an event which arrives after a later
  one, since presentations follow commits on different threads, in no guaranteed order.
- Nothing is lost by dropping: the newer state contains the older change.
- A snapshot taken while the car moves has to draw a moving car anyway, so the page
  needs one function which draws a state. Every event reuses it.
- For a moving car the event gives the time left until the arrival, not the instant:
  the page's clock is not the server's. It also gives the travel time of a floor, so the
  page can tell how far along the car is without a constant of its own.

Rejected: events which carry only what changed, with a version. The page would have to
detect a gap and ask for a snapshot again.

### Timing

- **Tick: 100 ms, with a fixed delay**, so a tick never overlaps the previous one. The
  period is a setting of the scheduling adapter: what is due does not depend on it.
- **Travel: 2 s per floor. Dwell: 4 s.** Constants of the model, like the five floors.
- The time is read once per tick, through a driven port. The scenario test controls that
  port. What is due, the instants which are written and the time left which is presented
  all follow from that one reading.
- **Starting: the time of the tick plus the travel time. Passing: the previous planned
  arrival plus the travel time. Opening: the time of the tick.** Lateness cannot
  accumulate within a run, and a stop absorbs it.
- A passed floor is noticed at most one tick late: a pause of 50 ms on average, and the
  next leg is shortened by as much.
- A tick more than one travel time late computes the next arrival from its own time.
  Otherwise the car would jump one floor per tick after a breakpoint or a restart.

### Losing a version conflict

- **A tick gives up.** The next tick decides again on fresh state, 100 ms later.
- **A call is retried.** The intent stays valid whatever else changed, so presenting the
  loss would hand the system's bookkeeping to the person. Each attempt is a fresh load, a
  change, and a transaction block which returns a loss value. After three losses a named
  outcome is presented. A second loss in a row is hardly reachable: the next tick is
  100 ms away.
- The asymmetry: the tick has a next tick, the person has no next press.
- "Registering a call twice changes nothing" moves from the insert into the model.

### A call from the floor where the doors stand open

It is registered like any other. The doors close, then reopen for it: the ordinary
"opens the doors" serves it, and "calls the elevator" needs no special case.

Having such a call hold the doors instead would write what "closes the doors" reads. It
would be a true conflict between the person and the tick, and is a candidate for the
conflict demonstrations.

## Recommended, to follow unless there is a good reason not to

### Behaviour

- Success is presented only after the commit.
- Whatever "closes the doors" reads is written under the same version as whatever a
  door-open button writes. Otherwise pressing "open" and closing the doors can both commit
  (write skew). With one version for the whole elevator this holds by construction.

### Page

- A button press is a `POST` answered with no content; every visible change arrives over
  SSE.
- A new connection replaces the previous emitter: a page reload already opens a second
  one.
- Events are named after what happened, and each carries the state (§Every event carries
  the elevator as it stands). For a moving car, JavaScript sets
  `transform: translateY(...)` on the car's SVG group with a `linear` transition which
  lasts the time left. The server owns timing and arrival.
- A person aboard is drawn inside the car's group and so moves with it. An SVG `clipPath`
  keeps the long cable inside the shaft.
- The panel is labelled "Inside the elevator: Anna" and disabled when she is not aboard.
- A snapshot of the state is sent when the page connects.
- `new SseEmitter(0L)` will do at first. Timeouts and heartbeats come with reconnect
  support.

Untested risk: a passed floor is noticed up to one tick after its arrival, so the car may
pause visibly at every floor, then be put up to 5 units further along (§The car moves). A
tick of 100 ms should hide it (§Timing).

### Tests

- A scenario test with a controllable clock which reads like the use case: it calls each
  step of the person, lets the clock tick, and asserts after each. Extensions are short
  variations.
- A check over the reachable states: no unfinished ride with neither a transition due nor
  an actor able to act. It is a unit test over values (§The choice of the transition
  lives in the model).
- Teaching exercise: put the door-open button under a version of its own, show the write
  skew, move it back.

## Where this meets the methodology

- **No actor assertion.** `clean-ddd-core.md` §3 asks every interaction a person initiates
  to assert its actor through a security port. This demo leaves that out on purpose.
- **A step of the system is not a method.** `clean-ddd-core.md` §Cockburn-Jacobson
  concepts maps an interaction to a `void` method of the input port. The system's lines of
  the scenario get none: they are internal state changes behind the one interaction
  "clock ticks". This is the contrast the demo is about, not an oversight.
- **The clock, not the system, is the actor of the scheduled interaction.**
  `clean-ddd-core.md` §Interaction method names gives `system` for a step run on a
  schedule. That fits a step which is itself the goal, such as an initialisation. Here
  the tick is a stimulus and the steps are its outcomes (§The clock is the actor, and it
  ticks).
- **The choice of the transition lives in the model from the start.**
  `clean-ddd-core.md` §Aggregate emergence starts from procedural use cases over simple
  data structures, and moves behaviour into an aggregate once the use cases have shown
  where it belongs. The first version would then be a private step of the use case. It is
  not: the walk on paper showed where the behaviour belongs before any code was written.
- **A tick on which nothing is due still presents.** `clean-ddd-core.md` §Presentation is
  terminal wants exactly one `present*` on every path. It is kept without exception, also
  for a tick which loses a version conflict, although no actor is waiting: the presenter
  renders nothing.
- **A tick which fails does not present through `presentError`.** `clean-ddd-core.md`
  has the outermost `catch` of an interaction present the error which no interaction has
  named. The outermost `catch` of "clock ticks" names it: the tick failed. The failure is
  the same fallback, under a name which lets the presenter treat a repeated failure
  differently from one the person is waiting for (§A tick which fails).
- **An invalid floor is a presented outcome.** `clean-ddd-core.md` §6 has the input port
  accept the floor as a literal and build the value object inside the interaction, as a
  checkpoint which presents invalid parameters. That the page cannot send a bad floor does
  not change the shape.
- **The state is contested.** The scheduled thread and the person write the same state,
  so `persistence-and-transactions.md` points to the transaction block which returns a
  loss value, with the reaction as a plain statement after it. That value is where "give
  up" and "retry" part ways (§Losing a version conflict).
- **A retry runs the transaction block more than once.** `clean-ddd-core.md` §9 gives an
  interaction which writes one transaction block. A call which loses is retried, so its
  block may run up to three times. Each attempt is a fresh load and a fresh block, at
  most one commits, and there is still one presentation, last.
- **The version orders the events.** `persistence-and-transactions.md` §The real defense
  has the version ride on the model, opaque to the domain. The domain still computes
  nothing with it, but the presenter reads it and the page compares it. This second use
  relies on the version growing by one with every commit of the one row.

## Open questions

- **The doors close whether or not a destination was selected?** Proposed: yes, by time
  alone, with "the doors close before a destination is selected" as an extension. The
  transitions as agreed close them by time alone. The author wants to come back to it.
- **Is the person's whereabouts state of the system?** The page needs it, and so does the
  panel. Entering and exiting have preconditions over the car and the doors. If it is
  state, does it join the elevator's version, which is what orders the events?
- **The remaining extensions**: the doors close before the person enters; the person
  selects the floor the car is on; a call from any floor at any time.
- **When another step of the person loses a version conflict.** A call is retried
  (§Losing a version conflict). Entering, selecting a destination and exiting are decided
  with their interactions: a retry decides again on fresh state, and a precondition may
  no longer hold there.
- **A call which holds the doors.** A call from the floor where the doors stand open
  could reset their dwell instead of being registered. To decide with the conflict
  demonstrations.
- **How the page shows a deferred transition**, and whether a retried call is shown at
  all. To decide with the conflict demonstrations.
- **The page learns of an outage only when the person acts.** A tick which fails sends
  nothing (§A tick which fails): the car stops moving and the page says nothing, until a
  call or a reload fails too. "Out of order" as a state of the page, shown and taken away
  again, belongs with reconnect support.
- **A travel time for the doors.** The doors open and close in no time, and the car can
  start one tick after they have closed. The page slides them in 150 ms for that reason.
  Doors which take time to move would be two more situations and two more transitions.
- **A presenter which cannot reach the page stays silent.** `OpenEmitter` drops the event
  and logs. Nobody is waiting on the other end, but an interaction then ends with no
  presentation the person could see. To revisit with reconnect support.

## Order of work

1. The first vertical: the page, the emitter, "person walks up to the elevator", "person
   calls the elevator". Done.
2. "Clock ticks". Walked through on paper: done, and it decided the shape of the state.
   The implementation is in two parts, with calls only: destinations come with step 3.
   The aggregate, the versioned call and the events which carry the state: done. The
   transitions, the time port, `clockTicks()`, the scheduling adapter, the moving car and
   the doors on the page: done.
3. Entering, selecting a destination, exiting. Next.
4. The conflict demonstrations, and several clients perhaps later.
