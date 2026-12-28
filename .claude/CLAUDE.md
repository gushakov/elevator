<!-- methodology-template: clean-ddd-core-only -->

# Project: elevator

Small, visual, pedagogical demo of Clean DDD with Cockburn-Jacobson use cases. An
elevator serves five floors; the use case is *PersonTakesElevatorRide*. Public showcase
on GitHub, not a production application.

## Methodology in scope

- @~/.claude/methodology/clean-ddd-core.md
- @~/.claude/methodology/persistence-and-transactions.md
- @~/.claude/methodology/testing.md
- @~/.claude/methodology/session-wrap-up.md

These references point at the author's local methodology library. They do not resolve in
a fresh clone and are kept as provenance.

## Project-specific context

Indexed in `.claude/MEMORY.md`:

- `.claude/memory/project-context.md`: stack, packages, commands.
- `.claude/memory/project-context-extended.md`: conventions and recipes.
- `.claude/memory/design-notes.md`: settled decisions with their reasons, open
  questions. Read it before any design or implementation work.

## Working rules

- **Work in phases, discuss before implementing.** No domain, use case or UI code before
  its design is agreed. The next phase starts on the author's word.
- **Public repository.** Tracked files, everything under `.claude/` included, carry no
  machine path, workstation user name, institutional host name, and no internal library,
  tool or project name. Machine-specific notes go in the untracked `CLAUDE.local.md`.
  Run the leak scan of `project-context-extended.md` before every commit proposal.
- **Plain issues.** `gh issue create`, with no sprint or external tracker step.
- No security, no ZK, no BPMN: those methodology modules do not apply.

## Build

Java 25, Maven. The project reads no external Spring configuration. How Maven is invoked
on a given workstation is machine-specific and lives in the untracked `CLAUDE.local.md`
at the project root: read it before the first Maven command of a session.

## On-demand resources

- `~/.claude/methodology/INDEX.md`: map of all methodology modules.
- `~/.claude/methodology-log.md`: cross-project learning journal (maintainer-curated; read-only here).
