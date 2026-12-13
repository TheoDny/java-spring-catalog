# Implementation plan: order preview and PREORDER creation

Preview does **not** reserve stock. Confirmation is one transaction: snapshot, create `PREORDER`, reserve stock, cart cleanup.

Related: [plan-cart.md](plan-cart.md), [plan-customer-orders.md](plan-customer-orders.md) (pay/cancel/expiry). Frontend: [plan-checkout.md](../../../vue-catalog/docs/plans/plan-checkout.md).

---

## Traceability

| Kind | Location |
| --- | --- |
| Git | [git-workflow.md](../git-workflow.md) |
| Spec | §9–12.8, §16.1, §19, §22.5–22.12, §23.1–23.3, §23.7–23.8, §24 |
| API | [routes.md](../routes.md) **Checkout and shopper orders** — `POST /checkout/preview`, `POST /checkout/preorders` |
| Money | §11; JSON euros, at most two decimals |
| Visuals | `public-order-preview-*.html`, `public-preorder-*.html` |

---

## Git branches

Work in **java-spring-catalog**. Follow [git-workflow.md](../git-workflow.md): update `develop`, create one `feature/<short-name>` branch per change, Conventional Commits on that branch only, merge `--no-ff` into `develop`, then delete the feature branch. Do not start from `master`/`main` and do not reuse a branch for a different change.

| Sub-feature | Branch to create from `develop` |
| --- | --- |
| A — Preview | `feature/checkout-preview` |
| B — Guest email gate | `feature/checkout-guest-email-gate` |
| C — Confirm PREORDER | `feature/checkout-create-preorder` |
| D — Guest PREORDER replacement | `feature/checkout-guest-preorder-replace` |

Create with `git checkout -b <branch> develop` after `git checkout develop && git pull`.

## Tests (this plan)

Write tests on the **same feature branch** as the API. Use **JUnit** with Spring Boot tests. Use **Testcontainers PostgreSQL** (not H2) for repository and HTTP tests. **Do not** add Playwright or other browser E2E.

---

## Actor split (implement before handlers)

| Cookie | Preview | Confirm |
| --- | --- | --- |
| None (Guest) | `email` + `address` + `lines` | Allowed if email is not an account |
| Customer | Account email read-only; `addressId` or new `address`; `lines` must be **selected cart lines** | Allowed; at most three unpaid `PREORDER`s |
| Employee+ | Allowed; `canConfirm: false`, `blockReason: "STAFF_CANNOT_ORDER"` | `403` `STAFF_CANNOT_ORDER` |

Delivery service label is always `Internal simulated delivery`. `deliveryFee` always `0`. Do not label payment as simulated in payloads (§24).

---

## Sub-feature A — Preview

**Spec:** §10.1, §8.3, §11  
**API:** `POST /api/v1/checkout/preview` — Optional auth

### Steps

1. Require at least one line. Missing address/email/lines → `400` `VALIDATION`.
2. Revalidate products: exist, published, positive qty, qty ≤ unreserved stock. Invalid → `422` `STOCK_INSUFFICIENT` with `details.adjustments`; confirm stays blocked.
3. Compute **current** TTC/HT/VAT (not frozen yet). Rounding at **line** level; totals = sum of displayed lines (§11).
4. Guest: echo editable email + address. Email must be a single RFC-like address (`Emails.isValid`). Customer: email from account; resolve `addressId` or accept new address object (`country` must be `FR`).
5. Staff: still return line money so the page can render; `canConfirm: false`.
6. **Do not** create an order, decrement stock, or remove cart lines.

Response includes `deliveryServiceLabel`, `deliveryFee`, `lines` (preview shape), totals, `adjustments`, `canConfirm`, `blockReason`.

### Tests

1. Preview does not create an order, decrement stock, or remove cart lines.
2. Invalid stock → `422` with `details.adjustments`.
3. Staff preview: `canConfirm: false`, `blockReason: STAFF_CANNOT_ORDER`.
4. Line rounding: totals equal the sum of displayed lines; `deliveryFee` is 0.

---

## Sub-feature B — Guest email gate

**Spec:** §10.2  
Run on confirm (and optionally preview so the SPA can disable confirm early):

1. Email belongs to Customer → `409` `EMAIL_IS_CUSTOMER` (must log in).
2. Email belongs to Employee+ → `409` `EMAIL_IS_STAFF`.
3. No account → continue.

### Tests

1. Customer email → `409` `EMAIL_IS_CUSTOMER`.
2. Staff email → `409` `EMAIL_IS_STAFF`.
3. Unknown email continues.

---

## Sub-feature C — Confirm PREORDER (indivisible)

**Spec:** §10.3, §12.5  
**API:** `POST /api/v1/checkout/preorders` — same body as preview

If **any** step fails, retain **no** order, stock movement, or cart removal.

### Transaction steps (lock order)

1. **Eligibility**
   - Employee+ → `403` `STAFF_CANNOT_ORDER`.
   - Customer already has three unpaid `PREORDER`s → `409` `PREORDER_LIMIT` with `details: { limit, count, expiresAt, preorders }` (SPA shows expiry).
   - Guest email checks (Sub-feature B).
   - Guest with an existing unpaid `PREORDER` for that email: **replacement** only if the **new** order can be created (Sub-feature D).
2. Revalidate selected lines (publication, qty, unreserved stock). Failure → `422` `STOCK_INSUFFICIENT` / `PRODUCT_HIDDEN`.
3. Snapshot product id, SKU, name, brand, primary image, quantity, unit TTC, VAT %, unit HT, line HT/VAT/TTC; snapshot email and delivery address; compute order totals.
4. Create sale order status `PREORDER`, human-readable reference, shopper type, optional Customer id. For Guest, generate secret **unpaid-access token** (return **once** as `unpaidToken`).
5. Decrement exact stock; refuse if it would go negative (row lock products).
6. Insert `SALE_RESERVED` stock movements (immutable, §3.9, §22.13).
7. Remove **selected** lines from Customer/staff cart; leave unselected lines. Guest has no server cart.
8. Commit. Persist `ORDER_PREORDER` mail (§15): Guest unpaid-access URL (`/preorders/{token}`); Customer `/account/orders/{id}`. SMTP failure does not roll back.

Customer response omits `unpaidToken`. Guest `201` includes pending-order JSON + `unpaidToken`.

### Tests

1. Employee+ confirm → `403` `STAFF_CANNOT_ORDER`.
2. Customer with three unpaid PREORDERs → `409` `PREORDER_LIMIT` with `expiresAt` and `preorders`.
3. Failure of any step leaves no order, no movement, no cart removal (rollback).
4. Success: stock decremented, `SALE_RESERVED` movements, selected cart lines removed; Guest `unpaidToken` once; Customer omits it.
5. Concurrent last-unit: first wins; second `422`; stock never negative.

---

## Sub-feature D — Guest PREORDER replacement

**Spec:** §12.5

1. Validate the new order can be created (stock, email, lines).
2. If not: leave the old `PREORDER` unchanged.
3. If yes, in the same transaction: release old reservation (`PREORDER_RELEASED` movements), **hard-delete** old `PREORDER` (no cart restore, no email), create and reserve the new one.
4. No replacement email.

### Tests

1. If the new order cannot be created, the old PREORDER and reservation stay.
2. Successful replacement: old hard-deleted, `PREORDER_RELEASED` then new `SALE_RESERVED`, no cart restore, no email.

---

## Money freeze

After create, unit TTC and VAT % are immutable on the order. Later catalog/VAT edits never rewrite snapshots (§11, §22.5, §22.18).

---

## Acceptance hooks

- §23.1 steps 3–5; §23.2 selected-line only; §23.7 concurrent confirmation; §23.3 cancel is the next plan.
- JUnit / Testcontainers coverage for each sub-feature above passes (no Playwright).
