# pos-clean — project context (short)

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

A public demo of the Clean DDD methodology on Craig Larman's *UC1: Process Sale*
(NextGen POS, *Applying UML and Patterns*, ch. 6), with a server-rendered
htmx + Thymeleaf UI. Tutorial/showcase, not production.

## Stack

| Concern | Value |
|---|---|
| Java | 25 |
| Spring Boot | 4.1.3 (`spring-boot-starter-parent`) |
| Build | Maven (no Maven wrapper in the repository) |
| Web | Spring MVC (`spring-boot-starter-webmvc`), Thymeleaf |
| htmx | 4.0.2 (WebJar) + `htmx-spring-boot-thymeleaf` 6.0.1 |
| Styling | Bootstrap 5.3.8 (WebJar, `webjars-locator-lite` for version-less URLs) |
| Security | Spring Security + `thymeleaf-extras-springsecurity6` |
| Lombok | Boot-managed, annotation processor configured |
| Tests | JUnit 5, `spring-boot-starter-webmvc-test`, `-security-test`, ArchUnit 1.5.1, Testcontainers (PostgreSQL) for `*IT` |
| Database | PostgreSQL 15.12 from `docker-compose.yaml` (host port **5433**, database `poscleandb`) |
| Schema | Flyway (`spring-boot-starter-flyway`), `src/main/resources/db/migration` — no migration yet |
| Persistence adapter | none yet; Spring Data JDBC + MapStruct come with the first persisted aggregate |

`/` and `/webjars/**` are open; every other URL requires login (see extended §Security).

## Package structure

Root package `com.github.posclean` (holds `PosCleanApplication`).

| Package | Content |
|---|---|
| `core.port` | `ErrorHandlingPresenterOutputPort` |
| `core.usecase.welcome` | `WelcomeInputPort`, `WelcomeUseCase`, `WelcomePresenterOutputPort` |
| `infrastructure.config` | `UseCaseConfig` (composition root), `SecurityConfig` |
| `infrastructure.adapter.web` | `@WebController`, `ViewRenderer`, `AbstractWebPresenter` |
| `infrastructure.adapter.web.welcome` | `WelcomeController`, `WelcomePresenter` |

Templates: `src/main/resources/templates/<summarygoal>/`, shared ones in `common/`.
No `core.model` yet.

## Entry points

- Main class: `com.github.posclean.PosCleanApplication`.
- `src/main/resources/application.properties`: application name, the datasource of the
  docker-compose database, one Thymeleaf setting.
- `GET /` → `WelcomeController` → `WelcomeUseCase` → `WelcomePresenter` → `welcome/home`.
- Unit tests (`test` phase, no Docker): `ArchitectureTest` (ArchUnit), `WelcomeUseCaseTest`.
- Integration tests (`verify` phase, application context + PostgreSQL container):
  `OneWayFlowIT` (rendering through MockMvc), `SecurityConfigIT`, `PersistenceSetupIT`.

## Run and test

- `docker compose up -d` starts the development database; `spring-boot:run` needs it.
- Maven goals: `verify` (needs a running Docker daemon, not the compose database),
  `spring-boot:run`, `test -Dtest=<TestClass>`, `verify -Dit.test=<ITClass>`.
- A JDK 25 is required. The exact invocation on this workstation is in the untracked
  `CLAUDE.local.md` (see `.claude/CLAUDE.md` §Build).
- `.mcp.json` declares a `postgres` MCP server on the compose database, with the
  read-only role `claude_readonly`.

## Repo and workflow

- Git repository, **public** on GitHub. Tracked files carry nothing machine-specific or
  institutional (see `.claude/CLAUDE.md` §Notes).
- Remote `origin` is `github.com/gushakov/pos-clean`. Branches: `main` and `dev`; work
  happens on `claude/<issue>_*` branches cut from `dev`, with pull requests against `dev`.
- `petstore-clean` is an earlier Clean DDD + htmx + Thymeleaf demo by the same author
  (Boot 3.5, htmx 2).

## Actors and roles

| Actor | Role in UC1 | Authentication |
|---|---|---|
| `Cashier` | primary actor | Spring Security, in-memory user details (not configured yet) |
| `Manager` | performs override operations | Spring Security, in-memory user details (not configured yet) |

## Use case index

| Use case | Status |
|---|---|
| `welcome` — `userVisitsWelcomePage`, one Bootstrap page | implemented, minimal (no actor assertion yet) |
| Process Sale (Larman UC1) | to be designed — see `uc1-process-sale.md` |
