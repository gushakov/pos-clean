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

The requirements source is Larman's UC1, indexed in `uc1-process-sale.md`. A model type
exists only once an interaction must persist or present it.

- `Sale` (`core.model.sale`) — `SaleId id`, `UserId cashierId` (the Cashier who started
  it), `List<SaleLine> lines` (in the order of entry, never `null`, not modifiable; a
  sale built without lines has none), `SaleStatus status` (never `null`; a sale built
  without one is in item entry), `Money tax` (`null` in item entry),
  `UserId overrideGrantedBy` (the Manager whose override is not spent; `null` when the
  sale holds none), `Integer version`. Equal by id.
  - `SaleStatus` — `ITEM_ENTRY`, `AWAITING_PAYMENT`. The constructor refuses a sale in
    item entry with a tax, a sale awaiting payment without one, and an override on a
    sale which is not in item entry.
  - Predicates: `acceptsItems()` (in item entry), `canEndItemEntry()` (in item entry
    with at least one line), `acceptsOverride()` (in item entry, holding none),
    `acceptsItemsAtManualPrice()` (in item entry, holding one).
  - Transitions, each returning another `Sale` and raising
    `InvalidStateTransitionError` when its predicate is false:
    - `recordLine(SaleLine)` — the line after those the sale has; an override the sale
      holds stays. A line which names a Manager is turned away with
      `IllegalArgumentException`, whatever the state.
    - `endItemEntry(Money tax)` — awaiting payment, with the tax; an override which was
      not spent is dropped.
    - `grantOverride(UserId managerId)` — the sale holding the override.
    - `recordLineAtManualPrice(String description, Money unitPrice, Quantity quantity)`
      — builds the line itself, without an item id and with `priceAuthorizedBy` read
      from the override, which it clears.
  - `total()` is the sum of the line totals, before taxes. `totalWithTax()` adds the
    stored tax and raises `IllegalStateException` for a sale which has none.
  - `version` is opaque to the model: set by the store on load, checked by it on save,
    `null` for a sale which was never saved.
- `SaleLine` — value object: `ItemId itemId` (`null` for an item entered without an
  identifier), `String description` (not blank, 200 characters at most),
  `Money unitPrice`, `Quantity quantity`, `UserId priceAuthorizedBy` (the Manager whose
  override authorized the price; `null` for the price of the catalog); `total()` is
  price times quantity. The constructor refuses a line with neither an item id nor an
  authorizer. `SaleLine.parseDescription(String)` reads what an actor typed (stripped)
  and raises `InvalidDomainObjectError` for a blank or too long text. A line has no
  identity; the same item entered twice makes two equal lines.
- `Quantity` — an `int value` of 1 or more. `Quantity.parse(String)` reads what an actor
  typed and raises `InvalidDomainObjectError` for anything else (blank, zero, a fraction,
  a word).
- `ItemId` (`core.model.item`) — a non-blank `String value`; the model does not know the
  coding scheme.
- `Money` (`core.model.money`) — a `BigDecimal amount`, never negative, no fraction
  smaller than a hundredth, kept at scale 2 (so `2.5` equals `2.50`); no currency.
  `plus(Money)`, `times(int)`, `Money.ZERO`. `Money.parse(String)` reads what an actor
  typed, a plain decimal number (digits, possibly a point and digits; no sign, no
  exponent, no comma), and raises `InvalidDomainObjectError` for anything else. Zero is
  an amount.
- `SaleId` — a non-blank `String value`, short because a human types it back. The
  model does not know how ids are minted: alphabet and length belong to the ids adapter.
- `UserId` (`core.model.user`) — non-blank `String value`; for the in-memory users, the
  user name.
- `DomainValidation` / `InvalidDomainObjectError` (`core.model`) — the checks of the
  validating constructors and the one error they raise.
- `InvalidStateTransitionError` (`core.model`) — a transition asked of a model in a
  state which does not allow it. No use case catches it: it reaches `presentError`.

Model classes use Lombok: `@Value` with an explicit validating constructor for value
objects; `@Getter`, `@FieldDefaults`, `@EqualsAndHashCode(onlyExplicitlyIncluded = true)`
and `@Builder` on the validating constructor for an entity.

## Use case inventory

- `welcome` — `userVisitsWelcomePage`: presents the welcome page. Open to anyone, no
  actor assertion; the page links to the checkout.
- `checkout` — `ProcessSaleUseCase`, Larman's UC1. Actor of every interaction but one:
  Cashier. `managerAuthorizesOverride` is the Manager's.
  - `cashierVisitsCheckout` (the precondition of UC1): loads the sales the Cashier has
    started and presents the checkout with the options `{START_NEW_SALE}`, plus
    `REQUEST_RECOVERY` when there is at least one sale.
  - `cashierStartsNewSale` (step 2): mints a sale id, builds the sale, saves it in
    one transaction block, presents it with its options.
  - `cashierRequestsRecovery(saleId)` (extension `*b`): the subcase, then the sale is
    presented with its options, in whatever state it is stored. It is the subcase plus
    one presentation, and has no option to check.
  - `cashierEntersItem(saleId, itemId, quantity)` (steps 3–4, extensions 3a and 3b),
    all three arguments as strings: the subcase, the guard on `ENTER_ITEM`, then it
    builds `ItemId` and `Quantity`, asks the catalog port, records a line with
    the catalog's description and price, saves the sale in one transaction block,
    presents it with the options of the saved sale. Outcomes of its own, both handed
    the sale as it is stored and its options: `presentErrorIfItemEntryIsMalformed`
    (what was typed makes no item id with a quantity; nothing is looked up) and
    `presentErrorIfItemIsNotFound` (3a). A lost version check is not a named outcome:
    `OptimisticLockingError` reaches `presentError` as itself.
  - `cashierEndsItemEntry(saleId)` (step 5; Larman's `endSale`): the subcase, the guard
    on `END_ITEM_ENTRY`, then it asks the tax port, calls `sale.endItemEntry(tax)`,
    saves the sale in one transaction block, presents it with
    `presentSuccessfulEndOfItemEntry`. The tax call comes before the block. Extensions
    5a and 5a-1a are not written.
  - `managerAuthorizesOverride(saleId, overrideCode)` (extension `*a`, step 1; variation
    `*a`, a code on the keyboard): the subcase (the session is a Cashier's, on a sale of
    their own), the guard on `AUTHORIZE_OVERRIDE`, then
    `securityOps.assertThatOverrideCodeIsOfManager(code)`, which yields the Manager's
    `UserId`; `sale.grantOverride(managerId)`, saved in one transaction block, presented
    with `presentSuccessfulAuthorizationOfOverride`. Outcome of its own:
    `presentErrorIfOverrideCodeIsNotAccepted(sale, options)`, which is not handed the
    code. The Manager never signs in at the register.
  - `cashierEntersItemAtManualPrice(saleId, description, price, quantity)` (extension
    3a-2b; extension `*a`, steps 2 and 3), all as strings: the subcase, the guard on
    `ENTER_ITEM_AT_MANUAL_PRICE`, then `SaleLine.parseDescription`, `Money.parse` and
    `Quantity.parse`; `sale.recordLineAtManualPrice(...)`, saved in one transaction
    block, presented with `presentSuccessfulEntryOfItemAtManualPrice`. Outcome of its
    own: `presentErrorIfManualPriceEntryIsMalformed`, which leaves the override unspent.
    It asks nothing of the catalog and checks no code. There is no "override required"
    outcome: without an override the option is missing. Extension 3c is not written.
  - **The guard**, in every interaction which is a step of a sale: right after the
    subcase and before any input is read, `offeredBy(sale).contains(<its own option>)`;
    otherwise `presentErrorIfOptionIsNotOffered(sale, option, options)`, the one
    outcome for a missing option, which presents the sale as it is stored with the
    options it has.
  - The interactions which act on no sale (`cashierVisitsCheckout`,
    `cashierStartsNewSale`) assert the actor themselves and present
    `presentErrorIfUserIsNotCashier`. The others open with the subcase and present no
    refusal of their own.
  - `ProcessSaleOption` — enum of what an actor may do next at the checkout, one
    constant per interaction reached through a control: `START_NEW_SALE`,
    `REQUEST_RECOVERY`, `ENTER_ITEM`, `ENTER_ITEM_AT_MANUAL_PRICE`, `END_ITEM_ENTRY`,
    `AUTHORIZE_OVERRIDE`. It lives in the use case package, next to the presenter port.
  - `ProcessSaleOption.offeredBy(Sale)` — the function from the stored state of a sale
    to the set of its next options (not modifiable), composed from the predicates of
    `Sale`. It gives the set handed to every `present*` which shows a sale, and the
    set each guard checks.

    | State of the sale | Options |
    |---|---|
    | item entry, no line, no override | `ENTER_ITEM`, `AUTHORIZE_OVERRIDE` |
    | item entry, one line or more, no override | `ENTER_ITEM`, `END_ITEM_ENTRY`, `AUTHORIZE_OVERRIDE` |
    | item entry, no line, override unspent | `ENTER_ITEM`, `ENTER_ITEM_AT_MANUAL_PRICE` |
    | item entry, one line or more, override unspent | `ENTER_ITEM`, `ENTER_ITEM_AT_MANUAL_PRICE`, `END_ITEM_ENTRY` |
    | awaiting payment | none: no payment interaction exists yet |

    The override adds one option and removes one; what the sale offered before, it
    still offers. `AUTHORIZE_OVERRIDE` is the one option taken by another actor than
    the Cashier.

    The options of the checkout (`START_NEW_SALE`, `REQUEST_RECOVERY`) depend on the
    list of sales and are still stated inline in `cashierVisitsCheckout`.
- `continuesale` — `ContinueSaleSubcase`, a guarded prologue (`subcases.md` §Mixed /
  guarded-prologue subcase), composed by `ProcessSaleUseCase` as a field.
  - `Sale cashierContinuesSale(String saleId)`: asserts that the user is a Cashier,
    builds the `SaleId`, loads the sale, asserts that the Cashier started it, and
    returns the sale without presenting.
  - On a refusal it presents through `ContinueSalePresenterOutputPort` and throws
    `SubcaseAlreadyPresented`: `presentErrorIfUserIsNotCashier`,
    `presentErrorIfSaleIsNotFound` (also for a string which is no id),
    `presentErrorIfSaleBelongsToAnotherCashier` (handed the id and not the sale).
  - It has no catch-all and its port extends nothing: a fault leaves as itself and is
    presented by the calling interaction's `presentError`.
  - It does not check the option the Cashier is taking: options are the vocabulary of
    the use case which calls.

## Infrastructure adapters

- `infrastructure.adapter.web` — driving side and presenters. See §Presentation
  infrastructure.
- `infrastructure.adapter.persistence` — `PostgresPersistenceAdapter`, the single
  gateway. See §Persistence specifics.
- `infrastructure.adapter.ids` — `JNanoIdsAdapter`: a NanoID of 6 characters over the
  alphabet `23456789ABCDEFGHJKLMNPQRSTUVWXYZ` (no 0, O, 1, I), from
  `NanoIdUtils.randomNanoId` with its default `SecureRandom`. No prefix, no database.
- `infrastructure.adapter.catalog` — `InMemoryCatalogAdapter`: a stub of the product
  catalog, five items in a static map (ids `1001` to `1005`). It implements
  `CatalogOperationsOutputPort.findItem(ItemId)`, whose answer is an `Optional` of the
  boundary object `CatalogItem` (`ItemId`, description, `Money price`); the port has no
  error type, since the stub cannot fail.
- `infrastructure.adapter.tax` — `FlatRateTaxAdapter`: a stub of the tax calculator,
  8 % of `sale.total()`, rounded half up to the hundredth. It implements
  `TaxOperationsOutputPort.calculateTax(Sale)`, whose answer is a `Money`: no boundary
  object, and no error type, since the stub cannot fail.
- `infrastructure.adapter.transaction` — `SpringTransactionAdapter`: a
  `TransactionTemplate`; it wraps `TransactionException` only, what the action throws
  leaves as itself.
- `infrastructure.adapter.security` — `SpringSecurityAdapter`: reads the
  `SecurityContextHolder`, and asks `ManagerOverrideCodes` whose override code was
  given. See §Security specifics.

Driven adapters are `@Component`s; none depends on another (`ArchitectureTest`).

## Persistence specifics

The database is PostgreSQL; its schema is owned by Flyway.

- **Schema** — `V1.0__sale.sql`: table
  `sale (id varchar(20) primary key, cashier_id varchar(100) not null)`, indexed on
  `cashier_id`. `V2.0__sale_lines.sql`: `sale.version integer not null`, and table
  `sale_line (sale_id → sale, line_no, item_id varchar(50), description varchar(200),
  unit_price numeric(12,2), quantity integer)` with primary key `(sale_id, line_no)`.
  No table of products: a line stores the description and the price it was given.
  `V3.0__sale_status_and_tax.sql`: `sale.status varchar(30) not null` (the name of the
  `SaleStatus` constant) and `sale.tax numeric(12,2)`, null in item entry. The total
  with taxes is not stored. `V4.0__manager_override.sql`:
  `sale.override_granted_by varchar(100)` (null when the sale holds no override),
  `sale_line.item_id` becomes nullable, `sale_line.price_authorized_by varchar(100)`,
  and the check constraint `sale_line_item_or_authorized_price` (one of the two is
  there).
- **Gateway** — `PersistenceGatewayOutputPort`: `saveSale(Sale)`,
  `findSale(SaleId)` (an `Optional`: a missing sale is an answer, not a fault),
  `findSalesOfCashier(UserId)` (in the order of the ids). The adapter holds the Spring Data
  JDBC repository and the MapStruct `DbMapper` (`componentModel = spring`), and wraps
  `DataAccessException` (on reads also `InvalidDomainObjectError`) into
  `PersistenceOperationsError`.
- **One `saveSale`, decided by the version** — `SaleDbEntity.version` is `@Version` on
  an `Integer`: `null` means never saved, so the repository's `save()` inserts;
  otherwise it updates, checked against the version the sale was loaded with, and gives
  the row another one. A new sale whose id
  is taken fails on the primary key and leaves as `PersistenceOperationsError`. An
  update which matches no row raises Spring's `OptimisticLockingFailureException`,
  which the adapter catches **ahead of** `DataAccessException` (its supertype) and
  rethrows as `OptimisticLockingError` (`core.port.concurrency`), which is no
  `PersistenceOperationsError`.
- **A sale and its lines are one aggregate** — `SaleDbEntity.lines` is a
  `@MappedCollection(idColumn = "sale_id", keyColumn = "line_no")` list of
  `SaleLineDbEntity`, which has no `@Id`. Every update of a sale deletes and re-inserts
  its lines; `findSalesOfCashier` loads the lines of each sale.
- **`*DbEntity`** — Lombok `@Value` with `@Table` and `@Id`; `DbMapper` converts through
  the all-arguments constructor on one side and the model's builder on the other, with
  `default` methods for the value objects. The `@Version` field also has `@With`: it is
  how Spring Data sets the new version on an immutable entity.
- **`DbMapper` and what is absent or unknown** — the `Money`, `UserId` and `ItemId`
  methods pass `null` through in both directions (MapStruct calls a hand-written method
  without a null check): the tax of a sale in item entry, the Manager of an override
  which was not given, the item of a line at a manual price. A stored status which is no `SaleStatus` raises
  `InvalidDomainObjectError`, so the gateway wraps it like any row which no longer
  makes a valid model.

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
  from `classpath:db/migration`. Versions are `V<major>.<minor>`: a new slice takes a new
  major number.

## Security specifics

`SecurityConfig` declares the filter chain: `/` and `/webjars/**` are `permitAll`, any
other request requires authentication, with Spring Security's default login form (and
its default `/logout` page). It also declares the three in-memory users, `cashier` and
`cashier2` (role `CASHIER`) and `manager` (role `MANAGER`), each with its name as
password. The second Cashier exists so that the "sale of another cashier" refusal can be
reached in a browser. Next to the users it declares the bean `ManagerOverrideCodes`,
which maps the override code `4711` to the user name `manager`.

**A second actor in the session of the first.** The Manager authorizes an override at
the register of a Cashier and does not sign in there: the session's principal stays the
Cashier, and the security context is not touched. The Manager is known by the override
code alone, which identifies and authenticates in one piece. The code travels as the
form parameter `overrideCode` of a `POST` in the Cashier's session, is compared as it is
given, and is never logged, stored or handed to a presenter. Nothing limits the number
of attempts.

**A control whose CSRF token is no longer the session's** (the session expired, or
another user signed in since the page was rendered) is refused by the CSRF filter
before any controller. `StalePageAccessDeniedHandler`, set through
`exceptionHandling().accessDeniedHandler(...)`, answers such a request with 403, the
header `HX-Refresh: true` and no body, when it is a `CsrfException` (missing or invalid
token) on a request carrying `HX-Request`. htmx then reloads the page it is on. Every
other denial, and every request htmx did not make, goes to Spring Security's default
handler. The handler presents nothing and calls no use case.

The filter chain decides authentication only. The actor of an interaction is asserted
in the use case, through `SecurityOperationsOutputPort`:

- primitives implemented by the adapter: `userUniqueId()`, `hasRole(String)`, which both
  raise `AuthenticationRequiredError` without an authenticated user, and
  `findManagerByOverrideCode(String)`, an `Optional<UserId>` which does not read the
  security context;
- assertions written as default methods: `assertThatUserIsCashier()`, which raises
  `InsufficientPrivilegesError`; `assertThatUserIsCashierOfSale(Sale)`, called after
  the load, which raises `SaleBelongsToAnotherCashierError`; and
  `assertThatOverrideCodeIsOfManager(String)`, which returns the Manager's `UserId` or
  raises `OverrideCodeNotAcceptedError`. Each is caught at the assertion and presented
  as a named outcome.

Recipe — the actor checkpoint, first statement of an interaction which acts on no sale:

```java
try {
    securityOps.assertThatUserIsCashier();
} catch (InsufficientPrivilegesError e) {
    presenter.presentErrorIfUserIsNotCashier();
    return;
}
```

Recipe — an interaction which acts on a sale. The subcase call is its first statement
and holds the actor checkpoint; the marker is caught ahead of the catch-all:

```java
try {
    Sale sale = continueSale.cashierContinuesSale(saleIdArg);
    // ... the interaction's own steps, then one presentation
} catch (SubcaseAlreadyPresented e) {
    // the actor has been shown the refusal: nothing is left to present
} catch (Exception e) {
    presenter.presentError(e);
}
```

Recipe — a second actor known by a code, after the subcase and the guard:

```java
UserId managerId;
try {
    managerId = securityOps.assertThatOverrideCodeIsOfManager(overrideCodeArg);
} catch (OverrideCodeNotAcceptedError e) {
    presenter.presentErrorIfOverrideCodeIsNotAccepted(sale, options);
    return;
}
```

The refusal is rendered as `checkout/not-cashier` with status 403. A sale of another
Cashier is `checkout/sale-of-another-cashier` with 403, a sale which is not found
`checkout/sale-not-found` with 404. All three are pages which carry the headers of a
refusal (see §Frontend specifics, "A refusal is a page").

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
  the `render(...)` methods. A presenter is stateless. It implements one port per
  artifact which presents through it: `ProcessSalePresenter` implements
  `ProcessSalePresenterOutputPort` and `ContinueSalePresenterOutputPort`. Ports are
  flat: neither extends the other, and `presentErrorIfUserIsNotCashier` is declared by
  both.
- **View model** — what `ProcessSalePresenter` hands a template: one model entry,
  `view`, a `SaleView` or a `CheckoutView` (Lombok `@Value` with a builder, in the
  package of the presenter), and nothing of the core. See §Frontend specifics.
- **Composition root** — `UseCaseConfig.processSaleUseCase` takes the presenter by its
  class, `ProcessSalePresenter`, and passes the one instance to the use case and to the
  subcase, which it builds with `new` (a subcase is no bean).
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
with one `render(...)`, add the template under `templates/<summarygoal>/`. What the
outcome shows beyond the sale is a field of the view (a flag, a text, a control): set it
in the `present*` method, pin it in the presenter's test, show it in the template under
that flag.

## Frontend specifics

- Thymeleaf templates rendered on the server; htmx swaps fragments.
- Bootstrap 5 for styling.
- The response carries the controls for every option the actor has next (HATEOAS); the
  set of controls is decided by the use case and handed to the presenter.
- No client-side logic: no JavaScript holding domain, validation or workflow rules.
- UI strings are hard-coded English in the templates; there are no message keys.

View model — what a template of the checkout is handed:

- One model entry, `view`: a `SaleView` for `checkout/sale` (and `checkout/sale-page`,
  which includes it), a `CheckoutView` for `checkout/checkout`. Neither the `Sale` nor
  the options reach a template. The refusal pages are handed a text, `saleId`, or
  nothing.
- `SaleView` has three parts: the sale as it is stored (`saleId`, `withLines`, `lines`
  of `SaleLineView`, `subtotal`, `taxed` with `tax` and `total`, `awaitingPayment`);
  what the outcome says (`optionNotOffered`, `itemNotFound` with `rejectedItemId`,
  `itemEntryMalformed`, `overrideCodeNotAccepted`, `manualPriceEntryMalformed`: one of
  them at most); the controls.
- `ProcessSalePresenter.saleView(sale, options)` gives the first and the third part, as
  a builder; a `present*` method adds what its outcome says and builds.
- The presenter reads the options, and facts of the sale through its getters and its
  totals (`getLines()`, `getTax()`, `getStatus()`, `getOverrideGrantedBy()`, `total()`,
  `totalWithTax()`). It calls no predicate of `Sale` (`ArchitectureTest`).
- Every value is a text or a `boolean`. An amount is
  `Money.getAmount().toPlainString()`. A flag is a `boolean` and never the presence of
  a text: `th:if` reads the texts "false", "off" and "no" as false.
- A template declares the type of `view` for the IDE in a parser-level comment,
  `<!--/*@thymesVar id="view" type="...SaleView"*/-->`, which Thymeleaf removes when it
  parses the template.

Template grammar — how a template is written, held by `TemplateGrammarTest` over every
template under `src/main/resources/templates`:

| Attributes | Value |
|---|---|
| `th:if`, `th:unless`, `th:text`, `th:value`, `th:autofocus` | one variable expression alone, a plain path: `${view.itemForm.quantity}`, `${line.total}` |
| `th:each` | `name : ${path}` |
| `th:href`, `th:src`, `hx:post` | `@{...}`, a URL written in the template; a variable only fills a placeholder, `(saleId=${view.saleId})` |
| `th:replace` | `~{template :: fragment}` |
| `th:fragment` | a name |

- No method call, comparison, negation, `?.`, ternary, `and`, literal substitution. The
  opposite of a flag is `th:unless`; a choice between two texts is two elements.
- Any other `th:` or `hx:` attribute (`th:with`, `th:switch`, `th:object`, ...) is
  refused until it is added to the grammar in the test, with the form its value takes.
- An expression outside these attributes is refused: inlined text (`[[...]]`), a plain
  attribute, the `data-th-` spelling, a value in single quotes. Comments are not read.
- The grammar says how an expression is written, not whether its path exists. A
  property which a view does not have fails the rendering (`SpelEvaluationException`,
  the error view, 500); a variable which no model holds is silently `null`, so false.
  Both are pinned in `OneWayFlowIT`.

Options to controls:

- A `present*` method which leaves the actor at the checkout takes a
  `Set<ProcessSaleOption>`, and the presenter turns each option into a control of the
  view. Nothing else puts a control there: the sale is not asked.

  | Option | In the view |
  |---|---|
  | `ENTER_ITEM` | `itemForm` (`itemId`, `quantity`, `focused`); `null` without the option |
  | `ENTER_ITEM_AT_MANUAL_PRICE` | `manualPriceForm` (`authorizedBy`, `description`, `price`, `quantity`); `null` without the option |
  | `END_ITEM_ENTRY` | `endItemEntryOffered` |
  | `AUTHORIZE_OVERRIDE` | `overrideOffered` |
  | `START_NEW_SALE` | `CheckoutView.startOfNewSaleOffered` |
  | `REQUEST_RECOVERY` | `CheckoutView.recoveryOffered` |

- A control with inputs is an object, which carries what the control shows; a control
  without input is a flag. A template shows a control under a `th:if` on the object or
  on the flag, and shows no control otherwise. `ProcessSaleIT` renders the checkout
  with an empty set and asserts that the page has no `<form` and no `hx-` attribute.
- A control without input is a `<button type="button" hx:post="@{...}">` with
  `hx-target` and `hx-swap`, and no form. `hx:post` (a colon) belongs to the Thymeleaf
  dialect of `htmx-spring-boot-thymeleaf`: it resolves the URL expression and adds the
  CSRF token to the control, as an `hx-headers` attribute holding the header name and
  the token (`ProcessSaleIT` posts with what it reads there); the same holds for
  `hx:put`, `hx:patch` and `hx:delete`. A control with inputs is a `<form>` carrying
  `hx:post`, without `th:action` or `method`. URLs are written in templates and
  controller mappings only.
- An attribute whose value starts with `#` keeps the hyphen (`hx-target="#register"`):
  in an `hx:` attribute Thymeleaf reads `#` as a message key.
- A template which uses `hx:` attributes declares
  `xmlns:hx="https://github.com/wimdeblauwe/htmx-spring-boot"` on its `<html>` tag. The
  URI is arbitrary (the dialect is matched by its prefix) and only binds the prefix for
  an IDE. Unlike `xmlns:th`, it is not stripped: it stays on the `<html>` tag of the
  served page, where a browser ignores it.
- No control works without htmx: the answer to a control is a fragment.
- **Page or fragment.** An outcome reached by navigation (a link, a reload, a typed
  address) is a page: `checkout/checkout`, `checkout/sale-page`, the three refusals. The
  outcome of a control of a page which is already there is a fragment
  (`checkout/sale :: sale`) swapped into `#register`. The presenter method decides
  which; no request header is read. `checkout/sale-page` includes the same fragment.
- **A refusal is a page wherever it is reached from.** The three refusals are rendered
  by `ProcessSalePresenter.renderRefusalPage`, which adds `HX-Retarget: main`,
  `HX-Reselect: main` and `HX-Reswap: outerHTML` to the page: reached from a control,
  htmx replaces the `<main>` of the current page with the `<main>` of the answer
  instead of putting the page into `#register`; a browser which navigates ignores the
  headers. Every page of the checkout therefore has one `<main>`. No URL is pushed.
- **A rejected entry is the sale again.** `presentErrorIfItemIsNotFound` answers the
  sale fragment with status 422, `presentErrorIfItemEntryIsMalformed` with 400; the
  form keeps what was typed and a message says why nothing was added. After a recorded
  entry the form is empty with a quantity of 1; those initial values come from the
  presenter (the fields of `view.itemForm`), not from the template.
- **A step which is not offered is the sale again, as it is.**
  `presentErrorIfOptionIsNotOffered` answers the sale fragment with status 409, one
  message for every option, and the controls of the options the sale has now. It adds
  no `HX-Retarget`: every control of a sale targets `#register`.
- **The control of `END_ITEM_ENTRY`** is a `<button type="button">` with
  `hx:post="@{/sales/{saleId}/end-of-item-entry(...)}"`, targeting `#register`.
- **The control of `AUTHORIZE_OVERRIDE`** is a native `<dialog id="override-dialog">`
  in the sale fragment, holding a form with `hx:post="@{/sales/{saleId}/override(...)}"`
  and one `type="password"` input, `overrideCode`. It is opened by a button with
  `commandfor="override-dialog" command="show-modal"` and closed by one with
  `command="close"` (HTML invoker commands): no script, and no request until the code
  is posted. Every answer replaces the content of `#register`, and the dialog with it.
  The input has `autocomplete="one-time-code"`, a hint against the browser offering to
  keep the code.
- **A code which is not accepted is the sale again**, with status 403, a message and
  the dialog closed. It is no refusal page and adds no `HX-Retarget`.
- **The control of `ENTER_ITEM_AT_MANUAL_PRICE`** is a bordered panel above the item
  form, naming the Manager of the override, with a
  `<form hx:post="@{/sales/{saleId}/lines/at-manual-price(...)}">` and text inputs
  `description`, `price` and `quantity`. A malformed entry answers the sale fragment
  with status 400 and what was typed (the fields of `view.manualPriceForm`, set by the
  presenter).
- **Focus.** The item identifier has `autofocus` unless the manual-price panel is
  there, whose description field then has it. The presenter decides it from the
  options, as `view.itemForm.focused`. The code field has `autofocus` for when its
  dialog opens; it comes after the item form in the document.
- **A line without an item** shows "no identifier" in the item column; a line whose
  price a Manager authorized carries a badge naming them.
- **Tax and total** are rows of the table's foot, shown when `view.taxed` (the sale has
  its tax); the first row is then labelled "Subtotal" instead of "Running total". A
  sale whose status is `AWAITING_PAYMENT` says "The sale awaits payment."
  (`view.awaitingPayment`).
- **The control of `ENTER_ITEM`** is a `<form hx:post="@{/sales/{saleId}/lines(...)}">`
  targeting `#register`, with text inputs `itemId` and `quantity`. The inputs carry no
  validation attribute (`required`, `min`, `type="number"`): what makes an entry
  acceptable is said by the use case only. `inputmode="numeric"` is a keyboard hint.
- **A template which is only a fragment** (`checkout/sale`) is written as a whole
  document with the fragment in its `<body>`, so that `xmlns:th` and `xmlns:hx` are
  declared on an `<html>` tag which is never rendered.
- A template computes nothing and decides nothing: every figure reaches it as a text of
  the view, every "whether" as a flag.
- `checkout/layout` holds the `head` and `header` fragments the pages share.
- **A sale has a URL**, `/sales/{saleId}`. The checkout lists each sale as a plain link
  to it under `REQUEST_RECOVERY`. `presentSuccessfulStartOfNewSale` adds the response
  header `HX-Push-Url` with that URL, built from the controller mapping with
  `MvcUriComponentsBuilder.fromMethodName`.
- htmx 4 keeps no snapshot of a page: on back and forward it requests the URL again, so
  every URL it is told to push must answer a `GET` with a page.
- htmx 4: an attribute is inherited by child elements only when written with
  `:inherited`; a response with `HX-Refresh: true` reloads the page and swaps nothing,
  whatever its status; and every response except 204 and 304 is swapped, error statuses
  included.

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
- **Use case tests** — Mockito mocks of every port, the use case built by
  `@InjectMocks`. `TransactionPortStubs.runActionsInline(txOps)` (in
  `src/test/java/.../core/usecase/`) makes the mocked transaction port run its action
  inline, so a test sees what follows the block. Every interaction which writes has a
  test with a fault inside the block and asserts that only `presentError` is called.
  A refused actor is stubbed with `doThrow(...).when(securityOps).assertThatUserIsCashier()`.
  A mocked security port does not run its default methods: the assertions themselves
  are tested through the adapter, in `SpringSecurityAdapterTest`, and a use case test
  verifies that the assertion was called before the presentation.
- **Subcase tests** — `ContinueSaleSubcaseTest` covers both exits: the sale returned
  with `verifyNoInteractions(presenter)`, and each refusal with its `present*` call
  and `SubcaseAlreadyPresented` thrown. `ProcessSaleUseCaseTest` mocks the subcase: a
  loaded sale is `when(continueSale.cashierContinuesSale("7K3QWD")).thenReturn(sale)`,
  and each interaction on a sale has one test where the subcase throws the marker
  (nothing more is presented) and one where it throws a fault (`presentError` only).
- **Architecture rules for subcases** — `ArchitectureTest`: the slices rule ignores a
  dependency whose target resides in a package holding a class named `*Subcase`, and a
  class so named must reside under `core.usecase`.
- **Architecture rule for the web adapter** — `webAdapterAsksNoModelWhatItAccepts`: no
  class under `infrastructure.adapter.web` calls a method of a model which returns a
  `boolean` and is no getter (`is*`, `get*`, `equals`).
- **Presenter tests** — `ProcessSalePresenterTest` (no Docker) reads what the presenter
  hands a template: the view, the name of the template, the status and the headers.
  The seam is a mocked `ViewRenderer` whose short `render(viewName, model)` is left
  real (`doCallRealMethod`), so that every outcome arrives as one `FragmentsRendering`,
  read back through `fragments()`, `status()` and `headers()`. Reading the view of an
  outcome asserts that `view` is the only entry of the model. The URL of a sale is
  built from the controller mapping, which asks for the current request: the test sets
  `RequestContextHolder` with a `MockHttpServletRequest`.
- **Which test holds what** — a combination (which flag, which focus, which label for
  which state of a sale) is a case of the presenter test. That a template shows what
  its view says stays with `ProcessSaleIT`, on the HTML.
- **`TemplateGrammarTest`** reads the templates from `src/main/resources/templates`, a
  path relative to the project, and asserts that `sale.html` and `checkout.html` are
  among what it found. It also feeds the grammar the expressions it must refuse.
- **`OneWayFlowIT` and a mistyped name** — three probe templates under
  `src/test/resources/templates/test/` and a typed `ProbeView`: a flag of a typed view
  reaches the template, a variable which no model holds is silently false, a property
  which the view does not have ends in the error view.
- **Rows left by integration tests** — the container is shared by the whole run.
  `PostgresPersistenceAdapterIT` is `@Transactional` and rolls back. The tests which
  must commit (`SpringTransactionAdapterIT`, `ProcessSaleIT`) each use a cashier name of
  their own, so no test reads another's sales.
- **Signing in from MockMvc** — `.with(user("some-cashier").roles("CASHIER"))`, and
  `.with(csrf())` on a `POST`. `SecurityConfigIT` is where the real users sign in.
- **Reading the CSRF token of a control in a test** — from a page fetched with a `GET`
  on a `MockHttpSession`, never from the answer of a `POST` made `.with(csrf())`: that
  helper puts a token of its own in the request, and the answer renders it instead of
  the session's.
- **The figures of `ProcessSaleIT` after item entry** are those of the real stub
  calculator: 8 % of the subtotal.
- **A stale page in a test** — `SecurityConfigIT` signs two users in on one
  `MockHttpSession` through the real login form (`GET /login` for its `_csrf` value,
  then `POST /login`): signing in gives the session another token, so the header read
  from a page rendered before is refused. `csrf().useInvalidToken()` gives the same
  refusal without the scenario. An htmx request is one with the header `HX-Request`.
- `ProcessSaleIT` registers a test-only `@WebController` which drives
  `ProcessSalePresenter` directly, for a set of options no interaction produces (the
  checkout and a sale, each with an empty set: no `<form`, no `hx-`).
- `ProcessSaleIT` enters items of the real `InMemoryCatalogAdapter` (`1001` Tofu at
  2.50, `1005` Apples at 2.99, …); an id it must not find is `9999`.
- **A declined lock-aware block is pinned**: `ProcessSaleUseCaseTest` asserts that an
  `OptimisticLockingError` thrown by `saveSale` is presented by `presentError` as
  itself, with no other presentation. `PostgresPersistenceAdapterIT` produces the
  conflict for real, with two saves made from the same loaded sale.
- A sale which stands for a loaded one in a use case test is built with a version.
- **The Manager in a use case test** is a stubbed
  `securityOps.assertThatOverrideCodeIsOfManager("4711")`; a refused code is the same
  call throwing `OverrideCodeNotAcceptedError`. The assertion itself is tested through
  the adapter, built with its own `ManagerOverrideCodes`.
- **The Manager in `ProcessSaleIT`** is the parameter `overrideCode=4711` on a request
  signed in as a cashier: `authorizeOverride(saleId, code, username)`. A wrong code in
  a test is a word (`not-the-code`): a string of digits could occur in a CSRF token of
  the answer.
- `ProcessSaleIT.inputWithId(id, html)` gives the tag of an input, to assert which
  field has `autofocus`.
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
| Spring Data JDBC | `spring-boot-starter-data-jdbc` | Boot-managed |
| Model ↔ database entity mapping | `org.mapstruct:mapstruct` | `${mapstruct.version}` 1.6.3 |
| Identifiers | `com.aventrix.jnanoid:jnanoid` | `${jnanoid.version}` 2.0.0 |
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
  to set the annotation-processor path. For `default-compile` the order is Lombok,
  `lombok-mapstruct-binding` (0.2.0), `mapstruct-processor`: the binding is what lets
  MapStruct see Lombok's builders and constructors.

## Non-obvious conventions

- **An option exists once its interaction does.** `ProcessSaleOption` gains a constant in
  the change which adds the interaction, never before; an outcome whose next steps are not
  written yet carries an empty set.
- **The transaction port has what a use case has needed**: one method,
  `doInTransaction(Runnable)`. A result-returning or lock-aware block is added by the
  interaction which first needs it.
- **Port errors** are `RuntimeException`s named `<Port>OperationsError`, with a
  `(message, cause)` constructor; a port whose adapter cannot fail (ids) has none.
  `SecurityError` is the exception to the naming: a refusal, not a fault of the port.
- **Ids in test fixtures** look like minted ones: six characters such as `7K3QWD`.
- **What an actor types is read by the model**: `Quantity.parse`, `Money.parse`,
  `SaleLine.parseDescription`, each raising `InvalidDomainObjectError`. An interaction
  converts everything typed in one `try` and presents one "malformed" outcome.
- **A predicate of a model is never named `is*` or `get*`.** It is named for what the
  model accepts (`acceptsItems`, `canEndItemEntry`). The architecture rule on the web
  adapter tells a question from a fact by that shape: a `boolean` getter is a fact a
  presenter may read, any other `boolean` method of a model is a question it may not
  ask.
- **A transition which needs evidence builds its own object.**
  `recordLineAtManualPrice` takes the raw facts and reads the Manager from the sale; the
  use case never names who authorized a price.
- **The `*Subcase` suffix is load-bearing.** A package under `core.usecase` is a
  subcase's when it holds a class so named; nothing else carries the suffix. A subcase
  is named for what the actor does (`ContinueSale`, `cashierContinuesSale`), with
  Larman's verb where he gives one.
