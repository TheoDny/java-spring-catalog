# Implementation plan: staff products, publication, images, stock list, movements

Employee+ catalog back-office. Supplier link/unlink is Manager+ (also listed here; list/detail of suppliers is [plan-suppliers-categories.md](plan-suppliers-categories.md)).

Frontend: [plan-staff-products.md](../../../vue-catalog/docs/plans/plan-staff-products.md).

---

## Traceability

| Kind | Location |
| --- | --- |
| Git | [git-workflow.md](../git-workflow.md) |
| Spec | §3.1, §3.9, §16, §19, §20.2, §21, §22.13–22.16, §23.5, §23.8 |
| API | [routes.md](../routes.md) **Staff products and stock** |
| Visuals | `staff-stock-desktop.html`, `staff-product-form-desktop.html`, `staff-stock-movements-desktop.html` |

---

## Git branches

Work in **java-spring-catalog**. Follow [git-workflow.md](../git-workflow.md): update `develop`, create one `feature/<short-name>` branch per change, Conventional Commits on that branch only, merge `--no-ff` into `develop`, then delete the feature branch. Do not start from `master`/`main` and do not reuse a branch for a different change.

| Sub-feature | Branch to create from `develop` |
| --- | --- |
| A — Stock / product list | `feature/staff-product-list` |
| B — Create product | `feature/staff-product-create` |
| C — Read / update product | `feature/staff-product-update` |
| D — Images | `feature/staff-product-images` |
| E — Publish / unpublish | `feature/staff-product-publish` |
| F — Product–supplier link | `feature/staff-product-suppliers` |
| G — Stock movement registry | `feature/staff-stock-movements` |

Create with `git checkout -b <branch> develop` after `git checkout develop && git pull`.

## Tests (this plan)

Write tests on the **same feature branch** as the API. Use **JUnit** with Spring Boot tests. Use **Testcontainers PostgreSQL** (not H2) for repository and HTTP tests. Mock Garage/S3. **Do not** add Playwright or other browser E2E.

---

## Sub-feature A — Stock / product list

**Spec:** §16.2  
**API:** `GET /api/v1/staff/products`

Page size **50**. Staff always receive **exact** `stockQuantity`.

| Query | Rule |
| --- | --- |
| `q` | SKU, name, or brand |
| `category` | Id or slug |
| `published` | `true` / `false` |
| `stock` | `OUT` or `LOW` (`LOW` = exact qty 1–5) |
| `supplier` | `NONE`, `ANY`, or supplier UUID |

Row fields: primary image, SKU, name, brand, `categoryPath`, exact stock, `published`, TTC, VAT %, `supplierCount`, `updatedAt`.

### Tests

1. Staff always receive exact `stockQuantity` (including ≥ 6).
2. `stock=LOW` is qty 1–5; `supplier=NONE|ANY|id` filters correctly.
3. Hidden products are listed.

---

## Sub-feature B — Create product

**Spec:** §3.1, §16.3  
**API:** `POST /api/v1/staff/products`

### Steps

1. Employee+. Body: `sku`, `name`, `brand`, `priceTtc` > 0, `vatRateId` **active**, `categoryId` **level 3**, `descriptionHtml`.
2. SKU: trim; remaining `^[A-Za-z0-9._-]{1,64}$`; uniqueness **case-insensitive** → `409` `SKU_TAKEN`. SKU never accepted on PATCH (`409` `SKU_IMMUTABLE`).
3. Sanitize TipTap HTML on write (`DescriptionHtml`, OWASP policy: p, headings, bold, italic, lists, https links). Persist the sanitized HTML. Strip to `description_plain`; length 1–1000. Empty after sanitize → `400` `VALIDATION`.
4. Create **hidden**, stock **0**, no images.
5. Return staff product detail `201`.

### Tests

1. Create is hidden, stock 0, no images.
2. Duplicate SKU case-insensitive → `409` `SKU_TAKEN`.
3. Non-leaf category, inactive VAT, or disallowed HTML → `400`.

---

## Sub-feature C — Read / update product

**API:** `GET` / `PATCH /api/v1/staff/products/{productId}`

### Steps

1. GET includes hidden products (unlike storefront 404).
2. PATCH optional fields + required `version`. Catalog edits **never** rewrite order/restock snapshots (§22.18).
3. `409` `VERSION_CONFLICT` on stale version.
4. Response includes `images`, `suppliers`, `published`, `publishedAt`, `stockQuantity`.

### Tests

1. Staff GET returns hidden products.
2. SKU on PATCH → `409` `SKU_IMMUTABLE`.
3. Catalog PATCH does not rewrite order/restock snapshots.
4. Stale `version` → `409`.

---

## Sub-feature D — Images (max 3)

**Spec:** §3.1  
**API:** `POST .../images`, `PUT .../images/order`, `DELETE .../images/{imageId}`

### Steps

1. JPEG/PNG/WebP only; decode; fit within **1080×1080** keeping aspect ratio; upload PUBLIC media.
2. Fourth image → `409` (`IMAGE_LIMIT` or `PUBLISH_REQUIREMENTS` as documented).
3. `sortOrder` 0 is primary catalog image.
4. Reorder: `imageIds` must be a permutation.
5. Deleting the last image is allowed; publish will then fail until another image exists.

### Tests

1. Fourth image → `409`.
2. Reorder requires a permutation.
3. Delete last image succeeds; subsequent publish fails.

---

## Sub-feature E — Publish / unpublish

**Spec:** §16.3–16.4, §23.8  
**API:** `POST .../publish`, `POST .../unpublish` with `{ version }`

### Publish

1. ≥1 image and valid leaf category; stock **may be 0**.
2. Else `409` `PUBLISH_REQUIREMENTS`.
3. Set `publishedAt` on first publication.

### Unpublish

1. Always allowed.
2. Product disappears from storefront listings; cannot be newly added to carts.
3. Existing carts drop it on validate.
4. Existing `PREORDER` **pay is refused** while hidden; snapshot and reservation remain until cancel/expiry.
5. Paid orders unaffected.

### Tests

1. Publish without image or leaf → `409` `PUBLISH_REQUIREMENTS`; stock 0 is allowed.
2. Unpublish: storefront GET 404; cart validate drops the product; PREORDER pay → `PRODUCT_HIDDEN`; reservation remains.

---

## Sub-feature F — Product–supplier link

**Spec:** §3.4  
**API:** `PUT` / `DELETE .../suppliers/{supplierId}` — **Manager+**

Unlink allowed even with restock history. Product with **no** linked supplier cannot be added to a restock ([plan-restocks.md](plan-restocks.md)).

### Tests

1. Employee PUT/DELETE suppliers → `403`; Manager+ succeeds.
2. Unlink with restock history succeeds; product cannot be added to a new restock.

---

## Sub-feature G — Stock movement registry

**Spec:** §3.9, §16.5  
**API:** `GET /api/v1/staff/stock/movements` — **no write routes**

Page size **50**, newest first.

| Query | Values |
| --- | --- |
| `productId` | UUID |
| `reason` | `SALE_RESERVED` \| `PREORDER_RELEASED` \| `SALE_CANCELLED_RELEASE` \| `RESTOCK_ACCEPTED` |
| `from` / `to` | Inclusive dates |

Keep `saleOrderReference` text after a hard-deleted `PREORDER`. `actorAccountId` when a staff action caused the movement. Stock **cannot** go negative; **no** manual correction; **only** accepted restock increases stock (§16.1, §22.14).

Empty list → `200` empty page (§21).

### Tests

1. No write routes exist (POST/PATCH/DELETE → 405 or 404).
2. Filters `productId`, `reason`, `from`/`to`; newest first, page 50.
3. Hard-deleted PREORDER still exposes `saleOrderReference` text.
4. Empty page is `200`.

---

## Shelf-placement workflow (end-to-end)

Implement so §16.3 / §23.5 is possible:

1. Create hidden stock 0 → 2. Edit + images + VAT + leaf category → 3. Manager links supplier → 4. Restock accept → 5. Publish → 6. Appears in catalog; Our selections only after homepage plan.

---

## Done when

- Storefront never sees hidden products; staff GET does.
- SKU immutable and case-insensitive unique.
- Unpublish blocks pay, not reservation (§23.8).
- JUnit / Testcontainers coverage for each sub-feature above passes (no Playwright).
