# Implementation plan: homepage configuration (Manager+)

One homepage configuration: header carousel (≤8 images + internal links) and **Our selections** (≤8 products + 0–64 char description).

Public read is [plan-storefront.md](plan-storefront.md) `GET /home`. Frontend: [plan-homepage.md](../../../vue-catalog/docs/plans/plan-homepage.md).

---

## Traceability

| Kind | Location |
| --- | --- |
| Git | [git-workflow.md](../git-workflow.md) |
| Spec | §3.10, §5, §19, §20.2, §21, §23.5 step 9 |
| API | [routes.md](../routes.md) **Homepage (Manager+)** |
| Visuals | `manager-homepage-desktop.html`, `public-home-*.html` (preview must match Home) |

---

## Git branches

Work in **java-spring-catalog**. Follow [git-workflow.md](../git-workflow.md): update `develop`, create one `feature/<short-name>` branch per change, Conventional Commits on that branch only, merge `--no-ff` into `develop`, then delete the feature branch. Do not start from `master`/`main` and do not reuse a branch for a different change.

| Sub-feature | Branch to create from `develop` |
| --- | --- |
| A — Read staff homepage | `feature/staff-homepage-get` |
| B — Selections description | `feature/staff-homepage-description` |
| C — Carousel images | `feature/staff-homepage-carousel-upload` |
| D — Edit carousel link / delete / reorder | `feature/staff-homepage-carousel-edit` |
| E — Our selections products | `feature/staff-homepage-selections` |

Create with `git checkout -b <branch> develop` after `git checkout develop && git pull`.

## Tests (this plan)

Write tests on the **same feature branch** as the API. Use **JUnit** with Spring Boot tests. Use **Testcontainers PostgreSQL** (not H2) for repository and HTTP tests. Mock Garage/S3. **Do not** add Playwright or other browser E2E.

---

## Sub-feature A — Read staff homepage

**API:** `GET /api/v1/staff/homepage`

Return `version`, `selectionsDescription`, `hero` (`kicker`, `title`, `ctaLabel`, `ctaHref`), `carousel[]` (`id`, `sortOrder`, `imageUrl`, `href`, `kicker`, `title`, `ctaLabel`), `selections[]` (`productId`, `sortOrder`, `displayable`), `warnings[]` (e.g. hidden/missing selection product).

Staff must be warned when a configured entry is no longer displayable (§5.3). Hidden products may **remain stored**.

### Tests

1. Hidden/missing selection products appear in `warnings` but stay in `selections[]`.
2. Employee GET → `403`; Manager+ succeeds.

---

## Sub-feature B — Selections description

**API:** `PATCH /api/v1/staff/homepage` `{ version, selectionsDescription, hero? }`

Max 64 characters → else `400`. Stale version → `409` `VERSION_CONFLICT`. Shopper heading is always **Our selections** (not stored).

### Tests

1. Description > 64 → `400`.
2. Stale `version` → `409` `VERSION_CONFLICT`.

---

## Sub-feature C — Carousel images

**API:** `POST /api/v1/staff/homepage/carousel` multipart `file` + `href`

### Image

JPEG/PNG/WebP; fit **1080×1080** keep aspect ratio; PUBLIC media.

### href validation (refuse otherwise `400`)

1. Root-relative application path beginning with `/`.
2. No scheme, no protocol-relative `//`, no fragment-only.
3. No routes outside this application.
4. Catalog destinations: `/catalog` plus query (`?category=audio`). Paths `/catalog/:slug` are **invalid**.

Max **8** items → `409` `IMAGE_LIMIT`.

### Tests

1. Invalid href (`http:`, `//`, `/catalog/audio`, `/javascript:…`, encoded `//`) → `400`; valid `/catalog?category=audio` persists. Same rules as the SPA `isValidHomepageHref`.
2. Ninth image → `409` `IMAGE_LIMIT`.
3. Non JPEG/PNG/WebP → `400`.

---

## Sub-feature D — Edit carousel link / delete / reorder

| Method | Path | Rule |
| --- | --- | --- |
| `PATCH` | `/staff/homepage/carousel/{itemId}` | `{ href, kicker, title, ctaLabel }` — `href` same validation; overlay fields optional |
| `DELETE` | `/staff/homepage/carousel/{itemId}` | Re-pack `sortOrder` 0…n; `204` |
| `PUT` | `/staff/homepage/carousel/order` | `{ itemIds }` permutation of current ids |

### Tests

1. PATCH href uses the same validation as create.
2. DELETE re-packs `sortOrder` 0…n.
3. PUT order with a non-permutation → `400`.

---

## Sub-feature E — Our selections products

**API:** `PUT /api/v1/staff/homepage/selections` `{ version, productIds }`

### Steps

1. Array order = display order. Max 8.
2. Unknown product → `400`.
3. Hidden products **may be stored**; storefront `GET /home` skips them without breaking remaining order.
4. Out-of-stock published products stay displayable.

No categories, multiple named selections, title, active flag, or section display order in this version (§3.10).

### Tests

1. Max 8; unknown product → `400`.
2. Hidden product may be stored; public `GET /home` skips it.
3. Out-of-stock published products remain displayable.

---

## Preview

Preview is a **frontend** concern: same Home page, Add to cart **inert** (no navigation, no cart mutation). API is still `GET /home` + config GET.

---

## Done when

- Public home skips hidden selections; staff GET returns `warnings`.
- Invalid carousel hrefs never persist.
- Product appears in Our selections only after this PUT (§23.5.9).
- JUnit / Testcontainers coverage for each sub-feature above passes (no Playwright).
