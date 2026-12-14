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
- **Persistence.** Not decided. UC1's success guarantee requires the sale to be saved,
  and `*b` requires state recoverable from any step.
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
