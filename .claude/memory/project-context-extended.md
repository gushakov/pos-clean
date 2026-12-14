# pos-clean — project context (extended)

> **Charter — deep reference for current facts, recipes, conventions.**
> This file owns the **on-demand deep reference** for what exists today: domain
> model overview, use-case inventory, infrastructure adapters, persistence /
> security / frontend / test specifics, code conventions (Lombok shape, mapper
> wiring, naming patterns), end-to-end recipes, and recorded methodology
> deviations.
>
> - Update when a convention changes, a pattern is added, a new adapter family
>   appears, or a recipe needs revising.
> - Facts only. Rationale ("why we chose X over Y") belongs in `design-notes.md`.
> - Quick-reference one-liners belong in `project-context.md`, not here.

## Domain model overview

No domain model exists yet. The requirements source is Larman's UC1, indexed in
`uc1-process-sale.md`.

## Use case inventory

- `welcome` — `userVisitsWelcomePage`: presents the welcome page. Minimal: it exists to
  exercise the presentation infrastructure and carries no actor assertion yet.

Process Sale interactions are to be cut during the design session.

## Infrastructure adapters

- `infrastructure.adapter.web` — the only adapter family so far (driving side and
  presenters). See §Presentation infrastructure.

## Persistence specifics

The database is PostgreSQL; its schema is owned by Flyway. There is no persistence
adapter, no port and no table yet.

- **Development database** — `docker-compose.yaml`, service `db`, container
  `posclean-db`, image `postgres:15.12`, database `poscleandb`, user `postgres`, host
  port 5433 (container port 5432), named volume `postgres-data`.
  `spring.datasource.*` in `application.properties` points at it.
- **Read-only role** — `.claude/init-pg-readonly.sql` is mounted into the container's
  init directory and creates `claude_readonly` (connect, schema usage, `SELECT` by
  default privileges on what `postgres` creates later). It runs only when the data
  volume is empty: a change to the script needs the volume recreated.
- **MCP** — `.mcp.json` declares the `postgres` server with that role.
- **Flyway** — auto-configured by `spring-boot-starter-flyway` and migrating at startup
  from `classpath:db/migration`. The directory does not exist yet, so Flyway logs
  `No migrations found` at WARN and applies nothing.
- **Not declared yet** — Spring Data JDBC, MapStruct, a transaction port.

## Security specifics

`SecurityConfig` declares the filter chain: `/` and `/webjars/**` are `permitAll`, any
other request requires authentication, with Spring Security's default login form. No
`UserDetailsService` is declared, so Boot still creates its single generated user (name
`user`, password printed at startup). Decided, not yet written: in-memory user details
for two users, one `Cashier` and one `Manager`. UC1's precondition is "Cashier is
identified and authenticated".

## Presentation infrastructure

The flow of a request is one-way: **Controller → Use Case → Presenter → view**. Nothing
is returned to Spring Web MVC to render.

- **`@WebController`** — the project's controller stereotype (`@Controller` +
  `@ResponseBody`). Handler methods are `void`; `@ResponseBody` is what marks the
  request as handled, so the `DispatcherServlet` neither derives a view name from the
  path nor renders. Plain `@Controller` / `@RestController` are forbidden by
  `ArchitectureTest`, as is a non-`void` public method in a `@WebController`.
- **Controller** — a singleton holding `ObjectProvider<XxxInputPort>`; a handler method
  calls `useCase.getObject().<interaction>(...)`, which yields a fresh prototype use
  case. One handler method, one interaction.
- **Presenter** — a singleton `@Component` extending `AbstractWebPresenter` and
  implementing the use case's presenter port. It inherits `presentError(Exception)` and
  the `render(...)` methods. A presenter is stateless.
- **`ViewRenderer`** — writes the response. It resolves views with Boot's
  `ThymeleafViewResolver` and renders them through Spring's `FragmentsRendering`
  (`resolveNestedViews`, then `render`), so templates get the same context as with a
  controller-returned view name: request context, locale, conversion service, CSRF
  token in forms, versioned resource URLs. It reaches the current request and response
  through Spring's injected request-bound proxies.

Rendering API (from a presenter):

| Call | Use |
|---|---|
| `render("goal/view")` | a template, or `"goal/view :: fragment"` |
| `render("goal/view", model)` | the same with a model |
| `render(FragmentsRendering.fragment(..).fragment(..).header("HX-Trigger", ..).status(..).build())` | several fragments in one response (htmx out-of-band swaps), response headers, status |

Guarantees of `ViewRenderer`, each covered in `OneWayFlowIT`:

- The first rendering of a request is the only one. A second call is logged at ERROR
  and ignored (request attribute flag).
- A failure to render is never thrown to the presenter. The response is reset and the
  error view `common/error` is rendered with status 500; if that fails too, a bare 500.
- `presentError` logs the exception and renders `common/error` with status 500. The
  exception message is not shown.

`spring.thymeleaf.servlet.produce-partial-output-while-processing=false` is required by
the second guarantee: a template is fully processed before a byte is written, so a
failing template leaves the response uncommitted.

Recipe — a new presented outcome: add `present*` to the use case's presenter port, call
it as the last statement of the interaction's branch, implement it in the presenter
with one `render(...)`, add the template under `templates/<summarygoal>/`.

## Frontend specifics

- Thymeleaf templates rendered on the server; htmx swaps fragments.
- Bootstrap 5 for styling.
- The response carries the controls for every option the actor has next (HATEOAS); the
  set of controls is decided by the use case and handed to the presenter.
- No client-side logic: no JavaScript holding domain, validation or workflow rules.

Static assets come from WebJars, referenced without a version through `th:href` /
`th:src`: `@{/webjars/bootstrap/css/bootstrap.min.css}`,
`@{/webjars/htmx.org/dist/htmx.min.js}`. The rendered URL carries the version.

## Test specifics

- **Two families.** A class named `*Test` runs in the `test` phase (surefire) and needs
  no Docker. A class named `*IT` runs in the `verify` phase (failsafe): it starts the
  application context, which needs a database.
- **`AbstractPostgresIT`** (`src/test/java/.../infrastructure/`) — base class of every
  `*IT`. It starts one PostgreSQL container (Testcontainers, image `postgres:15.12`) in
  a static initializer, shared by the whole run, and exposes it with
  `@ServiceConnection`, which replaces `spring.datasource.*`. The compose database is
  never used by a test. Every `@SpringBootTest` class extends it.
- The container class is `org.testcontainers.postgresql.PostgreSQLContainer`
  (Testcontainers 2, not generic), from the module `testcontainers-postgresql`.
- `PersistenceSetupIT` pins the setup: the datasource is PostgreSQL and the `Flyway`
  bean exists with nothing pending.
- `OneWayFlowIT` registers a test-only `@WebController` which drives `ViewRenderer`
  directly, with templates under `src/test/resources/templates/test/`.
- `OneWayFlowIT` runs with `@WithMockUser`: its probe URLs are not open.
- There is no bare context-load test; the `@SpringBootTest` classes cover startup.
- After renaming or deleting a test class, build with `clean`: the old `.class` stays
  in `target/test-classes` and still runs.

## Dependencies

| Concern | Artifact | Version |
|---|---|---|
| Spring MVC + embedded Tomcat | `spring-boot-starter-webmvc` | Boot-managed |
| Thymeleaf | `spring-boot-starter-thymeleaf` | Boot-managed |
| Spring Security | `spring-boot-starter-security` | Boot-managed |
| `sec:*` attributes in templates | `thymeleaf-extras-springsecurity6` | Boot-managed |
| `hx:*` dialect, htmx request/response helpers | `io.github.wimdeblauwe:htmx-spring-boot-thymeleaf` | `${htmx.spring.boot.version}` 6.0.1 |
| Version-less WebJar URLs | `org.webjars:webjars-locator-lite` | Boot-managed |
| htmx script | `org.webjars.npm:htmx.org` | `${htmx.version}` 4.0.2 |
| Bootstrap | `org.webjars:bootstrap` | `${bootstrap.version}` 5.3.8 |
| Flyway auto-configuration, JDBC, HikariCP | `spring-boot-starter-flyway` | Boot-managed |
| Flyway's PostgreSQL module | `org.flywaydb:flyway-database-postgresql` | Boot-managed |
| JDBC driver | `org.postgresql:postgresql` (runtime) | Boot-managed |
| Test slices | `spring-boot-starter-test`, `-webmvc-test`, `-security-test` | Boot-managed |
| PostgreSQL container for `*IT` | `org.testcontainers:testcontainers-postgresql`, `spring-boot-testcontainers` | Boot-managed |
| Architecture tests | `com.tngtech.archunit:archunit-junit5` | `${archunit.version}` 1.5.1 |

Notes:

- `htmx-spring-boot` 6.0.1 is the release line for **htmx 4.x** and Spring Boot 4.1.x
  (compatibility table in the library README). `petstore-clean` used the 4.0.x line with
  htmx 2.0.2; its templates are not a drop-in reference for htmx attributes.
- `htmx-spring-boot-thymeleaf` brings `htmx-spring-boot` transitively; there is no
  direct entry for the latter.
- `spring-boot-starter-flyway` brings `spring-boot-starter-jdbc` (and so the datasource
  auto-configuration) transitively; there is no direct JDBC starter entry.
- `maven-failsafe-plugin` is declared with the `integration-test` and `verify` goals;
  its version is Boot-managed.
- The `maven-compiler-plugin` block redeclares `default-compile` / `default-testCompile`
  only to set the Lombok annotation-processor path (Spring Initializr output).

## Non-obvious conventions

None recorded yet.
