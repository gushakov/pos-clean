# UC1: Process Sale — working index

Condensed index of Craig Larman's fully dressed use case, *Applying UML and Patterns*
(3rd ed.), ch. 6, pp. 68–72. **The source is authoritative** — this file keeps Larman's
step and extension labels so design discussions can cite them, with the wording
shortened:
https://www.craiglarman.com/wiki/downloads/applying_uml/larman-ch6-applying-evolutionary-use-cases.pdf

Extracted from the PDF text on 2026-12-14; the use case was read in full (pp. 68–72).

## Header

- **Scope:** NextGen POS application. **Level:** user goal. **Primary actor:** Cashier.
- **Preconditions:** Cashier is identified and authenticated.
- **Success guarantee:** sale saved; tax correctly calculated; accounting and inventory
  updated; commissions recorded; receipt generated; payment authorization approvals
  recorded.

## Stakeholders and interests

| Stakeholder | Interest |
|---|---|
| Cashier | accurate, fast entry; no payment errors (drawer shortages come off their salary) |
| Salesperson | sales commissions updated |
| Customer | fast service; visible items and prices; proof of purchase for returns |
| Company | accurate records; payment receivables recorded; fault tolerance when remote services are down; fast accounting and inventory update |
| Manager | quick override operations; easy debugging of Cashier problems |
| Government tax agencies | tax collected on every sale (possibly several agencies) |
| Payment Authorization Service | well-formed authorization requests; accurate account of its payables to the store |

## Main success scenario

1. Customer arrives at checkout with goods and/or services.
2. Cashier starts a new sale.
3. Cashier enters item identifier.
4. System records the sale line item and presents description, price, running total
   (price from a set of price rules).
   *Cashier repeats 3–4 until done.*
5. System presents total with taxes calculated.
6. Cashier tells Customer the total and asks for payment.
7. Customer pays and System handles payment.
8. System logs the completed sale and sends sale and payment information to the external
   Accounting system (accounting, commissions) and Inventory system.
9. System presents receipt.
10. Customer leaves with receipt and goods.

## Extensions

**At any time**

- `*a` Manager requests an override operation: (1) System enters Manager-authorized
  mode; (2) Manager or Cashier performs one Manager-mode operation (cash balance change,
  resume a suspended sale on another register, void a sale, …); (3) System reverts to
  Cashier-authorized mode.
- `*b` System fails (all transaction-sensitive state must be recoverable from any step):
  (1) Cashier restarts, logs in, requests recovery; (2) System reconstructs prior state.
  - `2a` anomalies prevent recovery: System signals and records the error, enters a
    clean state; Cashier starts a new sale.

**Step 1**

- `1a` Customer or Manager asks to resume a suspended sale: (1) Cashier performs resume,
  enters the sale ID; (2) System displays the resumed sale with subtotal; (3) Cashier
  continues (more items or payment).
  - `2a` sale not found: System signals error; Cashier probably starts a new sale.

**Steps 2–4**

- `2-4a` Customer declares tax-exempt status: Cashier verifies and enters the status
  code; System records it for tax calculation.

**Step 3**

- `3a` Invalid item ID (not found): (1) System signals error, rejects entry;
  (2) Cashier responds:
  - `2a` human-readable ID exists: Cashier enters it manually; System displays
    description and price (`2a` again invalid → error, Cashier tries another method).
  - `2b` no ID but a price on the tag: Cashier asks Manager for an override; Manager
    overrides; Cashier enters the price manually and requests standard taxation.
  - `2c` Cashier performs *Find Product Help* to get the true ID and price.
  - `2d` otherwise asks an employee, then manual ID or manual price entry.
- `3b` Several of the same item category, unique identity unimportant: Cashier enters
  category identifier and quantity.
- `3c` Item requires manual category and price entry (flowers, cards): Cashier enters a
  special manual category code plus the price.

**Steps 3–6**

- `3-6a` Customer asks to remove (void) an item — legal only if the item value is below
  the Cashier void limit, else Manager override: (1) Cashier enters the item identifier
  for removal; (2) System removes it and displays the updated running total.
  - `2a` price exceeds the Cashier void limit: System signals error and suggests Manager
    override; Cashier gets the override and repeats.
- `3-6b` Customer tells Cashier to cancel the sale: Cashier cancels it on System.
- `3-6c` Cashier suspends the sale: (1) System records it for retrieval on any register;
  (2) System presents a "suspend receipt" with line items and a sale ID.

**Step 4**

- `4a` System-supplied price not wanted (e.g. complaint, lower price offered):
  Cashier requests approval; Manager overrides; Cashier enters the override price;
  System presents the new price.

**Step 5**

- `5a` Failure to reach the external tax calculation service: System restarts the
  service on the POS node and continues.
  - `1a` service does not restart: System signals error; Cashier may calculate and enter
    tax manually, or cancel the sale.
- `5b` Customer is eligible for a discount: Cashier signals the request and enters
  Customer identification; System presents the discounted total (discount rules).
- `5c` Customer has account credit to apply: Cashier signals the request and enters
  Customer identification; System applies credit down to price 0 and reduces the
  remaining credit.

**Step 6**

- `6a` Customer meant to pay cash but has too little: Cashier asks for another payment
  method (`1a` Customer cancels → Cashier cancels the sale).

**Step 7**

- `7a` Cash: (1) Cashier enters the amount tendered; (2) System presents the balance due
  and releases the cash drawer; (3) Cashier deposits cash, returns the balance;
  (4) System records the cash payment.
- `7b` Credit: (1) Customer enters credit account information; (2) System displays the
  payment for verification; (3) Cashier confirms; (4) System sends an authorization
  request to the external Payment Authorization Service; (5) System receives approval,
  signals it, releases the cash drawer; (6) System records the credit payment with the
  approval; (7) System presents the signature input mechanism; (8) Customer signs;
  (9) paper receipt, if any, goes into the drawer.
  - `3a` Cashier cancels the payment step: System reverts to "item entry" mode.
  - `4a` failure to collaborate with the external system: System signals error; Cashier
    asks for alternate payment.
  - `5a` payment denied: System signals denial; Cashier asks for alternate payment.
  - `5b` timeout: System signals timeout; Cashier retries or asks for alternate payment.
- `7c` Check — left unspecified by Larman ("…").
- `7d` Debit — left unspecified by Larman ("…").
- `7e` Cashier cancels the payment step: System reverts to "item entry" mode.
- `7f` Customer presents coupons: before payment, Cashier records each coupon; System
  reduces the price and records used coupons for accounting.
  - `1a` coupon is not for any purchased item: System signals error.

**Step 9**

- `9a` Product rebates: System presents rebate forms and rebate receipts per item.
- `9b` Customer requests a gift receipt (no prices): Cashier requests it; System
  presents it.
- `9c` Printer out of paper: System signals the fault if it can detect it; Cashier
  replaces paper and requests another receipt.

## Special requirements (p. 72)

- Touch screen UI on a large flat panel monitor; text visible from 1 metre.
- Credit authorization response within 30 seconds, 90% of the time.
- "Somehow", robust recovery when access to remote services (the inventory system is
  the example given) is failing.
- Language internationalization of the displayed text.
- Pluggable business rules, insertable at steps 3 and 7.
- The list ends with "…".

## Technology and data variations (p. 72)

The labels of this list are Larman's own: the **step** a variation applies to, plus a
running letter. They collide with extension labels without meaning them (variation `7a`
is about credit, which is extension `7b`). Cite them as "variation 7a".

| Variation | Text | Bears on |
|---|---|---|
| `*a` | Manager override entered by swiping an override card through a card reader, or by entering an authorization code on the keyboard | extension `*a` |
| `3a` | Item identifier entered by bar code laser scanner (if a bar code is present) or keyboard | step 3, extension `3a`-`2a` |
| `3b` | Item identifier may be any UPC, EAN, JAN or SKU coding scheme | step 3 |
| `7a` | Credit account information entered by card reader or keyboard | extension `7b`, step 1 |
| `7b` | Credit payment signature captured on the paper receipt; digital signature capture predicted to be wanted "within two years" | extension `7b`, steps 7–9 |

## Frequency of occurrence (p. 72)

Could be nearly continuous.

## Open issues (p. 72)

- What are the tax law variations?
- Explore the remote service recovery issue.
- What customization is needed for different businesses?
- Must a cashier take their cash drawer when they log out?
- Can the customer directly use the card reader, or does the cashier have to do it?
