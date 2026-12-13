# Implementation plan: suppliers and categories

Manager+ write; Employee+ read (and assign existing leaf category on the product form in [plan-staff-products.md](plan-staff-products.md)).

Frontend: [plan-suppliers-categories.md](../../../vue-catalog/docs/plans/plan-suppliers-categories.md).

---

## Traceability

| Kind | Location |
| --- | --- |
| Git | [git-workflow.md](../git-workflow.md) |
| Spec | §3.2, §3.4, §16.3, §19, §20.2, §21 |
| API | [routes.md](../routes.md) **Suppliers and categories** |
| Visuals | `manager-suppliers-desktop.html`, `manager-supplier-detail-desktop.html`, `manager-categories-desktop.html` |

---

## Git branches

Work in **java-spring-catalog**. Follow [git-workflow.md](../git-workflow.md): update `develop`, create one `feature/<short-name>` branch per change, Conventional Commits on that branch only, merge `--no-ff` into `develop`, then delete the feature branch. Do not start from `master`/`main` and do not reuse a branch for a different change.

| Sub-feature | Branch to create from `develop` |
| --- | --- |
| A — Supplier list / create / edit | `feature/staff-suppliers` |
| B — Link products from supplier detail | `feature/staff-supplier-product-links` |
| C — Category tree | `feature/staff-categories` |

Create with `git checkout -b <branch> develop` after `git checkout develop && git pull`.

## Tests (this plan)

Write tests on the **same feature branch** as the API. Use **JUnit** with Spring Boot tests. Use **Testcontainers PostgreSQL** (not H2) for repository and HTTP tests. **Do not** add Playwright or other browser E2E.

---

## Sub-feature A — Supplier list / create / edit

**Spec:** §3.4  
**API:** `GET /api/v1/staff/suppliers` (Employee+), `POST` / `PATCH` (Manager+)

### Steps

1. List page size **50**, `q` name search. No active flag. **No hard delete**.
2. Create: required unique `name`; required `description` 1–2000 chars.
3. PATCH Manager+ same fields + `version`.
4. Duplicate name → conflict (`409`).
5. GET `{supplierId}` (Employee+): supplier fields + **all linked products** (id, sku, name, published, stock).

Restock snapshots keep supplier **name** even after later rename.

### Tests

1. Employee POST/PATCH → `403`; GET succeeds.
2. Duplicate name → `409`; no DELETE route.
3. Rename does not rewrite restock supplier-name snapshots.

---

## Sub-feature B — Link products from supplier detail

Product↔supplier PUT/DELETE lives on product routes ([plan-staff-products.md](plan-staff-products.md) Sub-feature F). Supplier detail UI calls those endpoints.

Unlink allowed when restock history exists. Product with zero suppliers cannot be added to a restock.

Empty linked-product list is a required empty state (§21 **no linked supplier**).

### Tests

1. Unlink with restock history succeeds.
2. Product with zero suppliers cannot be added to a restock (assert via restock PATCH).

---

## Sub-feature C — Category tree (staff)

**Spec:** §3.2  
**API:** `GET /api/v1/staff/categories`, `POST`, `PATCH /{categoryId}`, `DELETE /{categoryId}`

### Model

- Exactly three levels: 1 → 2 → 3.
- Name required, **unique among siblings**.
- Optional Manager+-editable `description` 0–32 characters (examples in §3.2).
- Products assignable only to **level-3 leaves**.

### GET (Employee+)

Full tree for product form and category admin. Each node includes `productCount`
(assigned products; only level-3 leaves are non-zero).

### POST (Manager+)

Body: `name`, `parentId` (null = level 1), optional `description`. Reject creating a 4th level.

### PATCH (Manager+)

Rename and/or description. Sibling uniqueness. Do not move nodes between parents unless later specified — **this version: rename/description only** (spec says create and rename).

### DELETE (Manager+)

Refuse while the node has **children or products** → `409`. Otherwise `204`.

Employee+ may only **assign** an existing leaf on product PATCH; they cannot create/rename/delete categories.

### Tests

1. Fourth-level POST is refused.
2. Sibling duplicate name → conflict.
3. DELETE with children or products → `409`; empty leaf → `204`.
4. Employee POST/PATCH/DELETE → `403`; GET tree succeeds.
5. Product assign to non-leaf → `400` (product plan may own this assertion).

---

## Storefront consumers

Public tree is `GET /api/v1/categories` ([plan-storefront.md](plan-storefront.md)). Selecting a parent includes descendant products.

---

## Done when

- Three-level invariant is enforced in the database and API.
- Suppliers cannot be hard-deleted.
- Category delete blocked by children or products.
- JUnit / Testcontainers coverage for each sub-feature above passes (no Playwright).
