# pos-clean — design notes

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

## Project overview

`pos-clean` is a demonstration project. Its purpose is to show how Clean DDD works on an
example most developers already know: Craig Larman's fully dressed *Process Sale* use
case for the NextGen POS. The example was picked because it is widely read and because
its extensions branch deeply — it gives actor-driven, interaction-based use cases
something real to do. The project is at the setup stage: a generated Spring Boot
skeleton, no domain code.

## Why server-side presentation, HATEOAS and htmx

The project gives specific attention to **presentation**. In the usual SPA (React)
architecture the client inevitably duplicates rules the server already owns: domain
rules, validation, and workflow rules deciding which action is available next. That
duplication is the logic leak this project sets out to eliminate *completely*.

The means: the UI is strictly server-generated. A use case makes every decision,
including which options the actor has next; the presenter renders them as hypermedia
controls in an htmx/Thymeleaf fragment; the browser displays HTML and nothing more.
htmx is what makes this practical without full page reloads while keeping the client
free of application logic.

## Why the presenter renders through Spring's view machinery

Spring Web MVC's idiom is a controller returning a view name or a model, which hands
control back up to the `DispatcherServlet`. The methodology needs the opposite: the
controller's job ends with the call, and the presenter performs the terminal act.

`petstore-clean` solved it by having the presenter build a Thymeleaf `WebContext` by
hand and call the template engine on the raw response. That works for plain templates
but steps outside Spring's Thymeleaf integration: no request context (so no CSRF token
injected in forms, which matters here because Spring Security is on), a hard-coded
locale, no way to send several fragments or htmx response headers, and a failing
template propagates back into the use case as an exception.

Here the presenter stays the one who renders, but it drives Spring's own `View`
objects: `FragmentsRendering` (Spring 6.2+) is a `View`, so it can be resolved and
rendered from anywhere, not only returned from a handler. The one-way flow is kept and
nothing of the framework integration is lost.

Presenters are singletons, unlike `petstore-clean`'s request-scoped ones: the only
per-request state is the response, and Spring's injected proxies already scope it. Use
cases remain prototypes.

The "first rendering wins" guard and the "never throw back" rule make two methodology
rules mechanical on the driven side: presentation is terminal, and no exception returns
from presenter to use case.

## Why the sale lives in the database and not in a session

Decided in the design session of 2026-12-14. An interaction holds no conversational
state: it loads the sale by its ID, acts, saves, presents. The HTTP session carries the
authenticated user and nothing else.

Three of Larman's extensions then stop being separate mechanisms: recovery after a
failure (`*b`), suspending a sale (3-6c) and resuming it on another register (1a) are
each a load by ID. A sale kept in a session would have needed one mechanism per
extension.

The sale ID is explicit in the URL of every control the presenter renders. The
alternative, "the current sale of this cashier" resolved from the principal, would have
made one-sale-per-cashier a structural assumption instead of a rule. With the ID in the
URL the hypermedia is the back-channel: a raw token, relayed by the controller and
checked again against the stored state.

## Why the model is not written first

Larman's book gives a complete domain model for this use case, in Java. It is
deliberately not taken as the starting point. Use cases come first here; a model type is
created when an interaction must persist or present it, and behaviour moves onto a model
when a second interaction needs the same computation. Which of Larman's classes survive
is something the project is meant to show, not assume.

The actors are `Cashier` and `Manager` only. The Customer is a stakeholder who acts
through the Cashier; there is no self-service checkout.

## Persistence setup choices

- **PostgreSQL in Docker, not an embedded database.** The schema is a design artifact
  written by hand in Flyway migrations, and it is inspected as the project grows; a real
  server makes that natural. The setup mirrors `game-clean`.
- **Tests own their database.** A test which starts the application context gets a
  PostgreSQL container from Testcontainers, never the compose database: the compose
  volume keeps rows between runs and is shared with the running application, so a test
  against it would not start from a known state.
- **`*IT` naming and failsafe.** The tests which need the container run in `verify`, so
  `mvn test` stays runnable without Docker.
- **Host port 5433.** The compose database can run next to another local PostgreSQL
  (the sibling demo's, for one) on 5432.
- **No table yet, and no Spring Data JDBC.** The setup stops at a datasource and Flyway.
  The first migration, the persistence port and its adapter arrive with the first
  interaction which saves something.

## Methodology assessment

Nothing to assess yet — no use case code exists. Template `clean-ddd-core-only` was
chosen as the closest fit (no ZK, no BPMN), with `security.md` added for
the `Cashier` / `Manager` roles. No methodology module covers htmx/Thymeleaf
presentation; this project is where those conventions get worked out.

## Open threads

- **Scope of UC1.** Which extensions the demo implements, and in which order. Larman
  himself leaves 7c (check) and 7d (debit) as stubs.
- **Cutting UC1 into interactions.** UC1 is one user-goal use case spanning many
  Cashier–System exchanges; how it maps to interaction methods is the subject of the
  design session.
- **Manager override (`*a`).** How "System enters Manager-authorized mode" on a
  Cashier's register maps onto two Spring Security users, and whether override logic
  shared across extensions (3a-2b, 3-6a, 4a) calls for `subcases.md`.
- **Errors under htmx.** `presentError` answers 500 with the error fragment. Where that
  fragment lands for an htmx request (target, retarget header, htmx 4's handling of
  error statuses) is not designed yet.
- **Welcome actor.** `userVisitsWelcomePage` asserts no actor; it needs revisiting once
  the security port and the `Cashier` / `Manager` users exist.
- **Persistence adapter.** The database is set up (see §Persistence setup choices); the
  gateway port, Spring Data JDBC, MapStruct and the transaction port are still to come,
  with the first interaction which writes.
- **External systems.** Accounting, Inventory, tax calculator and Payment Authorization
  Service are driven ports; whether they get stub adapters only is undecided.

## Comparisons to reference projects

- `petstore-clean` (not in the methodology catalog) — earlier
  Clean DDD + htmx + Thymeleaf demo on Boot 3.5 / htmx 2. Same UI technology, older
  versions; not yet compared in detail.
- `trip-flow` — the catalog's Thymeleaf-frontend reference.

## ADRs

This project does not currently maintain a `doc/decisions/` directory. If formal ADRs
are introduced, link them from here.
