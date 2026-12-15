POS with Clean DDD
---

A demonstration of the Clean DDD approach on a very well-known example: the *Process Sale* use case of the NextGen POS
system from Craig Larman's *Applying UML and Patterns*.

The fully dressed use case (main success scenario and all extensions) is in chapter 6 of the book:
[Applying Evolutionary Use Cases](https://www.craiglarman.com/wiki/downloads/applying_uml/larman-ch6-applying-evolutionary-use-cases.pdf).

### What this project shows

- **Use cases as first-class implementation artifacts.** Actor-driven, interaction-based use cases written directly
  from the steps and extensions of Larman's text.
- **Presentation without logic leak.** The UI is generated strictly on the server. Every option available to the
  actor is decided by a use case and sent to the browser as a hypermedia control (HATEOAS). The browser displays
  HTML, and that is all it does.
- **No duplicated rules.** A typical SPA (React) client ends up re-implementing domain, validation and workflow
  rules which the server already owns. Here there is no client-side logic to keep in sync: all logic and all
  decisions live in the use cases.

### Stack

- Java 25, Spring Boot 4
- Thymeleaf with htmx ([htmx-spring-boot](https://github.com/wimdeblauwe/htmx-spring-boot))
- Bootstrap 5
- Spring Security, with in-memory users for the actors of the use case: two `Cashier`s (`cashier`, `cashier2`)
  and a `Manager` (`manager`), each with its name as password
- PostgreSQL, with the schema managed by Flyway

### Running locally

Requirements: JDK 25, Maven and Docker.

```bash
docker compose up -d      # PostgreSQL on localhost:5433
mvn spring-boot:run       # http://localhost:8080
```

`mvn verify` runs the integration tests against a throwaway PostgreSQL container (Testcontainers): it needs a
running Docker daemon, not the database above.

### Status

Project setup. The first use case will be a simple `welcome` page; *Process Sale* follows.
