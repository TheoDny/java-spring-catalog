# Implementation plan: restock workflow

Inbound supplier orders. Separate from sale orders and deliveries. Accepted quantities are the **only** stock increases.

Related: [plan-staff-products.md](plan-staff-products.md), [plan-suppliers-categories.md](plan-suppliers-categories.md). Frontend: [plan-restocks.md](../../../vue-catalog/docs/plans/plan-restocks.md).

---

## Traceability

| Kind | Location |
| --- | --- |
| Git | [git-workflow.md](../git-workflow.md) |
| Spec | §3.4, §3.8–3.9, §16.1, §17, §19, §20.2, §21, §22.6, §22.14, §23.5 |
| API | [routes.md](../routes.md) **Restocks** |
| Visuals | `staff-restocks-desktop.html`, `staff-restock-draft-desktop.html`, `staff-restock-decision-desktop.html`, `staff-restock-detail-desktop.html` |

---

## Git branches

Work in **java-spring-catalog**. Follow [git-workflow.md](../git-workflow.md): update `develop`, create one `feature/<short-name>` branch per change, Conventional Commits on that branch only, merge `--no-ff` into `develop`, then delete the feature branch. Do not start from `master`/`main` and do not reuse a branch for a different change.

| Sub-feature | Branch to create from `develop` |
| --- | --- |
| A — List | `feature/staff-restock-list` |
| B — Create draft | `feature/staff-restock-create` |
| C — Get / patch draft lines | `feature/staff-restock-draft` |
| D — Delete draft | `feature/staff-restock-delete` |
| E — Send | `feature/staff-restock-send` |
| F — Simulated supplier decision | `feature/staff-restock-decision` |

Create with `git checkout -b <branch> develop` after `git checkout develop && git pull`.

## Tests (this plan)

Write tests on the **same feature branch** as the API. Use **JUnit** with Spring Boot tests. Use **Testcontainers PostgreSQL** (not H2) for repository and HTTP tests. **Do not** add Playwright or other browser E2E.

---

## Status machine

```text
DRAFT → SENT → ACCEPTED | REFUSED | PARTIALLY_ACCEPTED
```

Terminal status is **computed** from accepted quantities (§17.1):

| Accepted vs ordered | Status |
| --- | --- |
| Every accepted = ordered | `ACCEPTED` |
| Every accepted = 0 | `REFUSED` |
| Any other valid mix | `PARTIALLY_ACCEPTED` |

`SENT` cannot return to `DRAFT`. Decision is final. Retry = new restock.

Drafts are a **shared** workspace, not owned by one employee (§17.2). All restock routes: Employee+. Line `comment`: Manager+ may set; Employee+ may read.

---

## Sub-feature A — List

**API:** `GET /api/v1/staff/restocks`

Page size **50**, newest first. Query `status`, `q` (reference or supplier name), `page`. Empty → `200` empty page.

### Tests

1. Empty list is `200` with no items.
2. Filters `status` and `q` apply; page size 50.

---

## Sub-feature B — Create draft

**API:** `POST /api/v1/staff/restocks` `{ supplierId }`

Unknown supplier → `404`. Creates `DRAFT` with **no lines**. Record `createdBy`.

### Tests

1. Unknown supplier → `404`.
2. Created restock is `DRAFT` with zero lines and `createdBy` set.

---

## Sub-feature C — Get / patch draft lines

**API:** `GET` / `PATCH /api/v1/staff/restocks/{restockId}`

### PATCH rules (`DRAFT` only)

1. Require `version`. Stale → `409` `VERSION_CONFLICT`.
2. Not `DRAFT` → `409` (documented `CANCEL_NOT_ALLOWED` / prefer `NOT_DRAFT`).
3. Each line: product **currently linked** to this supplier; `orderedQuantity` ≥ 1.
4. A product appears **once**.
5. Ignore `comment` unless caller is Manager+.
6. Unlinked product → `400` `VALIDATION`.

GET always returns actor ids/timestamps, supplier snapshot name, lines with SKU/name, ordered/accepted, comments.

### Tests

1. Unlinked product or duplicate product → `400`.
2. Employee PATCH ignores `comment`; Manager can set it.
3. Non-draft PATCH → `409`; stale `version` → `409`.

---

## Sub-feature D — Delete draft

**API:** `DELETE .../{restockId}`

`DRAFT` only → `204`. No stock change. Non-draft → `409`.

### Tests

1. Draft delete → `204` and stock unchanged.
2. SENT delete → `409`.

---

## Sub-feature E — Send

**Spec:** §17.4  
**API:** `POST .../send`

### Steps

1. Must be `DRAFT` with ≥1 line.
2. Status `SENT`; record `sentBy` / `sentAt`.
3. Freeze supplier and line snapshots **including SKU**.
4. Prevent further line edits.
5. **Do not** change stock.

### Tests

1. Empty draft cannot send.
2. Send freezes SKU snapshots; stock unchanged; further PATCH → `409`.

---

## Sub-feature F — Simulated supplier decision

**Spec:** §17.5, §24  
**API:** `POST .../decision`

### Steps

1. `SENT` only, once. Body `{ version, accepted: [{ productId, acceptedQuantity }] }`.
2. Each accepted qty integer **0 through ordered** (UI defaults to ordered).
3. Compute terminal status.
4. For every line with accepted > 0: increment product stock; insert one `RESTOCK_ACCEPTED` movement (product name/SKU snapshots, signed delta, resulting qty, restock reference, actor, timestamp).
5. Accepted 0: no movement for that line.
6. Record `decidedBy` / `decidedAt`.
7. Already decided or not `SENT` → `409`. Qty out of range → `400`.

There is no Supplier user. Employee+ simulates the response.

### Tests

1. All accepted = ordered → `ACCEPTED`; all 0 → `REFUSED`; mix → `PARTIALLY_ACCEPTED`.
2. Accepted > 0 increments stock and writes `RESTOCK_ACCEPTED`; accepted 0 writes no movement.
3. Second decision → `409`; qty out of range → `400`.
4. Stock increase happens **only** on this path.

---

## Done when

- Stock increases **only** here.
- Snapshots survive later product/supplier edits (§3.4, §22.18).
- §23.5 steps 4–6 pass.
- JUnit / Testcontainers coverage for each sub-feature above passes (no Playwright).
