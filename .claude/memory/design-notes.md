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
something real to do.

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

As practised, the second half of that rule holds for derived computations only: a
change of state went onto `Sale` with its first caller (§Does the implementation live
up to the promise?).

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
- **Tables arrive with the interactions.** The setup stopped at a datasource and Flyway;
  the first migration, the gateway port and its adapter came with the first interaction
  which saves something, and a column is added when an interaction must store it.
- **The id of a sale is a short random string, minted before the save.** The model is
  always valid, so a sale has its id when it is built. The ids port mints a NanoID
  (JNanoID) of six characters over an alphabet of 32, digits and capital letters without
  0, O, 1 and I: it is read on a receipt and typed back by a human (extension 1a). A
  database sequence was written first and replaced on 2026-12-14: the id then needs no
  database, and the ids adapter no table.
- **Random ids are unique only because the primary key says so.** About a billion ids
  makes a repeat unlikely, not impossible. `saveNewSale` inserts explicitly, so a
  repeated id fails on the key instead of overwriting the other sale, and reaches the
  Cashier as an error; nothing retries with a fresh id.
- **The version tells a new sale from a loaded one.** A repository's `save()` cannot
  tell a new aggregate with an assigned id from an existing one by its id. The first
  slice inserted explicitly; item entry brought the `@Version` which lets `save()`
  decide (see §Agreed for item entry), and the explicit insert went away with it.
- **The ids carry no order.** The list of a Cashier's sales is sorted by id only to be
  stable. "Most recent first" needs a start time on the sale, which no interaction has
  required yet.

## Cut of UC1 into interactions

Agreed in the design session of 2026-12-14. The interactions written so far are listed
in `project-context-extended.md` §Use case inventory; the rest of the table is the plan,
and a name may still change when its interaction is written.

**The framing.** Larman already has the interactions: he calls them *system operations*
(`makeNewSale`, `enterItem(itemID, quantity)`, `endSale`, `makePayment(amount)` in his
system sequence diagram). Checked on 2026-12-14: fig. 6.1 (p. 62) shows `makeNewSale()`
and `enterItem(id, quantity)` on the diagram and `enterItem` as an operation with a
contract; `endSale` and `makePayment` belong to ch. 10, which the linked PDF does not
contain, and remain cited from memory. He then
dissolves them into a controller class and a noun-derived object graph. Here they stay
first-class: system operation → interaction, his controller → the input port, the
postconditions of his operation contracts → the write set of the transaction block.

**One input port** for everything UC1 labels (`ProcessSaleInputPort`, in the
summary-goal package `checkout`), plus a separate one for *Find Product Help*, which
Larman underlines as a use case of its own. UC1 is "Level: user goal", and a user goal
is one use case class. A split by phase (item entry, payment, receipt) was rejected:
Larman's step ranges cut across any such split (3-6a runs from item entry to asking for
payment), so the cross-phase extensions would have no home, and the lifecycle would be
encoded in class structure, where it would compete with the function which computes the
next options. The cost, some 25 interactions and a presenter port of 40 or more
methods, is the traceability the demo is for.

**Names keep Larman's verb** wherever he gives one ("enters", "cancels", "suspends").

| Interaction | Larman |
|---|---|
| `cashierVisitsCheckout` | the precondition: the screen before step 2 |
| `cashierStartsNewSale` | 2 |
| `cashierEntersItem(id, quantity)` | 3–4, 3a, 3a-2a, 3b |
| `cashierEntersItemAtManualPrice` | 3c, 3a-2b |
| `cashierOverridesItemPrice` | 4a |
| `cashierRemovesItem` | 3-6a |
| `cashierEntersTaxExemptStatus` | 2-4a |
| `cashierEndsItemEntry` | 5, 5a (his `endSale`; the only call of the tax service) |
| `cashierEntersTaxManually` | 5a-1a |
| `cashierAppliesDiscount`, `cashierAppliesAccountCredit`, `cashierRecordsCoupon` | 5b, 5c, 7f |
| `cashierEntersCashTendered` | 7a, then 8 and 9 |
| `cashierEntersCreditAccount`, `cashierConfirmsCreditPayment` | 7b |
| `cashierCancelsPayment` | 7e, 7b-3a |
| `cashierCancelsSale`, `cashierSuspendsSale`, `cashierResumesSuspendedSale` | 3-6b (and 6a-1a), 3-6c, 1a |
| `cashierRequestsRecovery` | `*b` |
| `managerAuthorizesOverride` | `*a` |
| `cashierRequestsGiftReceipt`, `cashierRequestsReceiptAgain` | 9b, 9c |
| `cashierSearchesProducts` (Find Product Help) | 3a-2c |

Steps 1, 6 and 10 are between actors and get no method. 7c and 7d stay stubs, as in
Larman.

`cashierVisitsCheckout` is the one interaction Larman does not list. Nothing in his
text presents the screen on which step 2 is triggered, yet the three controls which
belong there all carry UC1 labels (2, 1a, `*b`), so the screen is UC1's. `welcome` stays
the anonymous landing page and only links to it. The alternative, a welcome page which
decides by actor, would have put the sale gateway into the welcome use case as soon as
recovery exists.

One branch is added to Larman's text: an amount tendered below the total, in
`cashierEntersCashTendered`. His 6a (the Customer has too little cash) is between
actors; the System still receives an amount.

**Where an extension goes.** Sorting each extension into one destination is the point of
the demo; the sorting is meant to become a traceability table.

- *The same interaction, nothing to add* — 3a-2a (typing the ID) is `cashierEntersItem`
  again.
- *A branch with its own presented outcome* — 3a, 1a-2a, 3-6a-2a, 7b-4a/5a/5b, 7f-1a,
  5a-1a. "System signals error" in Larman is an outcome, never `presentError`.
- *A new interaction* — whenever the actor initiates the step (the table).
- *A policy or a pure domain service fed values* — price rules, discount rules, void
  limit, coupon applicability, credit "down to 0", rebates (9a). 3c and 3a-2b were
  meant to collapse into one interaction, a policy saying whether the manual price
  needs an override. Written for 3a-2b alone, where the override is availability and
  no policy exists; 3c would reopen that (§Open threads).
- *An adapter* — the restart of the tax service in 5a; only 5a-1a reaches the use case.
- *The methodology itself* — `*b`: interactions hold no state, so every step is
  recoverable already.
- *Hypermedia* — Find Product Help presents candidates whose control is
  `cashierEntersItem`; the actor's navigation composes the two use cases, no subcase.

**Step ranges are the set of next options.** The labels "3-6a", "2-4a", "at any time"
say when an extension is available. One pure function, state of the sale → set of next
options, serves twice: the presenter renders it as controls, and each interaction checks
its own option against it as a guard. Larman names the modes himself ("item entry
mode", "Manager-authorized mode"). Agreed on 2026-12-14:

- *An enum in the use case package, one constant per interaction*
  (`ProcessSaleOption`); see §Why the options belong to the use case. An enum is
  enough: an option is a kind of step, and what a control needs beyond the kind comes
  from the presented data (a line, a candidate) or from the actor.
- *The function lives with the use case and composes what the model says.* The state
  of a sale and what it accepts are predicates and transitions on `Sale`; the function
  combines them with the actor, the grant and the Cashier's other sales. The lifecycle
  is what is expected to crystallize on the model, not the set of options.
- *A function of stored state, never of the transient outcome.* The next request brings
  only the sale ID, and the guard recomputes from what it loads. An outcome which must
  change what is offered next must first change stored state; 5a-1a is the test case
  (the failed tax calculation has to be recorded for the manual entry to be offered and
  then accepted).
- *Two tiers.* Availability is the step range: a function of state, shared by presenter
  and guard. Admissibility depends on state and input, is a policy inside the
  interaction and has its own presented outcome. Removing an item is offered throughout
  3–6; exceeding the void limit is an outcome.
- *The override of a Manager changes the set itself*, for the operations Larman puts
  after the override (3a-2b, 4a). It is stored with the sale, so it reaches the
  function as a predicate of the sale and the signature did not change. See §Agreed for
  the Manager override.
- *Handed over explicitly.* Each `present*` which leaves the actor at the checkout takes
  the set as a parameter, computed by the use case; the presenter never asks the sale.
  A use case test asserts the set.
- *A missing option is one shared outcome*, which presents the sale as it now is with
  its current options, so a stale page heals itself.
- *An option exists once its interaction does.* The function itself was written with
  the second state of a sale (§Agreed for the end of item entry); until then the use
  case stated the set inline.
- *URLs stay in the web adapter.* A template shows the control of an option because the
  view it is handed says so, and the presenter built that view from the set (§Why a
  template is handed a view model); an integration test renders the page with an empty
  set and asserts that no control appears.

**Manager override.** Designed and written for 3a-2b: see §Agreed for the Manager
override. What was proposed here on 2026-12-14 held: `managerAuthorizesOverride` runs at
the Cashier's register inside the Cashier's session, the Manager being a second
principal verified through the security port; the override is stored, single-use and
spent in the transaction of the operation it authorizes; "Manager-authorized mode" is
an override which is not spent. What did not hold: no second subcase was needed for a
shared guard, since the option guard and the transition do that work. Still ahead:
Larman's 3-6a-2a is the other order (the Cashier attempts, the System refuses and
suggests an override, the Cashier "gets the override and repeats"), because the void
limit depends on what is entered. Exceeding it is an outcome with a next step, so a
domain policy and not a security error.

**Consequences of loading the sale in every interaction.**

- A sale in progress belongs to its cashier, a suspended one to nobody until resumed:
  an authorization rule checked after the load.
- What came from outside is stored when obtained (the price given by the price rules,
  the tax returned at step 5); totals are recomputed from stored facts.
- The override grant, a pending credit payment and the mode are persisted too.
- Two writes are contested and need a detector: two registers resuming the same
  suspended sale, and the consumption of the grant.
- A sale left in progress by a closed browser is the `*b` case: after login the
  "recover sale" control is offered only if one exists.
- The sale ID is typed by a human (suspend receipt, 1a): short, not a UUID.
- No `Register` type: "any register" is any browser.

**Order.** (1) main scenario with cash, 3a and 3b, stub tax, accounting and
inventory, step 8 as an event published in the block (5a waits for a tax calculator
which can fail); (2) lifecycle: remove under the
limit, cancel, suspend and resume, recovery, tax-exempt; (3) Manager override: 3-6a-2a,
4a, manual price; (4) credit and 7e; (5) discounts, coupons, account credit, receipts,
Find Product Help.

## Why the options belong to the use case

`SaleOption` was first written in `core.model.sale`, on the argument "it reaches the
presenter, so it is a model type". Moved on 2026-12-14 to `core.usecase.checkout` as
`ProcessSaleOption`.

The argument applied the reach rule one package too far. The rule separates a
port-owned boundary object in `core.port` from a model, because a driving adapter may
not enter `core.port`. It says nothing against `core.usecase`: the presenter already
depends on that package for its own port, so a type next to the presenter port passes
the disjoint-doors rule.

Which step may come next is an application rule (Martin's use case layer), not an
enterprise one:

- the enum is defined as one constant per interaction, so it mirrors the input port and
  changes when the use case specification does;
- another use case over the same sales (*Handle Returns*, a back office) would offer
  other steps for the same states;
- the set depends on who is asking and on more than one aggregate: `START_NEW_SALE` is
  offered when there is no sale, `REQUEST_RECOVERY` depends on a list. A
  `sale.options()` would be the `Delivery` mistake of the methodology's critique, the
  answer to a scenario's question stored as a property of the aggregate.

The line which must hold: the move does not take the lifecycle with it. What state a
sale is in and what it accepts stay on `Sale`; without that the use case becomes a
state machine over a data bag, which is the "transaction script" reading the assessment
worries about. Each use case gets its own vocabulary of options; what two use cases
share is the model's predicate.

## Why a sale has a URL of its own

Decided on 2026-12-14, ahead of item entry.

- The sale ID is in the URL of every control, so the sale is a resource already; one
  which takes a `POST` on its lines and cannot be fetched is a hole in the hypermedia.
- Once a sale holds lines, a reload which drops the Cashier on a landing page with no
  way back to the sale is not tolerable.
- The read is the prologue every later interaction needs: load by ID, ownership,
  not found, present with options. Written alone first, its branches are tested with
  nothing else in the way.

**It is Larman's recovery.** The read interaction is `cashierRequestsRecovery`
(extension `*b`: "System reconstructs prior state"), not an invented "view sale". A
reload is the smallest system failure, and the entry of the landing list is its
control. The risk accepted: it is written before the one-sale-per-cashier thread is
decided, so today every sale of the Cashier is recoverable.

**The pushed URL, not a redirect.** Starting a sale answers with the fragment and the
header `HX-Push-Url`. A redirect to the page of the sale would chain two interactions
for one step of the actor, and the second would compute the options of the first.

**Not found and not yours are two outcomes.** A sale started by another Cashier is
refused by name, and the presenter is handed its id only. Telling the two apart
discloses that the id exists; for a point of sale that is help for the Manager, not a
leak. A string which is no id is presented as not found: it names no sale.

## Why a control uses the `hx:` dialect and not a form

Decided on 2026-12-15. The first control was a `<form th:action method="post">` carrying
`th:attr="hx-post=..."`. The form was there for one reason: Thymeleaf puts the CSRF
token in a form which has `th:action`. It cost a URL written twice, and `th:action`
promised a fallback without htmx which does not exist, since the answer is a fragment.

- **The dialect of `htmx-spring-boot-thymeleaf`** adds the token to the element which
  has `hx:post`, form or not, so a control without input is a button.
- **`hx-headers:inherited` on `<html>`**, the way of the htmx 4 documentation, was
  rejected: the token would be on every page and sent with every request, `GET`
  included, and a page presented with no option would still carry an htmx attribute.
  With the dialect the token is on the control, so "no option, no `hx-`" stays testable.
- **A listener on `htmx:config:request`** is client script.

A form remains the control for an interaction which takes input, with `hx:post` on it.

## Why a template is handed a view model

Decided on 2026-12-16 and written the same day. What exists is in
`project-context-extended.md` §Frontend specifics.

The templates were handed the `Sale` and the set of options, and decided from them:
`checkout/sale.html` had 19 conditional expressions, of which 5 tested an option, 5 read
a flag the presenter had set and 9 read the model. Nothing leaked to the browser: all of
it ran on the server. What was wrong was on the server too:

- the template was the one place where adapter code called methods of the model with
  no compiler and no architecture test behind it;
- it held rules it could not know: a `?.` on the Manager of an override (it could not
  rely on "this option means there is an override"), a `th:if` which guarded the
  throwing `totalWithTax()`, and `sale.acceptsItems()` asked beside the options it had
  been handed;
- none of these decisions was tested below an integration test which needs a database
  container.

It is Martin's presenter (*Clean Architecture*, "Presenters and Humble Objects"; cited
from memory): the presenter puts a flag in the view model for a button which is greyed
out, and the view moves data to the screen.

- **A typed object, not flags in the model map.** Flags derived from the options alone
  would have been a renaming, `options.contains('ENTER_ITEM')` as `canEnterItem`, and a
  loose entry of the map fails as quietly as before: a name which no model holds is
  `null`, so false, and the control is gone without a word. A property which a typed
  view does not have fails the rendering. Both were checked on the engine before
  anything was built on them.
- **The template is not handed the sale at all.** With the sale still within reach,
  nothing stops a template from asking it again. The value of the change is in the nine
  decisions which read the model, not in the five which read an option.
- **The presenter reads facts and asks no question.** It reads getters, totals and the
  status; it never calls a predicate of `Sale`. What a sale accepts is the question the
  use case asked when it computed the options, and a second answer, given in the web
  adapter, could differ from the first. This is the line which keeps "the presenter has
  work to do" from becoming "the presenter decides": it translates (an option into a
  control, a status into a line of text, an amount into digits) and it lays out (which
  field has the focus). Availability is not its business.
- **A question is recognised by its shape.** The architecture rule refuses a call from
  the web adapter to a method of a model which returns a boolean and is no getter. A
  boolean fact read through a getter stays allowed. The price is a naming convention: a
  predicate named `is...` would pass.
- **A control with inputs is an object, present exactly when its option is.** It brings
  what the control shows: the manual-price form carries the Manager it names. The data
  arrives with the option which justifies it, which is what the `?.` was missing. A
  sale handed that option while it holds no override gets the form and no name: the
  option decides, and the presenter does not check the pair.
- **A flag is a boolean, never the presence of a text.** `th:if` reads the texts
  "false", "off" and "no" as false, and an item identifier can be any of them.
- **What a message names is a field of its own.** The "not found" message does not read
  the identifier from the item form: it must not depend on the form being there.
- **"Awaits payment" is read from the status**, where the template asked
  `acceptsItems()`. The two agree while a sale has two statuses.
- **The work landed in one function, not in each `present*`.** A recovered sale which
  awaits payment shows the tax rows of one which has just ended item entry: what a page
  shows of a sale is a function of the stored sale and of the options, and an outcome
  adds a message, what was typed and a status. See §Methodology assessment for what
  that says of the named outcomes.
- **The mapping stays private in the presenter**, tested through `present*`, so that a
  test reads "this outcome, this view". It is extracted when it outgrows the class.
- **The grammar of a template is a test, and it is strict on purpose.** An attribute
  which is not listed is refused, so `th:with` and `th:switch`, the two ways a decision
  would come back, need a deliberate change of the test. Resolving each path against
  the class of the view by reflection was considered and left out: the engine already
  fails on a path which names nothing.
- **The type of the view is declared for the IDE**, in a comment Thymeleaf removes. It
  is the editor's convention, not the engine's, and nothing at run time reads it.

Left out, on purpose: the five outcome flags moved onto the view as they were (see
§Open threads, "One message slot"), and the UI text stayed in the templates (§Why UI
strings are hard-coded).

### Against Martin's diagram

Recorded on 2026-12-16. Martin's diagram of the components and boundaries of a use case
(Controller, Input Boundary, Interactor, Output Boundary, Presenter, View Model, View)
is cited from memory.

His three boxes on the output side:

- *Presenter* is `ProcessSalePresenter`, which implements his Output Boundary,
  `ProcessSalePresenterOutputPort`.
- *View Model* is `SaleView` with its two forms, `SaleLineView` and `CheckoutView`.
- *View* is the Thymeleaf templates of the checkout.

Two components stand next to these boxes and are none of them:

- `ViewRenderer` is not the View. It is the mechanism which runs a view: plumbing of
  the framework, in his outermost ring.
- `FragmentsRendering` carries more than the view model: the name of the template, the
  status and the `HX-*` headers. With hypermedia these are decisions of presentation
  too, and his diagram has no box for them. Here they are the presenter's, and the
  presenter's test reads them back beside the view.

Where the project departs from the drawing:

- **The presenter is handed the entity.** His interactor passes an Output Data
  structure across the boundary, and he warns against passing entities. Here a
  `present*` method receives the `Sale` and the set of options, which is the
  methodology's choice: an adapter enters the core through use cases and models. It is
  why the rule "the presenter reads facts and asks no question" had to be written. In
  his arrangement the entity never reaches the presenter, and the rule is structural.
- **The presenter starts the view.** In the diagram the Presenter fills the View Model
  and the View reads it; nothing says who starts the View, and in the usual web
  framework the controller returns and the framework renders. Here the presenter
  performs the terminal act (§Why the presenter renders through Spring's view
  machinery). The dependency he draws still holds: the template depends on the view
  model, and the presenter knows the template by a name only.
- **The outcome is in the name of the method.** His output boundary is usually drawn
  with one `present(OutputData)`. Ours has a method per outcome, and the flags of
  `SaleView` which say something of the outcome are the image of that name in the view
  model.
- **The refusal pages have a degenerate view model**, a loose text or nothing (§Open
  threads, "The refusal pages are handed a loose text").

What matches his intent exactly is the line between View Model and View: it is his
Humble Object boundary. The template is hard to test, so it is kept unable to decide
(`TemplateGrammarTest`), and everything which can be tested is on the presenter's side
(`ProcessSalePresenterTest`).

## Agreed for item entry

Design session of 2026-12-14, for `cashierEntersItem` (steps 3–4, 3a, 3b); written on
2026-12-15 as agreed. What exists is in `project-context-extended.md`.

- **Description and price come from a port of their own, with an in-memory stub
  adapter.** The POS never writes a product, so it is no aggregate of this context and
  not the gateway's; a different contract is a new port. A table was rejected: the
  price is stored on the line when obtained, so nothing joins to a product row, and a
  `product` table would invite a foreign key which that rule forbids.
- **What the catalog returns is a boundary object.** What reaches the presenter is the
  sale line, so the catalog's answer stops at the use case and belongs to the port's
  package. It graduates into the model when *Find Product Help* presents candidates.
  Larman's `ProductDescription` does not survive as he has it.
- **No price-rule policy yet.** The line price is the catalog price until a first rule
  exists.
- **A version on the sale, and one `saveSale`.** Spring Data JDBC rewrites every line
  on an update, so two overlapping entries of the same Cashier (a scanner) would lose
  a line without a detector. The loser goes to `presentError`. This replaces the
  explicit insert; a new sale with a taken id still fails on the primary key.
- **The function state → options and the guard wait for `cashierEndsItemEntry`.**
  After item entry every sale still offers the same option, so a guard would be a
  branch no test can reach. Both came with it: §Agreed for the end of item entry.
- One line per entry, no merging of the same item. `Money` without a currency. Line
  total and sale total are methods on the model. A malformed input (blank item id,
  quantity which is no positive integer) is an outcome of its own, apart from 3a.

Decided while writing it:

- **The loser of a version check is not a named outcome, and that is a choice.** A sale
  in progress is written by its own Cashier only, so "someone else got there first" is
  not the ordinary shape of this interaction: it takes two entries of the same Cashier
  which overlap. The lock-aware transaction block is declined; the conflict reaches
  `presentError` as itself, and a test pins that. The error has a type and a package of
  its own all the same (`core.port.concurrency`): the gateway's broad catch would
  otherwise file a lost race as a fault of the store. Resuming a suspended sale from two
  registers is where the lock-aware block is expected.
- **The quantity is a value object which reads what was typed.** The input port takes
  strings: a controller parameter of type `int` would let Spring answer a mistyped
  quantity with its own 400, an outcome no use case presented. `Quantity.parse` raises
  the model's construction error, so the interaction has one checkpoint for "this is no
  item id with a quantity" and catches one type.
- **A blank quantity is malformed, not one.** Step 3 has no quantity and 3b adds it, so
  "none means one" was tempting. The control always sends one (the form starts at 1),
  and a default in the use case would be a second place where 1 is decided.
- **Both rejections present the sale again**, with what was typed and the same option.
  Larman's 3a is "signals error and rejects entry": the Cashier is still at step 3. The
  malformed entry is loaded-then-checked for that reason, although nothing of the sale
  is needed to see that the entry is malformed.
- **`ItemId` is a model type before any product is.** It is stored on the line and
  presented, and it is the key the catalog port is asked with.
- **No validation attribute on the inputs.** `required` or `min="1"` would state the
  rule of the malformed entry a second time, in the browser, which is the duplication
  this project exists to avoid, and would make that outcome unreachable from the page.
- **The prologue was written twice**, and left inline: actor, sale id, load and
  ownership were the same statements in `cashierRequestsRecovery` and
  `cashierEntersItem`; each is a checkpoint which presents and returns, and a helper
  which presents hides an outcome of the interaction. Looked at again before the third
  interaction: see §Why the prologue is a subcase.

## Agreed for the end of item entry

Design session of 2026-12-15, for `cashierEndsItemEntry` (step 5); written the same day
as agreed. What exists is in `project-context-extended.md`.

- **Status and tax are two facts, both stored.** That item entry has ended is an act
  of the Cashier; the tax is an answer from outside. They coincide in this slice, and
  the constructor says so in both directions. Deriving the mode from "has a tax" was
  rejected: 5a-1a is a sale whose item entry has ended and which has no tax, and the
  inference would break there.
- **A sale without a line does not offer the end of item entry, and that is
  availability.** "Has a line" is stored state and not input, so by the two-tier rule
  it belongs to the function and not to an outcome of the interaction. Offering the
  control and answering "nothing to pay for" would be a control the System knows in
  advance it will refuse. A request for the step anyway meets the shared outcome.
- **The tax port answers with a `Money` and takes the `Sale`.** No boundary object:
  the answer is stored and presented, so if it grows (one amount per tax agency, which
  Larman's stakeholders list allows) its parts are model types. That is the reach rule
  read the other way from `CatalogItem`, which stops at the use case. The sale is
  handed over whole, as in Larman's `getTaxes(Sale)` (cited from memory), so that the
  tax-exempt status of 2-4a arrives without a new signature. The rate is not stored:
  a single rate is the stub's simplification, not a fact of the domain.
- **The tax call comes before the transaction block.** It is a query: it changes
  nothing on the calculator's side and its answer is what gets written. Step 3 of the
  shape of a writing interaction is for calls which assume the commit; this one does
  not, and sits where the catalog lookup of an item entry sits. If the save then fails
  nothing is left to undo. The credit authorization is the other kind (an effect on the
  other side, and an answer which decides the write) and its thread stays open.
- **The version check covers a tax calculated on stale lines.** An item entered
  between the load and the save makes the save fail; no rule of its own was needed.
- **A sale awaiting payment offers nothing, and one PR ships that.** No payment
  interaction exists, and an option exists once its interaction does. The dead end is
  also what makes the guard reachable from a browser: a second tab which still shows
  the form of an item entry. Pulling in 7e to give a way back was rejected: it cancels
  a payment step which does not exist.
- **The missing option answers 409 through the sale fragment**, with one message for
  every option. It is only ever reached from a control, so it is never a page.
  `presentErrorIfOptionIsNotOffered` and not "no longer offered": a request which did
  not come from a page never had the option.
- **The guard is not in the subcase** (§Why the prologue is a subcase), and recovery
  has none: it is no step of the sale.

Decided while writing it:

- **`totalWithTax()` on a sale without tax raises `IllegalStateException`**, not the
  transition error: it is a question without an answer, not a transition. Only the
  template asks, under a test of `sale.tax`.
- **The function is a static method of the enum**, `ProcessSaleOption.offeredBy(Sale)`.
  A class of its own would have been `ProcessSaleOptions`, one letter from the enum.
- **A status the store holds and the model does not have is a fault of the store**,
  raised by the mapper as the model's construction error so that the gateway's
  existing catch wraps it.
- **The options presented after an entry are those of the saved sale**, not those the
  guard computed: the first line is what makes the end of item entry appear.

### Guard and transition

The same predicate is read twice, by two rules which are not one check written twice.

| | Guard in the use case | Transition on `Sale` |
|---|---|---|
| Asks | is this option offered now | can this state be left this way |
| Rule | of the use case: may depend on the actor, a grant, other sales | of the model: the sale alone, whoever calls |
| A refusal is | an anticipated outcome (a stale page), presented, 409 | a defect of the caller; `InvalidStateTransitionError` reaches `presentError` |
| When | after the subcase, before any input and any external call | at the mutation |

- "Try the transition and catch" was rejected as the only check: the transition comes
  after the tax call, and an option which depends on more than the sale is something
  the model cannot refuse.
- The model still checks, because the validating constructor cannot: a sale awaiting
  payment with one more line is a valid object, and only the transition knows the
  state it started from.
- One predicate (`acceptsItems`, `canEndItemEntry`) serves both, so they cannot drift.
- The same split exists in `game-clean` (the blackjack round, whose transitions check
  that the round is valid), drawn by the same criterion and landing elsewhere: see
  §Why two regimes, and what the blackjack round shows.

### Why two regimes, and what the blackjack round shows

Discussed on 2026-12-15, once the guard and the transitions were written, with the
blackjack round of `game-clean` beside them (its design notes, §12: outcome stripes
against the state machine).

Agreed:

- **`BlackjackRound` and `Sale` differ, and the difference is custody.** The round is a
  value in flight: the server holds what is armed and a terminal presentation disarms,
  so a step out of turn cannot be reached, and the use case only asserts it (a tripwire
  which throws). A sale is stored, has a URL, and the page holds the controls: a tab
  which shows the sale as it no longer is reaches any step. Nothing is unreachable, so
  the step which is not offered is presented.
- **`offeredBy` is why the transitions of `Sale` are protected with care.** The project
  shows HATEOAS: the stored sale is the state, the only memory the process has, and the
  page is computed from it. A transition is then a step of the process itself: one
  accepted wrongly is stored, and every later page offers the wrong steps. The function
  also means something only on the states the transitions can reach; a sale awaiting
  payment with one more line is a valid object for which it would answer wrongly.
- **Two regimes in two layers are necessary.** The model must be valid after every
  admissible business method, and the constructor cannot verify what it does not see
  (the state the sale was in before). The use case presents a named outcome before any
  transition is attempted, so that no inadmissible one is. The process then reads from
  the business scenario, and the validity of the model is not given up for it.

Proposed in the same session, as a reading and not as a decision:

- *Decision and assertion.* A check in the use case is a decision: two continuations or
  more, and the specification has a line for the "else" (3a, the void limit). A check
  in a transition is an assertion: one continuation, and no line of the specification
  could be written for its failure, since it addresses no actor.
- *Neither layer can do the other's work.* The model comes last, after the input and
  the calls to other systems, and speaks of itself only; were its refusal an ordinary
  outcome, it would no longer say "defect". The use case cannot assert for every
  caller: the rule "the tax belongs to these lines" would be written again in each
  interaction which touches lines, and in *Handle Returns*.
- *The split is sound because `Sale` is an immutable value saved under a version.*
  Guard and transition read the same loaded value, so a refusal in the transition can
  only mean a wrong guard; a write made in between is caught at the save. With a
  mutable, shared entity an honest actor could reach the model's refusal.
- *The arguments of a transition are what the checkpoints produced.* Each checkpoint of
  `cashierEntersItem` leaves with a named outcome or yields a typed value (`ItemId`,
  `Quantity`, `CatalogItem`). The option guard yields none, which is why the transition
  checks the status again.
- *Valid, not true.* `endItemEntry(Money tax)` cannot verify that the tax is the
  calculator's answer for these lines, nor `recordLine` that the price is the
  catalog's. Where a value came from is guaranteed by the use case alone.
- *The outcome for a missing option is not a Cockburn stripe.* Larman has no extension
  for it, and it says one thing for every option. It is the tripwire of the blackjack
  use case, presented because here an honest actor can trip it. `offeredBy` is the row
  of the state machine's matrix, written out: with the controls held by the page, the
  set must exist as a function, to be sent and checked again on return.
- *A scenario makes a state.* The options are a function of stored state, so an outcome
  which must offer other steps must store a distinction (5a-1a). The states of the
  model come from the continuations of the use case, while the code depends the other
  way. Two things must hold: every option offered is accepted by the model, and what is
  stored tells apart every set of options a scenario needs. An option the model would
  accept and the use case does not offer is allowed, and is where a rule of the use
  case shows; today there is none, which is why the function adds nothing yet.

What stayed open is in §Open threads.

### What Larman has in its place

Cited from memory: ch. 11, 20 and 29 are not in the linked PDF. To check against the
book before it is written about.

- `Sale` has a boolean `isComplete`, set by `becomeComplete()`, called from
  `Register.endSale()`. Nothing reads it as a guard: `makeLineItem` does not test it.
- The order of the system operations is a precondition of his operation contracts
  ("there is a sale underway"), and his preconditions are assumptions, not tested.
- He does draw the state machine, in ch. 29, for the use case and not for `Sale`: the
  legal order of the system operations, with the remark that a design must ensure no
  out-of-sequence event. It is not in his code.

So his diagram is `offeredBy`, his precondition is the guard, his `isComplete` is the
status, and no error is modelled for a step taken out of order.

## Agreed for the Manager override

Design session of 2026-12-16, for `managerAuthorizesOverride` (extension `*a`) and
`cashierEntersItemAtManualPrice` (extension 3a-2b); written the same day as agreed. What
exists is in `project-context-extended.md`.

- **3a-2b carries the Manager, and not 4a or 3-6a.** A price override (4a) must address
  a line, and a line has no identity. Removing an item (3-6a) needs that too, plus the
  void-limit policy and the open thread on the last line of a taxed sale. The manual
  price needs one new thing: a line without an item.
- **Inside the Cashier's session, by a code.** It is Larman's variation `*a` ("an
  authorization code on the keyboard"), and the Manager's stated interest is "quick
  override operations". Two alternatives were weighed:
  - *The Cashier logs out and the Manager logs in.* Not simpler: the Manager must open
    a sale which the subcase refuses twice (not a Cashier, not the owner), so it needs a
    second door into the sale. Its one virtue is that the application never handles a
    credential.
  - *The Manager approves from a session of their own.* Both actors would be session
    principals, at the price of a stored request, a page for the Manager and a way to
    refresh the Cashier's. Larman puts the Manager at the register. Too big for the
    slice.
- **The session authenticates the operator of the register, not the actor of every
  step.** The interaction has two checkpoints: the subcase answers for where (a Cashier,
  on a sale of their own), the code for who acts. That is what lets an interaction be
  named `managerAuthorizes…` under the Cashier's principal.
- **Two interactions and a stored override, not one co-signed form.** A form which
  carries the line and the code is one request, with no override stored and no mode;
  real tills do it. Rejected: state stored between the steps of two actors is what the
  slice is meant to show. The price is that **the grant is blind**: the Manager
  authorizes, and the Cashier then types any price. Accepted, because it is Larman's
  order for 3a-2b ("Manager overrides; Cashier enters the price manually") and because
  the line names the Manager, so the price is on record under their name. Keeping the
  stored override and letting the Manager see the price means reversing the order (a
  pending line which the Manager then authorizes), with a pending state and a way to
  withdraw it. Not taken.
- **The override changes the set of options, not admissibility.** In 3a-2b and 4a the
  override comes before the entry; only the void is attempt-first, because its limit
  depends on what is entered. So `AUTHORIZE_OVERRIDE` is offered throughout item entry
  ("at any time") and `ENTER_ITEM_AT_MANUAL_PRICE` only while an override is unspent.
  No "override required" outcome exists. The rule is enforced three times: the form is
  not rendered, the guard answers 409, the transition refuses as a defect.
- **The override is one slot on the `Sale`, and ends on a line.** Before it is spent it
  cannot point at the line it authorizes, which does not exist yet. On the sale it is
  covered by the sale's version, so the contested consumption needed no detector of its
  own: of two entries made on one override, the second save is refused. One override,
  one manual-price line.
- **No interaction for requesting the override.** "Cashier asks Manager for an
  override" is between two humans, like step 6, and those steps get no method. The
  System decides and records nothing at that click; it first hears of the override when
  the code arrives. A `REQUEST_OVERRIDE` constant would always be offered together with
  `AUTHORIZE_OVERRIDE`, the sign that it is not a step. Nobody requests the item-entry
  form either. It becomes an interaction the day the request is stored.
- **The control is a native `<dialog>` which the page opens by itself.** htmx 4 brings
  no modal: three queries of its documentation returned no pattern for one, only
  `hx-confirm` (the browser's confirm box, no input). The button names the dialog and the command in HTML
  (`command="show-modal"`, documented on MDN's page of the `<dialog>` element), so no
  script and no request. Rejected: Bootstrap's modal, which needs its script (the pages
  load its CSS only) and leaves its backdrop behind when swapped away; a dialog loaded
  from the server, which needs `showModal()` to be modal, a line of script on top of an
  interaction which decides nothing.
- **A line without an item is valid when it names the Manager who authorized its
  price.** The item id is not part of what was sold; it says where the description and
  the price came from, and a manual line has another source. An implication and not an
  either-or: 4a will give a catalog line both. Rejected: a reserved item id, which keeps
  the field mandatory and is what real tills do, but states something false for 3a-2b
  (the tag had no id) and is really 3c; two sealed line types, the same trade as the
  sealed phase types (§Open threads).
- **The transition builds the line.** It takes description, price and quantity, and
  reads the Manager from the sale's own slot, which it clears. The use case never
  handles who authorized the price. This is the first concrete answer to the open
  thread on evidence.
- **A manual price of 0.00 is accepted.** `Money` allows zero, and a rule against it
  would have been a rule of the manual line with no requirement behind it.
- **3c is left out.** A manual category code needs no Manager, so with it the option
  would always be offered and the override would become a policy.

Decided while writing it:

- **`recordLine` turns away a line which names a Manager.** Otherwise the door of the
  catalog items would be a way round the override: a caller could build the line itself.
  `IllegalArgumentException` and not the transition error: it is a wrong argument in
  every state.
- **An override which is not spent stays, and ends with item entry.** An item of the
  catalog entered in Manager-authorized mode does not spend it: that is no Manager-mode
  operation. With one such operation the override can only ever be spent on what it was
  given for, so there is no control to give it back. `endItemEntry` drops it, and the
  constructor refuses an override on a sale which is not in item entry: a state nothing
  would offer and nothing would spend. That invariant goes when an override authorizes
  something after step 5 (3-6a runs to step 6).
- **A code which is not accepted is the sale again, with 403.** No refusal page: the
  Cashier stays on the sale, and the Manager types again. The presenter is not handed
  the code.
- **The guard comes before the code.** A sale which holds an override answers 409
  whatever was typed, so the answer says nothing about the code.
- **The codes are a stub next to the users, and not the Manager's password.** A code
  identifies and authenticates in one piece, as a swiped card does; a user store is
  asked "is this the password of that user", not "whose password is this".
- **A description has a length, now that an actor types one.** 200 characters, checked
  by `SaleLine` for every line; `parseDescription` is the reading of what was typed,
  beside `Quantity.parse` and `Money.parse`.
- **A typed amount is a plain decimal number.** No sign and no exponent: a few
  characters with an exponent make an enormous number. How many decimals an amount has
  stays a rule of the constructor.

## Why the prologue is a subcase

Decided on 2026-12-15, ahead of `cashierEndsItemEntry`, which would have been the third
copy. What exists is in `project-context-extended.md` §Use case inventory.

- **A subcase and not a silent helper.** The cheaper form was proposed first: a private
  method which returns the sale or throws, with the three checkpoints which present
  left in each interaction. It answers the objection of the earlier note (a helper
  which presents hides an outcome) but keeps three identical `catch`-and-present
  blocks per interaction, some twenty times over. The guarded-prologue subcase is the
  form the methodology has for a shared opening whose failures are presented outcomes,
  and this is a demo: the full form is what it should show. The outcome is not hidden
  either: the call names it, and the refusals have a port of their own.
- **The name is the actor's step, in Larman's words.** Extension 1a, step 3: "Cashier
  continues with sale". Every request after the first is the Cashier coming back to a
  sale with nothing but its id. Rejected: `SaleUnderway` (Larman's contract
  precondition, "there is a sale underway", word for word, but no actor verb, and
  "underway" promises a check of the state which the subcase does not make);
  `RecoverSale` (it shadows the interaction which calls it); `LoadSale`, `ResolveSale`
  (gateway vocabulary, and they drop the ownership rule). The name reads slightly off
  for a sale which is over (asking for the receipt again); accepted.
- **It is what Larman keeps in a field.** His precondition "there is a sale underway"
  is `Register.currentSale`, conversational state of the controller (cited from memory,
  ch. 11 and 20, not in the linked PDF). With the sale in the database the same
  precondition is a load and two assertions, on every request.
- **The actor assertion is inside.** A user who is no Cashier must be told so whatever
  the id names, so the role comes before the load, and a subcase which relied on its
  caller for that would be wrong the day a caller forgot. The cost: "not a cashier" is
  declared by two ports, because the two interactions which act on no sale present it
  themselves. One presenter method serves both.
- **The option guard stays outside.** Options are the vocabulary of the use case which
  calls; a subcase may not depend on its caller (the slices rule ignores the inbound
  direction only); recovery has no option to check; another use case over the same
  sales would guard with its own enum.
- **The subcase's port is exactly the three refusal pages**, the ones rendered with the
  `HX-*` headers. The cut found a seam which the presenter already had.
- **`cashierRequestsRecovery` turned out to be the subcase plus one presentation**,
  which is what §Why a sale has a URL of its own said of it before the subcase existed.
- **The presenter is injected by its class in the composition root.** Two parameters
  typed by the two ports would both resolve to the same singleton today, and stop doing
  so silently when a second presenter implements the subcase's port. One parameter
  passed to both constructors makes "the same instance" a fact the compiler checks.

## Why a refusal says itself that it is a page

Decided on 2026-12-15, with item entry: "sale not found", "sale of another cashier"
and "not a cashier" are now reached from a control too, where htmx puts the answer
into the element the control targets, and a page would land inside `#register`.

The three refusals stay pages and add three response headers, `HX-Retarget`,
`HX-Reselect` and `HX-Reswap`: htmx takes the `<main>` of the answer and replaces the
`<main>` of the page with it. A browser which navigates ignores them.

- **The control declaring it (`hx-status:403="target:…"`)** was the alternative, and
  htmx 4 has it. Rejected: every control would repeat the routing of every refusal, and
  a control added later without it would put a page inside a page. With the headers the
  rule is written once, with the outcome it belongs to.
- **The presenter reading `HX-Request`** to send a fragment or a page would break the
  rule that the presenter method decides page or fragment and reads no request header,
  and would give one outcome two renderings.
- **A redirect to the URL of the sale**, which then answers 404, chains two
  interactions for one step, as rejected for starting a sale.
- **`HX-Reselect` rather than swapping the whole document into `body`**: how htmx 4
  treats a response with `<html>` and `<head>` was not found in its documentation, and
  selecting `<main>` does not depend on it.
- The address bar is left alone: the URL the Cashier is on answers the same refusal on
  a reload.

Seen in a browser by navigation only, where the headers are on the response and
ignored. Their effect when a refusal is reached from a control is still read from the
documentation of htmx 4: today no control can reach one (see §Open threads).

## Why a stale page is told to reload, and by whom

Found in the browser smoke run of 2026-12-15 and decided the same day. A tab showed a
sale of one Cashier; another Cashier signed in from a second tab; the form of the first
tab then answered with Boot's error page (403), swapped into the sale card. Signing in
gives the session another CSRF token, the control still carried the old one, and the
CSRF filter refused the request before any controller. An expired session ends the same
way, and that is the ordinary case: a Cashier who comes back to the checkout.

- **The handler calls no use case.** Nothing reached the application: the filter chain
  could not tell that the request came from a page rendered for this session. That is
  the tier of authentication, which already sends a visitor to the login form with no
  use case behind it. A use case called from there would have no actor it can trust,
  nothing to decide, and the handler would need the URL mapping to pick one.
- **It presents nothing either.** The page the Cashier should see ("started by another
  cashier", in the case found) needs the sale loaded and its owner compared, which is
  the subcase's work. A handler which did that would be a second, unguarded way into
  the core.
- **It tells htmx to load the page again** (`HX-Refresh`). The reload is a plain `GET`
  and a real interaction, `cashierRequestsRecovery`, which presents what the user is
  now entitled to: the refusal of another Cashier's sale, the refusal of a user who is
  no Cashier, the login form and then the sale, or the sale with a fresh token. It is
  Larman's `*b` in the small: the page is lost, and the state is recovered from what is
  stored. It is not the chaining rejected for starting a sale: the first request never
  became an interaction.
- **A handler of our own, not the library's.** `htmx-spring-boot` ships
  `HxRedirectToPageAccessDeniedHandler`, which answers a missing token only (the
  session is gone). The case found is an invalid token: the session has one, the page
  carries another. Ours answers both, in a dozen lines.
- **What is lost** is what the Cashier had typed into the form.
- **Every URL a page can be on answers a `GET`**, which was already required for
  htmx 4's history; the reload relies on the same property.

## Why a refused actor is a named outcome

`security.md` lets a failed assertion travel to the outermost `catch`, where the
presenter reads the error's `userAuthenticated` flag to choose a rendering. Here the
interaction catches `InsufficientPrivilegesError` at the assertion and calls
`presentErrorIfUserIsNotCashier`. Two reasons: in this project `presentError` means an
unforeseen fault and answers 500, while a Manager who opens the checkout is an
anticipated outcome with its own page; and the presenter then needs no type of
`core.port.security`, so the web adapter keeps entering the core through use cases and
models only. A missing authentication still travels to the catch-all: the filter chain
makes it unreachable over HTTP.

The filter chain decides authentication only. Restricting `/checkout` to the Cashier
role there would make the use case's refusal unreachable and untestable from the web.

## Why UI strings are hard-coded

Larman's special requirements ask for internationalized text. The demo uses English
strings in the templates (decided 2026-12-14): message keys would add a file to follow
for every control without showing anything about the methodology.

## Methodology assessment

Template `clean-ddd-core-only` was chosen as the closest fit (no ZK, no BPMN), with
`security.md` added for the `Cashier` / `Manager` roles. No methodology module covers
htmx/Thymeleaf presentation; this project is where those conventions get worked out.

First observations from `ProcessSaleUseCase`: the four-step shape of an interaction
which writes fits `cashierStartsNewSale` without adjustment, and the transaction port
needed one method (`doInTransaction(Runnable)`), no flag and no result.

After `cashierEntersItem`, the first load-guard-mutate interaction: the four-step shape
still fits without adjustment and the transaction port is unchanged, the declined
lock-aware block included. Behaviour reached the model exactly where the notes said it
would (`recordLine`, the two totals), and the use case body is checkpoints and one
builder call. The first boundary object (`CatalogItem`) cost nothing: it stops at the
use case because the line is what is presented. What did not come out clean is the
prologue repeated across interactions which load a sale (§Agreed for item entry); it
became a subcase before the third copy (§Why the prologue is a subcase).

After `ContinueSaleSubcase`: the guarded-prologue shape fits a single use case class as
it fits several use cases, and the extraction changed no behaviour. The parent's test
lost ten cases (five per interaction) for two each, and the four branches of the
prologue are tested once.

After `cashierEndsItemEntry`, the first interaction with a second state behind it: the
four-step shape needed one reading and no exception (an external call which is a query
belongs before the block). The lifecycle landed on the model as predicted (a status,
two predicates, two transitions), and the function of options came out as two `if`s
over those predicates. That is thin, and honest: today it adds nothing to what the
model says. Whether it earns its place is decided by the first option which depends on
more than the sale. The interaction itself is six statements, of which two are the
subcase and the guard.

After the Manager override, the first interaction of a second actor: the four-step
shape fits both interactions without adjustment, and neither needed a port beyond one
new primitive on the security port. The second actor cost a checkpoint and nothing
structural: the subcase written for the Cashier opens the Manager's interaction too,
because the session it checks is still the Cashier's. The single-use grant came out as
one nullable field, two predicates and two transitions, and its contested consumption
was already covered by the version of the sale. The function of options now says
something a status alone does not (the same status, two sets), though still from the
sale alone. What the slice did not test is the override as admissibility: no outcome
"this needs an override" exists, and the void will need one.

After the view model (§Why a template is handed a view model), the first change made
for the presenter alone: no methodology module covers a presenter of server-rendered
templates, and the convention was worked out here. The presenter went from the thinnest
artifact of the project, a map and the name of a template, to one with a rule of its
own and a unit test. It also showed where the named outcomes of the presenter port
carry information. The four success outcomes of a control have one body and hand over
the view of the stored sale: when a page is a function of stored state, every success
is "the sale as it is, with its options". A named outcome says something the state does
not only on the side of the refusals (what was typed, why, which status). The success
methods stay apart in the port, as the place where steps 8 and 9 will differ; today
they document the interaction and decide nothing. It is a second place where the
hypermedia thesis and the methodology pull apart (§Is UC1 a good exercise, "Two theses
compete").

### Is UC1 a good exercise for Clean DDD? (assessment of 2026-12-14)

Taken after two interactions, neither with domain logic: no load-guard-mutate, no
contested write, no external call. It says what the exercise promises, not yet what it
delivers.

**Where the methodology decided for us.** Two structural questions were settled by a
rule and its stated reason, with no debate: a refused actor is a named outcome because
the presenter may not take a port's type; the transaction port has one method because
nothing needed more. One question had to be chosen: `security.md` (the presenter reads
the error's flag) and the disjoint-doors rule pull apart (see §Why a refused actor is a
named outcome). A third was first counted here and was a rule misapplied: the option
enum was put in the model "because it reaches the presenter" (see §Why the options
belong to the use case). A rule cited without its scope settles a question wrongly and
just as quietly.

**What makes UC1 a good exercise.**

- *A built-in comparison.* Larman publishes his own design for the same text and goes
  the opposite way: system operations dissolve into a controller and a noun-derived
  object graph. A reader can check this project against his.
- *The extensions force the sorting.* They are dense and of different kinds, and the
  step-range labels ("3-6a", "at any time") are an availability function which Larman
  wrote down without modelling. The set of next options falls out of his text.
- *It finds holes in the specification.* Four before any domain logic: the screen
  before step 2, an amount tendered below the total, the list of sales, and the
  one-sale-per-register rule which suspend (3-6c) implies and nothing states.
- *The hard cases exist.* Credit authorization (an external answer decides the write)
  and the Manager override (two actors, one session) will test the doctrine instead of
  illustrating it.

**Where it is weak.**

- *Aggregate emergence gets little exercise.* UC1 is one actor, one aggregate and a
  mostly linear conversation. Expected result: `Sale`, its lines, a payment and a
  product description survive much as Larman has them, while `Register`, `Store` and
  the controller disappear. Real, but modest. Emergence needs a second use case pulling
  on the same data; *Handle Returns*, which Larman names, is the obvious candidate.
- *One class of some 25 interactions is a presentation risk.* It follows the doctrine,
  but a sceptical reader sees a very long class and concludes "transaction script".
  The demo has to make visible what keeps it from being one: the function which
  computes the options, and the policies on the model.
- *Two theses compete.* UC1 serves the hypermedia thesis (modes, step ranges) at least
  as well as it serves Clean DDD, and a point of sale in a browser turns the device
  steps (cash drawer, printer, card reader) into stubs.

**When to judge.** After credit payment and the Manager override are written. If the
four-step shape of a writing interaction and the single-use grant come out clean
there, the demo is convincing; if they need exceptions, that is the more interesting
result to write about.

### Does the implementation live up to the promise? (assessment of 2026-12-16)

Taken after seven interactions of about 25: steps 2 to 5 and the Manager override, no
payment yet. These are readings proposed in a discussion, not decisions. Where one
takes a position on an open thread, the thread says so.

**The input port is more than ceremony**, for three things a model-first start would
not have given. It forced the sorting of the extensions: a method name for every step
an actor initiates is what produced "Where an extension goes". It found holes in the
text (§Is UC1 a good exercise). And it names the actor where the framework cannot:
`managerAuthorizesOverride` runs under the principal of the Cashier.

**The process is not visible in the input port alone.** An interface has no order.
What the code delivers is three files: who acts is the input port, what is shown for
which outcome is the presenter port, when a step is available is `offeredBy`. The
"when" of the input port is JavaDoc ("Not offered on a sale without a line"), which
says `offeredBy` again in prose: the one rule of the core which is stated twice with
nothing to keep the two together. Within an interaction the promise is kept
(`cashierEntersItem` reads as steps 3, 3b, 3a and 4). Across interactions it is kept by
`offeredBy` and by nothing else, which is the state machine of Larman's ch. 29.

**What is ceremony.** The envelope of an interaction (the subcase, the guard, two
`catch`), and the success outcomes of the presenter port (see above, after the view
model). One class for the whole user goal has eight collaborators at seven
interactions, and each interaction uses a few of them; the split by phase stays
rejected for the reasons of §Cut of UC1 into interactions.

**Interactions first, the model after.** The gain is "a scenario makes a state" (§Why
two regimes): status and tax as two facts, the override as a slot which ends on a line,
`priceAuthorizedBy`. Noun analysis would have produced none of them, and Larman's
`isComplete`, which nothing reads, is the counter-exhibit. Two reservations:

- *The rule which is practised is not the one which was stated.* §Why the model is not
  written first says that behaviour moves onto a model when a second interaction needs
  the same computation. Every transition of `Sale` has one caller and went onto the
  model at once. As practised: a change of state is the model's from its first caller,
  and only a derived computation waits for a second.
- *The model is shaped by one use case.* The four predicates of `Sale` map one to one
  onto four options, and `AWAITING_PAYMENT` is named for the next step. With one use
  case on the aggregate, a domain model cannot be told from the state record of
  Process Sale. *Handle Returns* remains the test.

**Against Larman's classes: fewer nouns, more state.** `Store` is gone and nothing is
lost. `ProductCatalog` and `ProductDescription` became a port and a boundary object,
and the line keeps the price it was given, where his line asks the description. His
controller is the input port; `Register.currentSale` is the subcase, now checked on
every request. Part of the simplification is state which moved from the controller and
the session onto the aggregate. There is one loss. Extension `*a` is a mode of the
System, and its own examples (a cash balance change, resuming a suspended sale on
another register) concern no sale in progress: without a register, a grant has only a
sale to be stored on. And half the verdict is missing: `Payment`, the price rules (the
"pluggable business rules" of the special requirements) and the accounting and
inventory adapters are not written.

**The two enums are not the dichotomy.** `SaleStatus` is the nodes of a state machine
and `ProcessSaleOption` its edges; every state machine has both, Larman's included. The
pair which is Martin's application rule against enterprise rule is the predicates of
`Sale` against the options, and today that pair is an identity: `offeredBy` is four
`if`s over four predicates. The predicates are then `sale.options()` written as four
booleans, the "`Delivery` mistake" one level down. The evidence of §Why the options
belong to the use case (`START_NEW_SALE`, `REQUEST_RECOVERY`) is about options no sale
would have claimed, the two which are not in the function.

**The decision is inevitable; its place is the project's.** A hypermedia system must
decide somewhere which controls it sends. Usually that hides in a link assembler of the
adapter, or in the client. What is added here is the set as a value, computed in the
use case and handed through the presenter port. The two layers stand in a subset
relation: what is offered is accepted, and a rule of the use case only narrows. It
holds by construction as long as the predicates are shared. `ProcessSaleOptionTest` is
a table of sets per state and does not test that the transition of an offered option
is accepted; an option which reads the actor or other sales will need that test.

**Where the dichotomy is strained is `Sale`.** By Martin's criterion an enterprise rule
would exist without the system, and "item entry mode" and "Manager-authorized mode"
are, in Larman's words, modes of the System. Interactions which hold no conversation
need the state of the process stored, and the sale is the only stored thing: state of
the application sits in the enterprise object. §Why two regimes accepts that. Two
positions follow, each on an open thread: a status is named for a fact, and "at least
one line" is a rule of the use case.

## Open threads

- **Scope of UC1.** Which extensions the demo implements. Larman himself leaves 7c
  (check) and 7d (debit) as stubs.
- **One sale in progress per cashier.** Nothing restricts yet when a Cashier may start a
  sale, so one Cashier can hold several. Larman's suspend (3-6c) only makes sense if a
  checkout holds one sale at a time: with the rule, the list of the landing page
  becomes "my sale in progress, at most one" (recovery, `*b`) plus the suspended sales
  (resume, 1a). To decide with the lifecycle slice; it also decides what "list of
  sales" means, which Larman does not have.
- **Is "at least one line" a rule of the model or of the use case.** `canEndItemEntry`
  holds it, so the transition refuses a sale without lines, while the constructor
  accepts a sale awaiting payment which has none. It is either an invariant of the
  object (then the constructor's) or a rule of availability (then `offeredBy`'s alone).
  The test proposed for a check in a transition: name the fact of the sale which would
  become false. `recordLine` passes (the tax was calculated for these lines). 3-6a runs
  to step 6: removing the last line of a sale which has its tax forces the answer.
  Position of 2026-12-16, not acted on: the use case's. No fact of a sale becomes false
  when item entry ends without a line, and in `offeredBy` alone it would be the first
  step the model accepts and the use case does not offer. The last line of a taxed sale
  can still overturn it.
- **A status named for a fact or for the next step.** `AWAITING_PAYMENT` names what
  comes next, which is the vocabulary of options. Named for the fact (item entry has
  ended), 5a-1a would need no constant: "ended, and no tax" is derived in `offeredBy`.
  Against it: the sale is deliberately the state of the process, so a status which
  reads like Larman's mode is the design. To decide with 5a-1a. Position of 2026-12-16,
  not acted on: the fact. The model then stores facts, `offeredBy` derives the mode
  from them, and the function stops being an identity without waiting for a second use
  case.
- **A lost version check and a stale page.** Both are an actor who acted on a view
  which is no longer true. The page caught by the guard is presented (409, the sale as
  it is); the write caught at the save reaches `presentError` (500). The named outcome
  was declined in §Agreed for item entry, before the guard existed; whether the guard
  changes that goes with the thread on `presentError` under htmx.
- **Should a transition demand evidence of the check made before it.** For a rule the
  model can state and not enforce (the void limit: removing a line knows no actor), the
  use case is the only guarantor. The override is the first case of such evidence:
  `recordLineAtManualPrice` requires it, spends it and writes its Manager on the line
  (§Agreed for the Manager override). It worked there because the evidence is stored
  state of the same aggregate. Still open: whether that is a rule of the project, and
  what the evidence is for a check whose result is not stored (the void limit under the
  limit, with no Manager involved).
- **Sealed phase types, considered and not taken.** The two statuses hold different
  data (the tax): the constructor's two cross-checks and the throwing `totalWithTax()`
  are a sum type written as an enum and a nullable field. Phase types would carry the
  guard's result to the transition, which would then not check the status again. Not
  taken for the demo: the mapping would cost, and it would be a second thesis. Not
  ruled out for good.
- **A sale awaiting payment is a dead end.** It offers nothing until the first payment
  interaction (`cashierEntersCashTendered`) is written; the Cashier can only look at
  it. Accepted for the slice which ended item entry.
- **Extensions 5a and 5a-1a.** They wait for a tax calculator which can fail. 5a-1a is
  where the status and the tax stop coinciding (item entry ended, no tax), so the
  constructor invariant of `Sale` and the tax port's missing error type change with
  it.
- **A sale cannot be left.** A sale offers its own steps and nothing else; its
  page, and the pages of the three refusals, have no control which leads back to the
  landing page: the Cashier uses the browser. Whether leaving a sale for the landing
  page is an option (a constant for `cashierVisitsCheckout`) belongs with the
  one-sale-per-cashier thread.
- **What an override authorizes, once it authorizes more than one thing.** Today an
  override is spent by the one Manager-mode operation which exists, so it carries no
  kind. With 4a or the void (3-6a-2a) an override given for one could be spent on the
  other: it then needs a scope, named by whoever asks for it. The void is also the
  other order (attempt, refusal, override, repeat), and its line disappears, so the
  Manager has no line to be written on. Wider than scope is where a grant lives when
  it concerns no sale in progress, as Larman's own examples of `*a` do: there is no
  register to hold it (§Does the implementation live up to the promise?).
- **An override which is given and not wanted.** It stays on the sale until spent or
  until item entry ends; no control gives it back. Larman's "System reverts to
  Cashier-authorized mode" follows the operation and says nothing of an override which
  is not used. An exclusive mode with a cancel control was the alternative.
- **Extension 3c.** A manual category code (flowers, cards) is a manual price which no
  Manager authorizes. Written into `cashierEntersItemAtManualPrice` as first planned, it
  makes the option always offered and the override a policy on the category; as an
  interaction of its own it leaves the override as it is. The line would then have an
  item-like code and no authorizer, which the constructor of `SaleLine` allows already.
- **The override code is guessed without limit.** Nothing counts the attempts or slows
  them. A demo, but a real register would lock.
- **A typed price larger than the column.** `Money` has no upper bound and
  `unit_price` is `numeric(12,2)`: a price of eleven digits or more before the point
  passes every checkpoint and fails at the save, as a fault of the store
  (`presentError`). A bound would be a rule of the line or a policy on manual prices;
  neither has a requirement behind it yet.
- **Customer steps with two actors.** 7b-1 (Customer enters credit account information)
  and 7b-8 (Customer signs) have no system actor here. Proposed: the Cashier keys the
  account, and the signature is on paper. Larman's p. 72 allows both (variations 7a and
  7b) and leaves the first as an open issue of his own ("can the customer directly use
  the card reader, or does the cashier have to do it?").
- **Credit payment and the shape of a writing interaction.** The authorization answer
  decides the write, while the methodology puts the transaction block before external
  calls. Larman's display-then-confirm steps give a persisted pending payment first, but
  "approved and not recorded" remains possible and needs a decision.
- **`presentError` under htmx.** `presentError` answers 500 with the error fragment.
  htmx 4 swaps every response except 204 and 304, error statuses included (htmx 2 did
  not), so reached from a control the fragment replaces the content of `#register`:
  the sale disappears behind "something went wrong" until a reload. That is also what
  the loser of two overlapping entries sees. Whether the error belongs elsewhere on
  the page is not designed; the refusals are (§Why a refusal says itself that it is a
  page).
- **Confirmed in a browser, and not.** Smoke run of 2026-12-15 (Firefox), seen: a
  control posts as an htmx `fetch`; a started sale replaces the content of `#register`
  and the address bar takes the URL of the sale; a reload shows the sale and the back
  button returns to the landing page; rejected entries (422, 400) and the step which is
  not offered (409, two tabs on one sale) are swapped in place like a recorded entry;
  the item field has the focus again after a swap; the end of item entry shows
  subtotal, tax and total and no control; a refusal reached by navigation is the page,
  with its three `HX-*` headers on the response; the control of a tab whose user has
  changed makes the tab reload and land on the refusal page (`HX-Refresh` on a 403 is
  honoured by htmx 4). Not seen: a refusal reached from a control replacing `<main>`.
  Not seen either, since the Manager override was written (2026-12-16): the dialog
  opened by `command="show-modal"` and closed by `command="close"` or Escape, the code
  field taking the focus in it, the dialog gone after the swap, the browser not offering
  to keep the code, the manual-price panel taking the focus. All of it is asserted on
  the HTML only. After the templates were handed a view (2026-12-16) the application
  was run by hand and reported working; which of these items were looked at is not
  recorded.
- **The refusals cannot be reached from a control today, except by a forged request.**
  A change of user changes the CSRF token, so a stale tab never gets as far as the use
  case (§Why a stale page is told to reload, and by whom). They become reachable within
  one session when a sale can change owner or disappear (resume, cancel). Until then
  the `HX-Retarget` design is asserted on responses only.
- **How much of the sale an outcome replaces.** Raised in the smoke run: a rejected
  entry answers the whole sale card when only the message is new. It was chosen (one
  fragment for every outcome of a control, and any answer heals a page whose lines are
  stale), at the price of sending the lines again. The alternative, a message slot
  which a rejection alone targets, is the same question as where `presentError` lands;
  to decide as one.
- **One message slot, and where its text lives.** `SaleView` has five outcome flags of
  which one at most is raised, and the template five alert blocks: one slot written as
  five. A single slot needs either the text in the presenter (against §Why UI strings
  are hard-coded) or a key which the template turns into a text, a `th:switch`, which
  the template grammar refuses today. It goes with the thread above and with
  "`presentError` under htmx": the three ask what a rejection sends and where it lands.
- **The refusal pages are handed a loose text.** `sale-not-found` and
  `sale-of-another-cashier` read `saleId` from the model map and not from a view. They
  decide nothing, but a mistyped name there is silent, and the template grammar allows
  the plain variable. A view for a page of one text was judged not worth its class.
- **An outcome which is handed more than it shows.** `presentErrorIfOptionIsNotOffered`
  receives the step which was taken, and the web presenter does not use it: the page
  says the same for every option. The parameter stays in the port, where another
  presenter could name the step.
- **An htmx `GET` with an expired session.** Every control is a `POST` and is refused
  at the CSRF check first. htmx 4 requests the URL again on back and forward; with an
  expired session that request meets the login redirect, not the stale-page handler.
  Not looked at; the library has `HxRedirectToPageAuthenticationEntryPoint` for it.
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
