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

No `core/usecase` package exists yet. Planned: `welcome` (first), then the Process Sale
interactions, to be cut during the design session.

## Infrastructure adapters

None yet.

## Persistence specifics

None. No database, driver, Spring Data or Flyway dependency is declared.

## Security specifics

`spring-boot-starter-security` is on the classpath with **no security configuration
class**, so Boot's defaults apply: every request requires authentication and a single
generated user is created at startup. Decided, not yet written: in-memory user details
for two users, one `Cashier` and one `Manager`. UC1's precondition is "Cashier is
identified and authenticated".

## Frontend specifics

No template or controller exists yet. Decided:

- Thymeleaf templates rendered on the server; htmx swaps fragments.
- Bootstrap 5 for styling.
- The response carries the controls for every option the actor has next (HATEOAS); the
  set of controls is decided by the use case and handed to the presenter.
- No client-side logic: no JavaScript holding domain, validation or workflow rules.

Static assets come from WebJars. With `webjars-locator-lite` on the classpath the
version segment is omitted from URLs: `/webjars/bootstrap/css/bootstrap.min.css`,
`/webjars/htmx.org/dist/...` (the file name inside the htmx 4 WebJar has not been
checked yet — look in the jar before writing the `<script>` tag).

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
| Test slices | `spring-boot-starter-test`, `-webmvc-test`, `-security-test` | Boot-managed |
| Architecture tests | `com.tngtech.archunit:archunit-junit5` | `${archunit.version}` 1.5.1 |

Notes:

- `htmx-spring-boot` 6.0.1 is the release line for **htmx 4.x** and Spring Boot 4.1.x
  (compatibility table in the library README). `petstore-clean` used the 4.0.x line with
  htmx 2.0.2; its templates are not a drop-in reference for htmx attributes.
- `htmx-spring-boot-thymeleaf` brings `htmx-spring-boot` transitively; there is no
  direct entry for the latter.
- The `maven-compiler-plugin` block redeclares `default-compile` / `default-testCompile`
  only to set the Lombok annotation-processor path (Spring Initializr output).

## Non-obvious conventions

None recorded yet.
