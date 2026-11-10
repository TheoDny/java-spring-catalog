# Implementation plan: addresses, dashboard, pay, cancel, tokens, expiry, mail

Shopper order follow-up after `PREORDER` exists. Creation is [plan-checkout.md](plan-checkout.md). Staff fulfilment is [plan-staff-orders.md](plan-staff-orders.md).

Frontend: [plan-customer-account.md](../../../vue-catalog/docs/plans/plan-customer-account.md), [plan-checkout.md](../../../vue-catalog/docs/plans/plan-checkout.md).

---

## Traceability

| Kind | Location |
| --- | --- |
| Git | [git-workflow.md](../git-workflow.md) |
| Spec | §9, §10.4–10.5, §12–15, §19, §20.1, §21, §22.7–22.11, §23.1–23.4, §23.8 |
| API | [routes.md](../routes.md) **Customer addresses and dashboard**; **Checkout and shopper orders** from `GET /account/orders` through `GET /orders/access/{token}` |
| Visuals | `customer-dashboard-*.html`, `customer-addresses-*.html`, `customer-address-form-*.html`, `customer-orders-*.html`, `customer-order-detail-*.html`, `public-preorder-*.html` |

---

## Git branches

Work in **java-spring-catalog**. Follow [git-workflow.md](../git-workflow.md): update `develop`, create one `feature/<short-name>` branch per change, Conventional Commits on that branch only, merge `--no-ff` into `develop`, then delete the feature branch. Do not start from `master`/`main` and do not reuse a branch for a different change.

| Sub-feature | Branch to create from `develop` |
| --- | --- |
| A — Account dashboard payload | `feature/account-overview` |
| B — Delivery address book | `feature/account-addresses` |
| C — Customer order lists | `feature/account-order-list` |
| D — Customer order detail | `feature/account-order-detail` |
| E — Pay (Customer) | `feature/account-order-pay` |
| F — Customer cancel | `feature/account-order-cancel` |
| G — Guest unpaid token | `feature/preorder-unpaid-token` |
| H — 24-hour expiry job | `feature/preorder-expiry-job` |
| I — Paid order-access token | `feature/order-access-token` |

Create with `git checkout -b <branch> develop` after `git checkout develop && git pull`.

## Tests (this plan)

Write tests on the **same feature branch** as the API. Use **JUnit** with Spring Boot tests. Use **Testcontainers PostgreSQL** (not H2) for repository and HTTP tests. Mock SMTP. **Do not** add Playwright or other browser E2E.

---

## Sub-feature A — Account dashboard payload

**Spec:** §14.1  
**API:** `GET /api/v1/account/overview` — Customer

### Steps

1. `firstName` for greeting.
2. `currentOrder`: one current order if any (`PREORDER`/`PLACED`/`PREPARING`/`SHIPPED`) with `id`, `reference`, `status`, `totalTtc`; else `null`.
3. `defaultAddress`: Address + `id` or `null`.
4. `recentOrder`: latest past-or-current card fields or `null`.
5. Do not include coupons, cards, phone, tracking codes.

### Tests

1. `currentOrder` is the unpaid/in-progress order or `null`.
2. Payload has no coupons, cards, phone, or tracking codes.

---

## Sub-feature B — Delivery address book

**Spec:** §9, §9.1  
**API:** `GET/POST /account/addresses`, `PATCH/DELETE /account/addresses/{addressId}`, `POST .../default`

### Field rules

Shared Address JSON: `fullName`, `line1`, `line2` optional, `city`, `postalCode`, `country` always `FR` (not selectable). Other country → `400` `VALIDATION`.

### Steps

1. First created address becomes default.
2. At least one address is required before **payment** (enforce on pay if book empty).
3. Cannot delete default until another default is selected → `409` `DEFAULT_ADDRESS`.
4. Cannot delete the last address → `409` `LAST_ADDRESS`.
5. Edit/delete never rewrites order or delivery snapshots.
6. Optimistic `version` on PATCH → `409` `VERSION_CONFLICT`.
7. Other account’s id → `404` (no leak).

Guest addresses are **not** stored in a book; they exist only on the order ([plan-checkout.md](plan-checkout.md) §9.2).

### Tests

1. First address becomes default; last/default delete → `409` `LAST_ADDRESS` / `DEFAULT_ADDRESS`.
2. Non-`FR` country → `400`; other account’s id → `404`.
3. PATCH stale `version` → `409`; snapshots on existing orders unchanged.

---

## Sub-feature C — Customer order lists

**Spec:** §14.2  
**API:** `GET /api/v1/account/orders?list=&page=`

| `list` | Statuses |
| --- | --- |
| `CURRENT` | `PREORDER`, `PLACED`, `PREPARING`, `SHIPPED` |
| `PAST` | `DELIVERED`, retained `CANCELLED` |

Page size **20**, newest first. Hard-deleted `PREORDER` rows are absent. Invalid `list` → `400`. Each item: `id`, `reference`, `createdAt`, `status`, `totalTtc`, `itemCount`.

### Tests

1. `CURRENT` vs `PAST` membership matches the status table.
2. Hard-deleted PREORDER is absent; invalid `list` → `400`.
3. Page size 20, newest first.

---

## Sub-feature D — Customer order detail

**Spec:** §14.3–14.4, §12.2  
**API:** `GET /api/v1/account/orders/{orderId}`

### Steps

1. Own order only; others → `404` not `403`.
2. Frozen lines and money; `deliveryFee` 0; `deliveryServiceLabel`; address snapshot; `shopperEmail`; timelines; `cancellationMotive` when retained.
3. `delivery` null until paid.
4. `actions` only currently permitted: `PAY`, `CANCEL_PREORDER` on unpaid; `CANCEL_PLACED` only if `PLACED`; none after PREPARING for shopper.
5. For `PREORDER` include `expiresAt` and `reservationSecondsLeft`.

### Tests

1. Other customer’s order → `404` not `403`.
2. `actions` only currently permitted; `delivery` null until paid.
3. PREORDER includes `expiresAt` / `reservationSecondsLeft`.

---

## Sub-feature E — Pay (Customer)

**Spec:** §12.3, §23.8  
**API:** `POST /api/v1/account/orders/{orderId}/pay`

### Pre-checks

1. Order exists, owned, still `PREORDER`; else `404` / `409` `CANCEL_NOT_ALLOWED`.
2. If 24h expiry has passed: **run expiry** (Sub-feature H) then `422` `EXPIRED`.
3. Reservation intact; all snapshot products still **published**. Hidden → `422` `PRODUCT_HIDDEN` (keep reservation and frozen order).
4. Stock check is the **existing reservation**, not leftover unreserved stock.

### On success (simulated pay always succeeds if checks pass, §11, §24)

1. Status `PLACED`; create Delivery `PENDING` (1:1, §22.7).
2. Status history entry.
3. Issue durable **order-access token**; persist `PLACED` confirmation mail with order reference + `/orders/:token` SPA URL (`APP_PUBLIC_BASE_URL`).
4. SMTP failure does not roll back (§22.19).
5. Return paid order JSON. Do not return tokens in JSON for Customer pay.

### Tests

1. Expired PREORDER: expiry runs then `422` `EXPIRED`.
2. Hidden product → `422` `PRODUCT_HIDDEN`; reservation kept.
3. Success: `PLACED` + Delivery `PENDING`; `PLACED` mail persisted; SMTP failure does not roll back; no token in JSON.

---

## Sub-feature F — Customer cancel

**Spec:** §12.6, §12.10  
**API:** `POST /api/v1/account/orders/{orderId}/cancel` — no motive

| State | Behaviour |
| --- | --- |
| `PREORDER` | Release stock, `PREORDER_RELEASED` movements, **hard-delete**, merge lines into cart (cap after release), no email, `200` `{ deleted: true, cart }` |
| `PLACED` | Retain `CANCELLED`, restore stock `SALE_CANCELLED_RELEASE`, cancel delivery, send cancellation email (no staff motive), return order JSON |
| Later | `409` `CANCEL_NOT_ALLOWED` |

### Tests

1. PREORDER cancel: hard-delete, stock released, lines merged into cart, no email, no `CANCELLED` row.
2. PLACED cancel: retained `CANCELLED`, stock restored, cancellation email.
3. After PREPARING → `409` `CANCEL_NOT_ALLOWED`.

---

## Sub-feature G — Guest unpaid token

**Spec:** §10.4–10.5, §14.4  
**API:** `GET/POST /api/v1/preorders/unpaid/{token}` (+ `/pay`, `/cancel`)

### Steps

1. GET pending JSON. Paid, expired, or unknown → `404` (same empty/not-found, §21).
2. Pay: same checks as Customer pay. After success, **unpaid token must 404**. Guest follow-up is emailed access token only. Response is `PLACED` JSON without `unpaidToken`.
3. Cancel: same as shopper `PREORDER` cancel but return `{ deleted: true, restoredLines }` for the SPA local cart. No email. No `CANCELLED` row.

Guest **cannot** cancel after payment (§12.10, §22.8).

### Tests

1. Paid/expired/unknown unpaid token → `404`.
2. After pay, unpaid token GET is `404`; response has no `unpaidToken`.
3. Cancel returns `{ deleted: true, restoredLines }`; Guest cannot cancel after pay.

---

## Sub-feature H — 24-hour expiry job

**Spec:** §12.7

Run periodically and also from Pay when expiry has passed:

1. Release reserved stock; `PREORDER_RELEASED` movements.
2. Hard-delete order; **do not** restore cart lines; **no** email.
3. Admin cancel of `PREORDER` is the same stock/cart/email behaviour ([plan-staff-orders.md](plan-staff-orders.md)); motive required in UI but **not retained**.

### Tests

1. Expired PREORDER: stock released, `PREORDER_RELEASED`, hard-delete, no cart restore, no email.

---

## Sub-feature I — Paid order-access token

**Spec:** §13.6, §14.4, §15  
**API:** `GET /api/v1/orders/access/{token}`

1. Unpaid tokens invalid here (`404`).
2. Return same shopper order-detail JSON; `"actions": []` (no pay/cancel).
3. Unknown/revoked → `404`.
4. Resend the **same** access URL in every parcel-status email: `PLACED`, `PREPARING`, `SHIPPED`, `DELIVERED`, paid `CANCELLED`.

### Tests

1. Unpaid token on this route → `404`.
2. Paid token: order-detail JSON with `"actions": []`.
3. Unknown/revoked → `404`.

---

## Mail matrix (implement with outbound_emails)

| Event | Email? |
| --- | --- |
| PREORDER create / shopper cancel / Guest replace / expiry / Admin PREORDER cancel | No |
| PLACED, PREPARING, SHIPPED, DELIVERED | Yes — reference + access link |
| Paid CANCELLED | Yes — reference, staff motive when present, access link |

---

## Done when

- Guest unpaid vs paid tokens never open each other’s resources.
- `PREORDER` is never stored as `CANCELLED`.
- Pay + unpublish interaction matches §23.8.
- JUnit / Testcontainers coverage for each sub-feature above passes (no Playwright).
