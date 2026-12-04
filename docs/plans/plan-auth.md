# Implementation plan: authentication

Backend implementation of Customer registration, shared login, logout, forgotten-password, and staff invitation acceptance.

UI language is English. Contract: [routes.md](../routes.md) section **Auth**. Behaviour: [FUNCTIONAL_SPECIFICATION.md](../FUNCTIONAL_SPECIFICATION.md).

Related frontend plan: [plan-auth.md](../../../vue-catalog/docs/plans/plan-auth.md).

---

## Traceability

| Kind | Location |
| --- | --- |
| Git | [git-workflow.md](../git-workflow.md) |
| Spec | §2.1–2.3, §2.8–2.10, §12.8, §19, §20.1, §21, §22.1–22.2, §23.6 |
| API | [routes.md](../routes.md) **Auth** — `POST /api/v1/auth/register` through `POST /api/v1/auth/invitations/{token}/accept` |
| Conventions | [routes.md](../routes.md) **Conventions**: cookie session, CSRF `X-Catalog-Request: 1`, `Accept-Language`, `X-Time-Zone` |
| Schema | Flyway `src/main/resources/db/migration/` accounts, sessions, password-reset tokens, invitations, outbound emails |
| Visuals (client) | `../../../vue-catalog/docs/visuals/auth-login-*.html`, `auth-register-*.html`, `auth-forgot-password-*.html`, `auth-reset-password-*.html`, `auth-invitation-*.html`, `states-errors-access-desktop.html` |

---

## Git branches

Work in **java-spring-catalog**. Follow [git-workflow.md](../git-workflow.md): update `develop`, create one `feature/<short-name>` branch per change, Conventional Commits on that branch only, merge `--no-ff` into `develop`, then delete the feature branch. Do not start from `master`/`main` and do not reuse a branch for a different change.

| Sub-feature | Branch to create from `develop` |
| --- | --- |
| Shared prerequisites (session cookie, CSRF) | `feature/auth-session-cookie` |
| A — Customer registration | `feature/auth-register` |
| B — Login | `feature/auth-login` |
| C — Logout | `feature/auth-logout` |
| D — Forgotten password | `feature/auth-password-reset` |
| E — Accept staff invitation | `feature/auth-accept-invitation` |

Create with `git checkout -b <branch> develop` after `git checkout develop && git pull`.

## Tests (this plan)

Write tests on the **same feature branch** as the API. Use **JUnit** with Spring Boot tests. Use **Testcontainers PostgreSQL** (not H2) for repository and HTTP tests. Mock SMTP and mail delivery. **Do not** add Playwright or other browser E2E.

---

## Shared prerequisites (do first)

1. Opaque HTTP-only session cookie (`SESSION_COOKIE_NAME`, default `catalog_session`). SameSite `Lax` by default (`SESSION_COOKIE_SAME_SITE`). Use `None` only with `SESSION_COOKIE_SECURE=true` when the SPA is a different site than the API. Prefer a same-origin reverse proxy. No Bearer JWT.
2. Session row: hashed secret, account, IP, YAUAA-parsed UA (device, browser, OS, coarse label), `acceptLanguage`, IANA timezone, start/last-seen, revocation flag. Never store raw secret, geolocation, or fingerprint (§2.7).
3. Email uniqueness across **all** accounts (§2.2, §22.2).
4. Mutating requests require header `X-Catalog-Request: 1`; missing → `400`.
5. Persist mail in `outbound_emails` then send; SMTP failure does not roll back the business action ([routes.md](../routes.md) Mail convention, §22.19).
6. Schema note: staff carts need the `carts_require_customer` trigger change before Employee+ login merge ([routes.md](../routes.md) Schema note).

### Tests

1. Mutating request without `X-Catalog-Request: 1` → `400`.
2. Session cookie is HTTP-only; raw secret is not stored.
3. Email uniqueness is enforced across Customer and staff.

---

## Sub-feature A — Customer registration

**Spec:** §2.8, §12.8, §19  
**API:** `POST /api/v1/auth/register` ([routes.md](../routes.md) line heading)

### Steps

1. Validate body: email, password, `passwordConfirmation`, first name, last name. Optional `guestCart` array `{ productId, quantity }`.
2. Password mismatch or field lengths → `400` `VALIDATION`.
3. If email already belongs to any account → `409` `EMAIL_TAKEN`. Do not reveal staff vs Customer.
4. In one transaction:
   1. Create Customer account (role `CUSTOMER`).
   2. If an **unpaid Guest `PREORDER`** exists for that email: transfer it to the Customer; preserve creation time, expiry, snapshots, unpaid-access token, and reservation (§12.8).
   3. Do **not** attach Guest orders that reached `PLACED` or later.
   4. Create session; capture UA, IP, `Accept-Language`, `X-Time-Zone`.
   5. Merge `guestCart` into the new Customer cart with §3.5 rules (combine, cap, drop hidden/unavailable, return `adjustments`).
5. Set cookie. Return `201` with `me`, `cart`, `adjustments`, `transferredPreorderId` (UUID or `null`).
6. No registration email.

### Done when

- Duplicate email is refused uniformly.
- Unpaid Guest `PREORDER` for the same email becomes the Customer’s current order in the same transaction as account creation.
- Paid Guest orders stay Guest-owned.

### Tests

1. Duplicate email → `409` `EMAIL_TAKEN` (same for staff email).
2. Unpaid Guest `PREORDER` for the email is transferred; `PLACED` Guest order is not.
3. `guestCart` merge returns `adjustments`; cookie is set on `201`.
4. Password mismatch → `400` `VALIDATION`. No registration email row.

---

## Sub-feature B — Login

**Spec:** §2.2, §2.3, §3.5, §23.6  
**API:** `POST /api/v1/auth/login`

### Steps

1. One endpoint for Customer and Employee+.
2. Validate email + password + optional `guestCart`.
3. Unknown email or wrong password → same `401` `INVALID_CREDENTIALS` (no existence leak).
4. Create session; capture UA, IP, language, timezone.
5. Merge `guestCart` for **Customer and Employee+** using §3.5 (combine by product, cap at unreserved stock, remove hidden/unavailable, explain via `adjustments`).
6. Return `200` `{ me, cart, adjustments }` and set cookie.
7. SPA (not this API) routes Customer to catalog or saved destination, Employee+ to staff stock.

### Done when

- Staff can log in on the same page as Customers.
- Guest cart merge adjustments are returned so the SPA can toast them.

### Tests

1. Unknown email and wrong password both return `401` `INVALID_CREDENTIALS`.
2. One endpoint authenticates Customer and Employee+.
3. Merge applies to both roles and returns `adjustments`.

---

## Sub-feature C — Logout

**Spec:** §2.2, §2.7  
**API:** `POST /api/v1/auth/logout`

### Steps

1. Require valid session.
2. Revoke **current** session only.
3. Clear cookie.
4. Return `204`. Other sessions remain until revoked via `/me/sessions`.

### Tests

1. Current session is revoked; a second session for the same account remains active.
2. Cookie is cleared; subsequent authenticated call is `401`.

---

## Sub-feature D — Forgotten password

**Spec:** §2.10, §21  
**API:** `POST /api/v1/auth/password-resets` and `POST /api/v1/auth/password-resets/confirm`

### Request-link steps

1. Validate email format; invalid → `400` `VALIDATION`.
2. Always return `204` even if the email is unknown (no existence leak).
3. If an account exists: invalidate previous reset tokens; persist one-time `PASSWORD_RESET` mail; token TTL **5 minutes**.
4. Guest has no password; do nothing besides `204`.

### Confirm steps

1. Body: `token`, `password`, `passwordConfirmation`.
2. Mismatch → `400` `VALIDATION`.
3. Unknown, expired, or already used token → `404` `NOT_FOUND` (same as expired invitation).
4. On success: set password, consume token, `204`. Do not auto-login unless later specified (contract is `204` with empty body).

### Tests

1. Unknown email still returns `204`; no mail row.
2. Known email: previous tokens invalidated; `PASSWORD_RESET` mail persisted; TTL 5 minutes.
3. Confirm: unknown/expired/used token → `404`; success consumes token and does not set a session cookie.

---

## Sub-feature E — Accept staff invitation

**Spec:** §2.9, §2.6 (photo), §21  
**API:** `GET /api/v1/auth/invitations/{token}` and `POST /api/v1/auth/invitations/{token}/accept`

Invitation **creation** is [plan-invitations-roles-vat.md](plan-invitations-roles-vat.md).

### Preview steps

1. Public GET by secret token.
2. Return `{ email, role }` with `role` `EMPLOYEE` or `MANAGER`.
3. Unknown, accepted, superseded, or expired (7 days) → `404` `NOT_FOUND`. Do not leak other invitation emails.

### Accept steps

1. JSON or multipart (`photo` optional JPEG/PNG/WebP; server crop/resize **256×256**).
2. Fields: password, confirmation, first name, last name.
3. Create staff account with invitation role; email is the invitation email and is **immutable after acceptance** (§2.2).
4. If email became an account since invite → `409` `EMAIL_TAKEN`.
5. Mark invitation accepted; invalidate token.
6. Create session + cookie. Return `201` `{ me }`.
7. Any unpaid Guest `PREORDER` on that email remains Guest-only; Admin cancel or 24h expiry only (§2.9). Staff cannot complete shopper checkout.

### Tests

1. GET unknown/expired/accepted token → `404` without leaking other emails.
2. Accept creates staff account + session; email immutable afterwards.
3. Email already an account → `409` `EMAIL_TAKEN`.
4. Unpaid Guest `PREORDER` on that email is **not** transferred.

---

## Error and access mapping

| Situation | HTTP / code | Spec / routes |
| --- | --- | --- |
| CSRF header missing | `400` | Conventions |
| Duplicate email | `409` `EMAIL_TAKEN` | §2.2 |
| Bad login | `401` `INVALID_CREDENTIALS` | login Errors |
| Expired reset / invitation | `404` `NOT_FOUND` | §21 |
| Wrong image type on accept | `400` `VALIDATION` | §2.6 |

Access denial must not expose private account data (§21).

---

## Acceptance hooks

- §23.6 Guest cart merge on login.
- Registration while Guest `PREORDER` exists (§12.8).
- Staff invitation email used only on Guest orders remains eligible (§2.9).
- JUnit / Testcontainers coverage for each sub-feature above passes (no Playwright).
