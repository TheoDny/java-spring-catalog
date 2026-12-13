# Implementation plan: storefront catalog API

Public/optional-auth reads for Home, category tree, catalog search/filter/sort/pagination, and product detail.

Related: [plan-homepage.md](plan-homepage.md) (Manager writes), [plan-staff-products.md](plan-staff-products.md) (publication). Frontend: [plan-storefront.md](../../../vue-catalog/docs/plans/plan-storefront.md).

---

## Traceability

| Kind | Location |
| --- | --- |
| Git | [git-workflow.md](../git-workflow.md) |
| Spec | §3.1–3.2, §3.10, §4–7, §16.1, §19, §20.1, §21, §22.3, §22.15–22.16 |
| API | [routes.md](../routes.md) **Storefront catalog** — `GET /api/v1/home`, `/categories`, `/catalog/products`, `/catalog/products/{productId}` |
| Conventions | Shopper stock: include `stockQuantity` **only** when exact stock is 0–5; omit at 6+ |
| Visuals | `public-home-*.html`, `public-catalog-*.html`, `public-product-detail-*.html` |

---

## Git branches

Work in **java-spring-catalog**. Follow [git-workflow.md](../git-workflow.md): update `develop`, create one `feature/<short-name>` branch per change, Conventional Commits on that branch only, merge `--no-ff` into `develop`, then delete the feature branch. Do not start from `master`/`main` and do not reuse a branch for a different change.

| Sub-feature | Branch to create from `develop` |
| --- | --- |
| A — Home payload | `feature/storefront-home` |
| B — Category tree | `feature/storefront-categories` |
| C — Catalog listing | `feature/storefront-catalog` |
| D — Product detail | `feature/storefront-product-detail` |

Create with `git checkout -b <branch> develop` after `git checkout develop && git pull`.

## Tests (this plan)

Write tests on the **same feature branch** as the API. Use **JUnit** with Spring Boot tests. Use **Testcontainers PostgreSQL** (not H2) for repository and HTTP tests. **Do not** add Playwright or other browser E2E.

---

## Hard rules for all shopper GETs

1. Auth **Optional**: cookie unused for visibility. An Employee+ cookie **must not** reveal hidden products on these paths ([routes.md](../routes.md) Storefront catalog intro). Hidden products are staff-only ([plan-staff-products.md](plan-staff-products.md)).
2. Guest and Customer see **published** products only (§3.1, §16.4).
3. `ProductSummary.stockQuantity` omitted when stock ≥ 6; send `0` when out of stock on **detail**; cards omit or send `0` per ProductSummary rule (omit ≥ 6; include 0–5).
4. Nobody receives numeric stock through **filters or facet counts** (§6.3).
5. Pagination: `page` 1-based; if page is past the last page, return the **last valid page** (§6.5, Conventions).

---

## Sub-feature A — Home payload

**Spec:** §5, §3.10, §6.6–6.8  
**API:** `GET /api/v1/home`

### Steps

1. Load the single homepage configuration.
2. `carousel`: ordered items (max 8) with `id`, public `imageUrl`, root-relative `href`.
3. `topLevelCategories`: level-1 nodes for department links.
4. `selections.description` (0–64 chars) and `products` as `ProductSummary[]`:
   - Skip hidden or missing products without breaking order of remaining entries (§5.3).
   - Keep out-of-stock **published** products (client shows `Out of stock`).
   - Empty `products` is valid; SPA keeps the **Our selections** heading.
5. Product cards are the same summary shape as catalog (no quantity selector in the API).

### Done when

- Hidden selection products never appear in `products`.
- Carousel `href` values are stored as validated internal paths (write-side in homepage plan).

### Tests

1. Hidden selection products are omitted from `products` without breaking remaining order.
2. Out-of-stock published products remain.
3. Employee+ cookie does not reveal hidden products on `GET /home`.

---

## Sub-feature B — Category tree

**Spec:** §3.2, §4  
**API:** `GET /api/v1/categories`

### Steps

1. Return three nested levels: `id`, `name`, `slug`, `description`, `level`, `parentId`, `children`.
2. Used by storefront nav and catalog sidebar. Selecting a node includes **all descendant** products in catalog query (Sub-feature C).

### Tests

1. Tree has exactly three nested levels with slug/name/description.

---

## Sub-feature C — Catalog listing

**Spec:** §6  
**API:** `GET /api/v1/catalog/products`

### Query implementation

| Param | Rule |
| --- | --- |
| `q` | Match name, brand, and `description_plain` (stripped TipTap HTML). Published only. |
| `category` | **Slug**; include all descendants of that node |
| `brand` | Repeatable; **OR** within brands |
| `availability` | Only `IN_STOCK` (quantity > 0). No low-stock / out-of-stock filter values |
| `priceMin` / `priceMax` | Inclusive euros; `10` = €10.00; invalid range → `400` `VALIDATION` |
| `sort` | Default `NAME_ASC` on **every** entry including search. Also `NAME_DESC`, `PRICE_ASC`, `PRICE_DESC`. No relevance / newest |
| `page` | Page size **27** |

Filter groups combine with **AND**. Changing any filter is a client concern for resetting page; server still accepts `page`.

### Facets

1. `facets.brands`: values derived from currently published products matching **other** filters; **ignore** the `brand` query when computing the facet list.
2. Counts must not encode exact stock.

### Response

Page wrapper + `items` (`ProductSummary[]`) + `facets`. Empty result is `200` with `totalItems: 0` (SPA empty state §21).

### Tests

1. Default sort is `NAME_ASC` including when `q` is set; no relevance sort.
2. Parent `category` slug includes descendant products.
3. Brand facet ignores the `brand` query; counts must not encode exact stock.
4. Invalid price range → `400`; empty match → `200` `totalItems: 0`.
5. Page past last returns the last valid page; page size 27.
6. Hidden products never appear, even with a staff cookie.

---

## Sub-feature D — Product detail

**Spec:** §7, §3.1 description HTML  
**API:** `GET /api/v1/catalog/products/{productId}`

### Steps

1. Unknown **or unpublished** → same `404` `NOT_FOUND` (no leak).
2. Return `descriptionHtml` (TipTap HTML, not escaped plain text).
3. `images` in staff-defined `sortOrder`.
4. `categoryPath` from level 1 to leaf.
5. `stockQuantity`: include `0` when out of stock; include 1–5; **omit** when ≥ 6.
6. No reviews, related products, or variants.

### Tests

1. Unpublished and unknown ids both return `404` `NOT_FOUND`.
2. `descriptionHtml` is HTML, not stripped text.
3. `stockQuantity`: 0 included; 1–5 included; ≥ 6 omitted.

---

## Stock message contract (payload only)

| Exact qty | JSON | Client copy (frontend plan) |
| --- | --- | --- |
| 0 | `stockQuantity: 0` | `Out of stock` |
| 1–5 | `stockQuantity: N` | `Only N left` |
| ≥ 6 | field omitted | no message |

Add-to-cart is [plan-cart.md](plan-cart.md). Publication is independent of stock (§22.15).

---

## Acceptance hooks

- §23.1 steps 1–2 (discover published product).
- §23.5 step 8 (published product appears in catalog).
- §23.5 step 9 (Our selections only after homepage configuration).
- JUnit / Testcontainers coverage for each sub-feature above passes (no Playwright).
