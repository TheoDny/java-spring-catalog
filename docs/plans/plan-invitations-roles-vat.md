# Implementation plan: invitations, staff roles, VAT rates

Admin/Manager governance. Invitation **acceptance** is [plan-auth.md](plan-auth.md) Sub-feature E. Product form reads VAT via GET in this plan.

Frontend: [plan-invitations-roles-vat.md](../../../vue-catalog/docs/plans/plan-invitations-roles-vat.md).

---

## Traceability

| Kind | Location |
| --- | --- |
| Git | [git-workflow.md](../git-workflow.md) |
| Spec | §2.1, §2.4, §2.9, §3.3, §19, §20.2, §21, §22.2, §22.20 |
| API | [routes.md](../routes.md) **Invitations, roles, VAT** |
| Visuals | `manager-invitations-desktop.html`, `admin-roles-desktop.html`, `admin-vat-desktop.html`, `auth-invitation-*.html` |

---

## Git branches

Work in **java-spring-catalog**. Follow [git-workflow.md](../git-workflow.md): update `develop`, create one `feature/<short-name>` branch per change, Conventional Commits on that branch only, merge `--no-ff` into `develop`, then delete the feature branch. Do not start from `master`/`main` and do not reuse a branch for a different change.

| Sub-feature | Branch to create from `develop` |
| --- | --- |
| A — List / create / resend invitations | `feature/staff-invitations` |
| B — Staff role changes | `feature/staff-account-roles` |
| C — VAT rates | `feature/staff-vat-rates` |

Create with `git checkout -b <branch> develop` after `git checkout develop && git pull`.

## Tests (this plan)

Write tests on the **same feature branch** as the API. Use **JUnit** with Spring Boot tests. Use **Testcontainers PostgreSQL** (not H2) for repository and HTTP tests. Mock SMTP. **Do not** add Playwright or other browser E2E.

---

## Sub-feature A — List / create / resend invitations

**Spec:** §2.9  
**API:** `GET/POST /api/v1/staff/invitations`, `POST .../{invitationId}/resend` — Manager+

### Create steps

1. Body `{ email, role }` with `role` `EMPLOYEE` or `MANAGER`.
2. Manager inviting `MANAGER` → `403` `FORBIDDEN`. Admin may invite both.
3. Email already an account → `409` `EMAIL_TAKEN`.
4. One **pending** invitation per email → `409` `PENDING_INVITATION`.
5. Email used **only** by Guest sale orders is still eligible.
6. Persist `INVITATION` mail with SPA accept URL; expires in **7 days**.
7. `201` invitation object: `id`, `email`, `role`, `status`, `expiresAt`, `invitedBy`.

### Resend steps

1. `PENDING` only.
2. New token; previous link immediately `SUPERSEDED` (`404` on GET accept).
3. Reset expiry to 7 days from resend.

GET lists invitations for the workspace (pending and recent as implemented; include enough for the invitations table).

The application **never** creates Admin accounts or invites Admin (§2.1, §22.20).

### Tests

1. Manager inviting `MANAGER` → `403`; Admin inviting Manager succeeds.
2. Account email → `409` `EMAIL_TAKEN`; second pending → `409` `PENDING_INVITATION`.
3. Guest-order-only email is eligible.
4. Resend: old token GET accept → `404`; new expiry is 7 days.
5. Role `ADMIN` on create is refused.

---

## Sub-feature B — Staff role changes

**Spec:** §2.4  
**API:** `GET /api/v1/staff/accounts`, `PATCH /api/v1/staff/accounts/{accountId}/role` — **Admin**

### List

Staff accounts only: `EMPLOYEE`, `MANAGER`, `ADMIN`. Query `q` email/name. Do not list Customers here.

### PATCH `{ role, version }`

Allowed `role` values: `EMPLOYEE` or `MANAGER` only.

Refuse with `403` `FORBIDDEN` when:

1. Target is the caller (cannot change own role).
2. Target would become `ADMIN`.
3. Target is `CUSTOMER` or any Customer↔staff conversion.
4. Target is already `ADMIN` (cannot demote Admin unless later specified — spec: cannot promote to Admin; do not change Admin’s role via this UI).

Demotion Manager → Employee is **immediate**. Next Manager-only API call → `403`; SPA redirects to an allowed staff page.

`409` `VERSION_CONFLICT` on stale version.

### Tests

1. GET lists staff only (no Customers).
2. Self, Admin target, `ADMIN` role, Customer id → `403`.
3. Manager → Employee is immediate; next Manager-only call → `403`.
4. Stale `version` → `409`.

---

## Sub-feature C — VAT rates

**Spec:** §3.3  
**API:**

| Method | Path | Auth |
| --- | --- | --- |
| `GET` | `/staff/vat-rates` | Employee+ (product form) |
| `POST` | `/staff/vat-rates` | Admin |
| `PATCH` | `/staff/vat-rates/{vatRateId}` | Admin |
| `POST` | `.../activate` / `.../deactivate` | Admin |
| `DELETE` | `/staff/vat-rates/{vatRateId}` | Admin |

### Rules

1. Unique `name` (1–40); `percentage` 0–100, 2 decimals. Create starts **active**.
2. Duplicate name → `409` (documented as `EMAIL_TAKEN` in routes — implement that code **or** a dedicated `NAME_TAKEN`; SPA should treat 409 as duplicate name).
3. New product assignment: **active** rates only ([plan-staff-products.md](plan-staff-products.md)).
4. Existing products may **keep** a deactivated rate until staff pick another.
5. If used by a product **or** sale-order snapshot: cannot **delete**; cannot **change percentage** (`409` `VAT_IN_USE`). Rename via PATCH is allowed.
6. `inUse` on GET tells the Admin UI to disable percentage/delete.

### Tests

1. Duplicate name → `409`; create starts active.
2. Used rate: cannot delete or change percentage (`409` `VAT_IN_USE`); rename allowed.
3. Employee GET succeeds; Employee POST → `403`.
4. Existing product may keep a deactivated rate.

---

## Done when

- Manager cannot invite Manager; Admin can.
- Resend invalidates the previous link immediately.
- Role PATCH cannot create a second Admin.
- VAT percentage/delete blocked when in use; snapshots stay frozen (§22.18).
- JUnit / Testcontainers coverage for each sub-feature above passes (no Playwright).
