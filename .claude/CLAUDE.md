<!-- methodology-template: clean-ddd-core-only -->

# Project: pos-clean

Clean DDD demo project: Craig Larman's *Process Sale* (NextGen POS) use case implemented
with actor-driven, interaction-based use cases and a strictly server-rendered
htmx + Thymeleaf UI. Public showcase hosted on GitHub, not a production application.

## Methodology in scope

- @~/.claude/methodology/clean-ddd-core.md
- @~/.claude/methodology/persistence-and-transactions.md
- @~/.claude/methodology/security.md
- @~/.claude/methodology/testing.md
- @~/.claude/methodology/subcases.md
- @~/.claude/methodology/session-wrap-up.md

Two additions to the `clean-ddd-core-only` template: `security.md`, since the project
authenticates `Cashier` and `Manager` with Spring Security, and the opt-in `subcases.md`,
since the interactions on a sale open with `ContinueSaleSubcase`.

## Project-specific context

See `.claude/memory/project-context.md` and `.claude/memory/project-context-extended.md`
in this repository. Deep-dive narrative documents also live under `.claude/memory/`:

- `.claude/memory/design-notes.md` — rationale, open threads.
- `.claude/memory/uc1-process-sale.md` — working index of Larman's UC1 (main scenario
  steps and every extension, by their original labels). Read it before any design or
  implementation work on a sale interaction.

## Notes

- **Presentation is the point of this project.** All UI is generated server-side
  (Thymeleaf fragments swapped by htmx). Every option the actor may take next is
  decided in a use case and rendered as a hypermedia control (HATEOAS); the browser
  displays HTML and nothing else. No domain, validation or workflow rule is written in
  client-side JavaScript.
- **A template decides nothing.** It is handed a view model, built by its presenter
  from the outcome of the use case, and moves it to the page: it is never handed a
  type of the core, and its expressions are plain paths into the view. The presenter
  reads the options it was handed and facts of the model; it asks a model no yes-or-no
  question. `TemplateGrammarTest` and `ArchitectureTest` hold both rules. The
  conventions are in `project-context-extended.md` §Frontend specifics.
- **Public repository.** Tracked files (including everything under `.claude/`) carry no
  machine path, workstation user name, institutional host name or internal library /
  project name. Machine-specific notes go in the untracked `CLAUDE.local.md`.
- No ZK, no BPMN: `zk-integration.md` and `bpmn-integration.md` do not apply. There is
  no methodology module for htmx/Thymeleaf; project conventions for it are recorded in
  `project-context-extended.md` as they are decided.

## Build

Java 25, Maven. The project reads no external Spring configuration. How Maven is
invoked on a given workstation (JDK location, wrapper script, environment quirks) is
machine-specific and lives in the untracked `CLAUDE.local.md` at the project root —
read it before the first Maven command of a session.

## On-demand resources

- `~/.claude/methodology/INDEX.md` — map of all methodology modules.
- `~/.claude/methodology-log.md` — cross-project learning journal (maintainer-curated; read-only here).
