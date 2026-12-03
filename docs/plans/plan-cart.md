# Implementation plan: carts

Guest cart is **local** (SPA). Customer and Employee+ have **one server-side cart** each. This plan covers validate, CRUD, and merge.

Related: [plan-auth.md](plan-auth.md) (login/register merge), [plan-checkout.md](plan-checkout.md). Frontend: [plan-cart.md](../../../vue-catalog/docs/plans/plan-cart.md).

---

## Traceability

| Kind | Location |
| --- | --- |
| Git | [git-workflow.md](../git-workflow.md) |
| Spec | §3.5, §6.8, §8, §19, §21, §22.1, §22.4, §22.12, §23.6–23.7 |
| API | [routes.md](../routes.md) **Cart** — `POST /cart/validate` through `POST /cart/merge` |
| Schema | Change trigger `carts_require_customer` so Employee+ can own a cart **before** staff carts |
| Visuals | `public-cart-*.html`, `states-loading-empty-desktop.html`, `states-confirmations-feedback-desktop.html` |

---

## Git branches

Work in **java-spring-catalog**. Follow [git-workflow.md](../git-workflow.md): update `develop`, create one `feature/<short-name>` branch per change, Conventional Commits on that branch only, merge `--no-ff` into `develop`, then delete the feature branch. Do not start from `master`/`main` and do not reuse a branch for a different change.

| Sub-feature | Branch to create from `develop` |
| --- | --- |
| A — Guest validate | `feature/cart-validate` |
| B — Authenticated cart read | `feature/cart-get` |
| C — Add line | `feature/cart-add-line` |
| D — Update quantity | `feature/cart-patch-line` |
| E — Remove line | `feature/cart-delete-line` |
| F — Merge Guest into account cart | `feature/cart-merge` |

Create with `git checkout -b <branch> develop` after `git checkout develop && git pull`.

## Tests (this plan)

Write tests on the **same feature branch** as the API. Use **JUnit** with Spring Boot tests. Use **Testcontainers PostgreSQL** (not H2) for repository and HTTP tests. **Do not** add Playwright or other browser E2E.

---

## Domain rules (all cart writes)

1. A line stores **product id + positive integer quantity only**. No stored price (§3.5, §22.4).
2. Quantity cannot exceed **current unreserved** stock.
3. Hidden products cannot be **newly** added; they are removed on validation (`REMOVED_HIDDEN`).
4. Out-of-stock lines stay visible long enough to explain, with `selectable: false`; they must be removed before checkout (§8.2).
5. Excess quantity is capped (`CAPPED`); shopper is told via `adjustments`.
6. Reservation starts at `PREORDER`, **not** at cart or preview (§22.12).
7. Employee+ may add and view; they cannot confirm a `PREORDER` (checkout plan).
8. CSRF header required on mutating cart routes.

`CartAdjustment.type`: `REMOVED_HIDDEN` | `REMOVED_UNAVAILABLE` | `CAPPED`.

Shopper `stockQuantity` on hydrated lines follows 0–5 / omit ≥ 6.

---

## Sub-feature A — Guest validate (no persist)

**Spec:** §8.2  
**API:** `POST /api/v1/cart/validate` — Public

### Steps

1. Body `{ lines: [{ productId, quantity }] }`. Empty/invalid → `400` `VALIDATION`.
2. Hydrate current name, brand, `priceTtc`, `vatPercentage`, image, stock, `selectable` in a read-only transaction (`open-in-view` is off; product images’ media and the VAT rate are lazy).
3. Drop hidden products (adjustment `REMOVED_HIDDEN`).
4. Cap over-stock (`CAPPED`). Zero-stock remains with `selectable: false`.
5. Do **not** persist. Return `lines` + `adjustments`.

SPA calls this on cart open, after local quantity change, and before checkout.

### Tests

1. Hidden products dropped with `REMOVED_HIDDEN`; over-stock capped with `CAPPED`.
2. Zero-stock line remains `selectable: false`.
3. No cart row is persisted for Guest validate.

---

## Sub-feature B — Authenticated cart read

**Spec:** §8.2  
**API:** `GET /api/v1/cart` — Session

### Steps

1. Load the single cart for the account (Customer or Employee+).
2. Revalidate and **persist** removals and caps.
3. Return `{ itemCount, version, lines, adjustments }`.
4. `itemCount` is used by the header **Cart · N** control.

### Tests

1. GET revalidates and **persists** caps/removals.
2. Employee+ can GET a cart after the trigger change.
3. Shopper `stockQuantity` follows 0–5 / omit ≥ 6.

---

## Sub-feature C — Add line

**Spec:** §6.8  
**API:** `POST /api/v1/cart/lines`

### Steps

1. Body `{ productId, quantity }`. Product cards send `quantity: 1`.
2. Unknown or hidden → `404` `NOT_FOUND`.
3. Stock 0 → `422` `OUT_OF_STOCK`.
4. If line exists, increase then cap at available stock; include `CAPPED` adjustment when reduced.
5. Return full cart JSON (`200`).

### Tests

1. Hidden/unknown product → `404`.
2. Stock 0 → `422` `OUT_OF_STOCK`.
3. Existing line increases then caps; `CAPPED` when reduced.

---

## Sub-feature D — Update quantity

**API:** `PATCH /api/v1/cart/lines/{productId}`

### Steps

1. `quantity` ≥ 1.
2. Missing line → `404`.
3. If requested > stock → `422` `STOCK_INSUFFICIENT` (and/or cap per listing Errors — implement as documented: capped or refused; persist a consistent choice: **cap + `CAPPED` adjustment** matching §8.2, or `422` when the client asked an impossible qty — prefer persisting cap on GET revalidate and returning `422` only when the PATCH cannot apply a positive qty).
4. Return full cart JSON.

**Implementation decision (lock this in):** On PATCH, if quantity > stock, **cap** to stock, persist, return `200` with `adjustments: [{ type: "CAPPED", … }]`. Return `422` `STOCK_INSUFFICIENT` only when stock is 0 (line not selectable; client must DELETE).

### Tests

1. Quantity > stock → `200` with `CAPPED`.
2. Stock 0 → `422` `STOCK_INSUFFICIENT`.
3. Missing line → `404`.

---

## Sub-feature E — Remove line

**API:** `DELETE /api/v1/cart/lines/{productId}`

Missing line → `404`. Success `200` remaining cart.

### Tests

1. Missing line → `404`; success returns remaining cart JSON.

---

## Sub-feature F — Merge Guest into account cart

**Spec:** §3.5, §23.6  
**API:** `POST /api/v1/cart/merge` (also invoked internally from login/register)

### Indivisible merge

1. Combine quantities for the same `productId`.
2. Cap combined quantity at current available stock (`CAPPED`).
3. Remove hidden (`REMOVED_HIDDEN`) and unavailable (`REMOVED_UNAVAILABLE`) products.
4. Return `adjustments` for **every** automatic change.
5. SPA clears the local Guest cart only after `200`.

### Tests

1. Same `productId` quantities combine then cap.
2. Hidden → `REMOVED_HIDDEN`; unavailable → `REMOVED_UNAVAILABLE`.
3. Every automatic change appears in `adjustments`.

---

## Concurrent stock

Cart never reserves. Two shoppers may both hold quantity 1 of a last unit. First `PREORDER` wins; second confirmation revalidates (§23.7, checkout plan). Stock never goes negative.

---

## Done when

- Guest validate is stateless; session GET persists sanitization.
- Staff carts work after schema trigger change.
- Merge adjustments match §3.5 steps 1–5.
- JUnit / Testcontainers coverage for each sub-feature above passes (no Playwright).
