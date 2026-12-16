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
| Security | Spring Security, form login, three in-memory users; `thymeleaf-extras-springsecurity6` |
| Lombok | Boot-managed, annotation processor configured |
| Tests | JUnit 5, `spring-boot-starter-webmvc-test`, `-security-test`, ArchUnit 1.5.1, Testcontainers (PostgreSQL) for `*IT` |
| Database | PostgreSQL 15.12 from `docker-compose.yaml` (host port **5433**, database `poscleandb`) |
| Schema | Flyway (`spring-boot-starter-flyway`), `src/main/resources/db/migration` (`V1.0__sale.sql`, `V2.0__sale_lines.sql`, `V3.0__sale_status_and_tax.sql`, `V4.0__manager_override.sql`) |
| Persistence adapter | Spring Data JDBC (`spring-boot-starter-data-jdbc`) + MapStruct 1.6.3 |
| Identifiers | JNanoID 2.0.0 (`com.aventrix.jnanoid:jnanoid`): short random strings |

`/` and `/webjars/**` are open; every other URL requires login (see extended §Security).
Which actor may perform an interaction is asserted in the use case.

## Package structure

Root package `com.github.posclean` (holds `PosCleanApplication`).

| Package | Content |
|---|---|
| `core.model` | `InvalidDomainObjectError`, `InvalidStateTransitionError`, `DomainValidation` |
| `core.model.sale` | `Sale`, `SaleId`, `SaleLine`, `Quantity`, `SaleStatus` |
| `core.model.item` | `ItemId` |
| `core.model.money` | `Money` |
| `core.model.user` | `UserId` |
| `core.port` | `ErrorHandlingPresenterOutputPort` |
| `core.port.security` | `SecurityOperationsOutputPort`, `SecurityError` and its four subtypes |
| `core.port.persistence` | `PersistenceGatewayOutputPort`, `PersistenceOperationsError` |
| `core.port.concurrency` | `OptimisticLockingError` |
| `core.port.catalog` | `CatalogOperationsOutputPort`, `CatalogItem` (boundary object) |
| `core.port.tax` | `TaxOperationsOutputPort` |
| `core.port.ids` | `IdsOperationsOutputPort` |
| `core.port.transaction` | `TransactionOperationsOutputPort`, `TransactionOperationsError` |
| `core.usecase` | `SubcaseAlreadyPresented` (the marker a subcase throws once it has presented) |
| `core.usecase.welcome` | `WelcomeInputPort`, `WelcomeUseCase`, `WelcomePresenterOutputPort` |
| `core.usecase.checkout` | `ProcessSaleInputPort`, `ProcessSaleUseCase`, `ProcessSalePresenterOutputPort`, `ProcessSaleOption` |
| `core.usecase.continuesale` | subcase: `ContinueSaleSubcase`, `ContinueSalePresenterOutputPort` |
| `infrastructure.config` | `UseCaseConfig` (composition root), `SecurityConfig` (filter chain, users), `StalePageAccessDeniedHandler` |
| `infrastructure.adapter.web` | `@WebController`, `ViewRenderer`, `AbstractWebPresenter` |
| `infrastructure.adapter.web.welcome` | `WelcomeController`, `WelcomePresenter` |
| `infrastructure.adapter.web.checkout` | `ProcessSaleController`, `ProcessSalePresenter`, the view models `SaleView`, `SaleLineView`, `CheckoutView` |
| `infrastructure.adapter.persistence` | `PostgresPersistenceAdapter`, `DbMapper`, `SaleDbEntity`, `SaleLineDbEntity`, `SaleDbEntityRepository` |
| `infrastructure.adapter.catalog` | `InMemoryCatalogAdapter` (stub) |
| `infrastructure.adapter.tax` | `FlatRateTaxAdapter` (stub) |
| `infrastructure.adapter.ids` | `JNanoIdsAdapter` |
| `infrastructure.adapter.transaction` | `SpringTransactionAdapter` |
| `infrastructure.adapter.security` | `SpringSecurityAdapter`, `ManagerOverrideCodes` (stub registry of override codes) |

Templates: `src/main/resources/templates/<summarygoal>/`, shared ones in `common/`.

## Entry points

- Main class: `com.github.posclean.PosCleanApplication`.
- `src/main/resources/application.properties`: application name, the datasource of the
  docker-compose database, one Thymeleaf setting.
- `GET /` → `WelcomeController` → `WelcomeUseCase` → `WelcomePresenter` → `welcome/home`.
- `GET /checkout`, `POST /sales`, `GET /sales/{saleId}`, `POST /sales/{saleId}/lines`,
  `POST /sales/{saleId}/end-of-item-entry`, `POST /sales/{saleId}/override` and
  `POST /sales/{saleId}/lines/at-manual-price`
  → `ProcessSaleController` → `ProcessSaleUseCase` → `ProcessSalePresenter` →
  `checkout/checkout`, `checkout/sale`, `checkout/sale-page`. A template is handed a
  view model and nothing of the core (see extended §Frontend specifics).
- Unit tests (`test` phase, no Docker): `ArchitectureTest` (ArchUnit), one `*UseCaseTest`
  per use case, one `*SubcaseTest` per subcase, `ProcessSaleOptionTest`, `SaleTest`,
  `MoneyTest`, `SpringSecurityAdapterTest`,
  `JNanoIdsAdapterTest`, `InMemoryCatalogAdapterTest`, `FlatRateTaxAdapterTest`,
  `ProcessSalePresenterTest` (what a template is handed), `TemplateGrammarTest` (how a
  template may be written).
- Integration tests (`verify` phase, application context + PostgreSQL container):
  `OneWayFlowIT` (rendering through MockMvc), `SecurityConfigIT`, `PersistenceSetupIT`,
  `ProcessSaleIT` (HTTP to database and back), one `*AdapterIT` per database-backed
  adapter.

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
| `Cashier` | primary actor | in-memory users `cashier` and `cashier2`, role `CASHIER` |
| `Manager` | authorizes override operations, at the register of a Cashier | by the override code `4711`, typed in the Cashier's session; also the in-memory user `manager`, role `MANAGER`, who is refused at the checkout |

Each demo user's password is its name. The override code is declared next to the users,
in `SecurityConfig`.

## Use case index

| Use case | Status |
|---|---|
| `welcome` — `userVisitsWelcomePage`, one Bootstrap page | implemented; open to anyone, links to the checkout |
| `checkout` — Process Sale (Larman UC1) | seven interactions of about 25: `cashierVisitsCheckout`, `cashierStartsNewSale`, `cashierRequestsRecovery`, `cashierEntersItem`, `cashierEndsItemEntry`, `managerAuthorizesOverride`, `cashierEntersItemAtManualPrice`. Requirements in `uc1-process-sale.md`, the agreed cut in `design-notes.md` §Cut of UC1 into interactions |
| `continuesale` — subcase `cashierContinuesSale(saleId)` | implemented; the opening of every interaction of `checkout` which acts on an existing sale |
