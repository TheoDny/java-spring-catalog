# Implementation plan: staff sale orders and delivery transitions

Employee+ fulfilment workspace. Shopper pay/cancel/tokens: [plan-customer-orders.md](plan-customer-orders.md). Emails: spec §15.

Frontend: [plan-staff-orders.md](../../../vue-catalog/docs/plans/plan-staff-orders.md).

---

## Traceability

| Kind | Location |
| --- | --- |
| Git | [git-workflow.md](../git-workflow.md) |
| Spec | §3.6–3.7, §12.2, §12.4, §12.7, §12.9–12.10, §13, §15, §18, §19, §22.6–22.10, §22.17, §23.1, §23.4 |
| API | [routes.md](../routes.md) **Staff sale orders** |
| Visuals | `staff-orders-desktop.html`, `staff-order-detail-desktop.html`, `states-confirmations-feedback-desktop.html` |

SPA shows confirmation dialogs; these POSTs **commit**. No status skipping or reverting (§12.2).

---

## Git branches

Work in **java-spring-catalog**. Follow [git-workflow.md](../git-workflow.md): update `develop`, create one `feature/<short-name>` branch per change, Conventional Commits on that branch only, merge `--no-ff` into `develop`, then delete the feature branch. Do not start from `master`/`main` and do not reuse a branch for a different change.

| Sub-feature | Branch to create from `develop` |
| --- | --- |
| A — Staff order list | `feature/staff-order-list` |
| B — Staff order detail | `feature/staff-order-detail` |
| C — Start preparation | `feature/staff-order-start-preparation` |
| D — Dispatch | `feature/staff-order-dispatch` |
| E — Mark delivered | `feature/staff-order-mark-delivered` |
| F — Staff cancel PLACED | `feature/staff-order-cancel-placed` |
| G — Admin cancel PREORDER | `feature/staff-preorder-admin-cancel` |

Create with `git checkout -b <branch> develop` after `git checkout develop && git pull`.

## Tests (this plan)

Write tests on the **same feature branch** as the API. Use **JUnit** with Spring Boot tests. Use **Testcontainers PostgreSQL** (not H2) for repository and HTTP tests. Mock SMTP. **Do not** add Playwright or other browser E2E.

---

## Synchronized statuses (must be one transaction)

| Sale order | Delivery | Trigger |
| --- | --- | --- |
| `PREORDER` | none | Checkout plan |
| `PLACED` | `PENDING` | Pay |
| `PREPARING` | `PREPARING` | Start preparation |
| `SHIPPED` | `IN_TRANSIT` | Dispatch |
| `DELIVERED` | `DELIVERED` | Mark delivered |
| `CANCELLED` | `CANCELLED` | Permitted cancel before PREPARING |

Never expose contradictory pair (§13.2, §22.17). Dispatch/delivery **do not** change stock (§16.1).

---

## Sub-feature A — Staff order list

**Spec:** §18.1  
**API:** `GET /api/v1/staff/orders`

Page size **50**, newest first.

| Query | Rule |
| --- | --- |
| `q` | Order reference **or** shopper email |
| `status` | Sale-order status |
| `deliveryStatus` | Delivery status |
| `createdFrom` / `createdTo` | Inclusive dates |
| `page` | 1-based |

Row: reference, shopper email, created, sale status, delivery status when present, item count, TTC total.

Employee/Manager may **see** `PREORDER` rows; they cannot pay/cancel/edit them (§12.4).

### Tests

1. `q` matches reference or shopper email; page size 50.
2. PREORDER rows are listed for Employee.

---

## Sub-feature B — Staff order detail

**Spec:** §18.2  
**API:** `GET /api/v1/staff/orders/{orderId}`

### Steps

1. Return shopper order-detail JSON plus `actors` (`preparingBy`, `dispatchedBy`, `deliveredBy`) and `actions`.
2. Money, lines, email, address always read-only. Employee+ never pays.
3. `actions` subset of: `START_PREPARATION`, `DISPATCH`, `MARK_DELIVERED`, `CANCEL_PLACED`, `CANCEL_PREORDER` (Admin only).
4. Unknown id → `404`.

### Tests

1. `actions` never includes Pay.
2. Employee/Manager PREORDER detail is read-only (`CANCEL_PREORDER` absent).
3. Unknown id → `404`.

---

## Sub-feature C — Start preparation

**Spec:** §12.9, §13.3  
**API:** `POST .../start-preparation`

1. Only `PLACED` / delivery `PENDING`.
2. Set both to `PREPARING`; record actor + timestamp; delivery event.
3. Persist `PREPARING` email (reference + same order-access link).
4. Wrong status → `409` `CANCEL_NOT_ALLOWED`.

### Tests

1. Only `PLACED`/`PENDING` succeeds; pair becomes PREPARING/PREPARING; stock unchanged.
2. Wrong status → `409`; `PREPARING` mail persisted.

---

## Sub-feature D — Dispatch

**Spec:** §13.4  
**API:** `POST .../dispatch`

`PREPARING` → sale `SHIPPED`, delivery `IN_TRANSIT`; actor/time; event; `SHIPPED` email.

### Tests

1. Skip from PLACED → `409`.
2. Success pair SHIPPED/IN_TRANSIT; stock unchanged.

---

## Sub-feature E — Mark delivered

**Spec:** §13.5  
**API:** `POST .../mark-delivered`

Only `SHIPPED` / `IN_TRANSIT` → both `DELIVERED`; actor/time; final event; `DELIVERED` email.

### Tests

1. Only SHIPPED/IN_TRANSIT succeeds; both DELIVERED; stock unchanged.
2. Revert/skip → `409`.

---

## Sub-feature F — Staff cancel PLACED

**Spec:** §12.10, §23.4  
**API:** `POST .../cancel` `{ motive }` 1–280 chars required

### Steps

1. **`PLACED` only.** After PREPARING started → `409`.
2. Retain sale order `CANCELLED`; delivery `CANCELLED`; copy motive onto order (shopper can see it).
3. Restore committed stock; `SALE_CANCELLED_RELEASE` movements.
4. Simulated cancellation email with motive + access link.
5. Employee+ including Admin.

Customer cancel of `PLACED` is the shopper route (no motive).

### Tests

1. Motive required 1–280; missing → `400`.
2. After PREPARING → `409`.
3. Success: `CANCELLED` pair, `SALE_CANCELLED_RELEASE`, motive stored, email persisted.

---

## Sub-feature G — Admin cancel PREORDER

**Spec:** §12.4, §12.7  
**API:** `POST /api/v1/staff/preorders/{orderId}/cancel` — **Admin**

### Steps

1. Motive required for confirmation; **not stored** after hard delete.
2. Same stock/deletion/cart/email behaviour as **expiry**: release, `PREORDER_RELEASED`, hard-delete, **no cart restore**, **no email**.
3. Confirmation copy (frontend) must say the order will be permanently erased.
4. Employee/Manager → `403`. Not a `PREORDER` → `409`.

### Tests

1. Employee/Manager → `403`.
2. Hard-delete, `PREORDER_RELEASED`, no cart restore, no email, motive not stored.
3. Not PREORDER → `409`.

---

## Confirmation metadata (for SPA)

Each mutating endpoint’s success implies the dialog facts in §18.3: current state, resulting state, whether email is sent, whether stock changes, irreversibility. Return updated detail JSON so the UI can refresh.

---

## Done when

- No skip/revert; pair statuses always match.
- Guest paid orders remain visible to staff only (no shopper storefront page).
- §23.1 steps 9–10 and §23.4 pass.
- JUnit / Testcontainers coverage for each sub-feature above passes (no Playwright).
