POS with Clean DDD
---

A demonstration of the Clean DDD approach on a very well-known example: the *Process Sale* use case of the NextGen POS
system from Craig Larman's *Applying UML and Patterns*.

The fully dressed use case (main success scenario and all extensions) is in chapter 6 of the book:
[Applying Evolutionary Use Cases](https://www.craiglarman.com/wiki/downloads/applying_uml/larman-ch6-applying-evolutionary-use-cases.pdf).

### What this project shows

- **Use cases as first-class implementation artifacts.** Actor-driven, interaction-based use cases written directly
  from the steps and extensions of Larman's text. One input port has a method per interaction, named for the actor
  who initiates it and labelled with Larman's step or extension.
- **The process as a function of stored state.** An interaction holds no conversation: it loads the sale, acts,
  saves and presents. Which steps a sale offers next is one function of what is stored. It is used twice: to
  render the controls of a page, and to check the step an actor takes when the request comes back.
- **Presentation without logic leak.** The UI is generated strictly on the server. Every option available to the
  actor is decided by a use case and sent to the browser as a hypermedia control (HATEOAS). The browser displays
  HTML, and that is all it does.
- **Templates which decide nothing.** A presenter turns the outcome of a use case into a view model of texts and
  flags, and a Thymeleaf template moves it to the page. A template is never handed the domain model, and a test
  holds every template to a grammar in which a decision cannot be written.
- **No duplicated rules.** A typical SPA (React) client ends up re-implementing domain, validation and workflow
  rules which the server already owns. Here there is no client-side logic to keep in sync: all logic and all
  decisions live in the use cases.

### Where to look

Java paths are relative to `src/main/java/com/github/posclean`:

| What | Where |
|---|---|
| The use case as an interface: who does what | `core/usecase/checkout/ProcessSaleInputPort.java` |
| The interactions, step by step | `core/usecase/checkout/ProcessSaleUseCase.java` |
| What an actor can be shown | `core/usecase/checkout/ProcessSalePresenterOutputPort.java` |
| Which steps a sale offers next | `core/usecase/checkout/ProcessSaleOption.java` |
| The sale, its states and its transitions | `core/model/sale/Sale.java` |
| From an outcome to a view model | `infrastructure/adapter/web/checkout/ProcessSalePresenter.java`, `SaleView.java` |
| From a view model to a page | `src/main/resources/templates/checkout/sale.html` |

The reasons behind the design, and the questions which are still open, are in
[.claude/memory/design-notes.md](.claude/memory/design-notes.md).

### Stack

- Java 25, Spring Boot 4
- Thymeleaf with htmx ([htmx-spring-boot](https://github.com/wimdeblauwe/htmx-spring-boot))
- Bootstrap 5
- Spring Security, with in-memory users for the actors of the use case: two `Cashier`s (`cashier`, `cashier2`)
  and a `Manager` (`manager`), each with its name as password
- PostgreSQL, with the schema managed by Flyway
- ArchUnit, for the rules of the architecture which a compiler does not check

### Running locally

Requirements: JDK 25, Maven and Docker.

```bash
docker compose up -d      # PostgreSQL on localhost:5433
mvn spring-boot:run       # http://localhost:8080
```

`mvn verify` runs the integration tests against a throwaway PostgreSQL container (Testcontainers): it needs a
running Docker daemon, not the database above. `mvn test` runs the unit tests alone, without Docker.

To try it: sign in as `cashier` (password `cashier`) and start a sale. The stub catalog knows the items `1001` to
`1005`. A Manager authorizes an override at the register of the Cashier with the code `4711`.

### Status

Work in progress. Of Larman's use case, this much is written:

- starting a sale, and coming back to it after a reload or a failure (step 2, extension `*b`);
- entering items, with a quantity (steps 3 and 4, extensions 3a and 3b);
- ending item entry, with the taxes calculated (step 5);
- the Manager override, and an item entered at a manual price (extensions `*a` and 3a-2b).

Payment, the receipt and the other extensions are not written yet: a sale which awaits payment offers no further
step. The product catalog and the tax calculator are stubs.
