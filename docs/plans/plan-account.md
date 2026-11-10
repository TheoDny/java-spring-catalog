# Implementation plan: current account, profile, and sessions

Backend for `GET/PATCH /me`, Customer email change, password change, staff photo, and session list/revoke.

Related: [plan-auth.md](plan-auth.md), [plan-customer-orders.md](plan-customer-orders.md) (addresses live there with dashboard). Frontend: [plan-account.md](../../../vue-catalog/docs/plans/plan-account.md), [plan-staff-profile.md](../../../vue-catalog/docs/plans/plan-staff-profile.md).

---

## Traceability

| Kind | Location |
| --- | --- |
| Git | [git-workflow.md](../git-workflow.md) |
| Spec | §2.5–2.7, §19, §20.1–20.2, §21 |
| API | [routes.md](../routes.md) **Current account** — `GET /api/v1/me` through `DELETE /api/v1/me/sessions/{sessionId}` |
| Visuals | `customer-profile-*.html`, `customer-sessions-*.html`, `staff-profile-desktop.html`, `states-confirmations-feedback-desktop.html` |

---

## Git branches

Work in **java-spring-catalog**. Follow [git-workflow.md](../git-workflow.md): update `develop`, create one `feature/<short-name>` branch per change, Conventional Commits on that branch only, merge `--no-ff` into `develop`, then delete the feature branch. Do not start from `master`/`main` and do not reuse a branch for a different change.

| Sub-feature | Branch to create from `develop` |
| --- | --- |
| A — Read current account | `feature/me-get` |
| B — Change names | `feature/me-patch-names` |
| C — Customer email change | `feature/me-email` |
| D — Password change | `feature/me-password` |
| E — Staff profile photo | `feature/me-photo` |
| F — Sessions list and revoke | `feature/me-sessions` |

Create with `git checkout -b <branch> develop` after `git checkout develop && git pull`.

## Tests (this plan)

Write tests on the **same feature branch** as the API. Use **JUnit** with Spring Boot tests. Use **Testcontainers PostgreSQL** (not H2) for repository and HTTP tests. Mock SMTP and Garage/S3. **Do not** add Playwright or other browser E2E.

---

## Sub-feature A — Read current account

**Spec:** §2.1, §19  
**API:** `GET /api/v1/me`

### Steps

1. Require valid non-revoked session.
2. Return `Me` JSON: `id`, `email`, `firstName`, `lastName`, `role`, `photoUrl`, `createdAt`, `version`.
3. `photoUrl` is meaningful for Employee+ only; Customer is always `null`.
4. `401` `UNAUTHENTICATED` when cookie missing/expired/revoked.

SPA uses this after boot to choose storefront vs staff chrome.

### Tests

1. Valid session returns `Me` including `version` and `role`.
2. Missing/revoked cookie → `401` `UNAUTHENTICATED`.
3. Customer `photoUrl` is always `null`.

---

## Sub-feature B — Change names

**Spec:** §2.5 (Customer), §2.6 (staff)  
**API:** `PATCH /api/v1/me`

### Steps

1. Body: `firstName`, `lastName`, `version` (optimistic lock).
2. Do **not** accept email here (staff email is immutable; Customer email uses `/me/email`).
3. Length validation → `400` `VALIDATION`.
4. Stale `version` → `409` `VERSION_CONFLICT`.
5. Return updated `Me`.

### Tests

1. Email in the PATCH body is ignored / rejected (not applied).
2. Stale `version` → `409` `VERSION_CONFLICT`.
3. Length validation → `400` `VALIDATION`.

---

## Sub-feature C — Customer email change

**Spec:** §2.5  
**API:** `PATCH /api/v1/me/email` — Auth **Customer only**

### Steps

1. Body: `email`, `currentPassword`, `version`.
2. Wrong current password → `401` `INVALID_CREDENTIALS`.
3. New email must be unique across all accounts → `409` `EMAIL_TAKEN`.
4. Refuse if an **unpaid Guest `PREORDER` already uses the new email** → `409` `GUEST_PREORDER_EMAIL`.
5. Apply immediately; new email is the login identifier.
6. Do not rewrite existing sale-order shopper-email snapshots.
7. Do not attach existing Guest orders that used the new email.
8. Employee+ calling this endpoint → `403` `FORBIDDEN`.

### Tests

1. Wrong current password → `401` `INVALID_CREDENTIALS`.
2. Taken email → `409` `EMAIL_TAKEN`; unpaid Guest `PREORDER` on the new email → `409` `GUEST_PREORDER_EMAIL`.
3. Success does not rewrite order snapshots or attach Guest orders.
4. Employee+ → `403`.

---

## Sub-feature D — Password change (authenticated)

**Spec:** §2.5, §2.6  
**API:** `PATCH /api/v1/me/password`

### Steps

1. Session required (Customer and Employee+).
2. Body: `currentPassword`, `password`, `passwordConfirmation`.
3. Mismatch → `400` `VALIDATION`. Wrong current password → `401` `INVALID_CREDENTIALS`.
4. Success `204`. Do not revoke other sessions here (revoke is explicit in Sub-feature F).

### Tests

1. Mismatch confirmation → `400`; wrong current password → `401`.
2. Success `204` leaves other sessions valid.

---

## Sub-feature E — Staff profile photo

**Spec:** §2.6  
**API:** `PUT /api/v1/me/photo`, `DELETE /api/v1/me/photo` — Employee+

### Steps

1. `PUT` multipart part `file`: JPEG, PNG, or WebP only.
2. Decode with ImageIO; reject unreadable or other types → `400` `VALIDATION`.
3. Crop/resize to **256×256 square** (Thumbnailator). Upload to Garage (`PRIVATE` or public per media rules in dependencies). Persist `media` + account photo pointer.
4. Return `{ photoUrl }`.
5. `DELETE` removes photo; `204`. Customer → `403`.

### Tests

1. Non JPEG/PNG/WebP → `400` `VALIDATION`.
2. Customer PUT/DELETE → `403`.
3. DELETE returns `204` and subsequent `GET /me` has `photoUrl` null.

---

## Sub-feature F — Sessions list and revoke

**Spec:** §2.7  
**API:** `GET /api/v1/me/sessions`, `DELETE /api/v1/me/sessions/{sessionId}`

### List steps

1. Return every **active** session for the account.
2. Fields: `deviceType`, `browserName`, `browserVersion`, `operatingSystem`, `userAgentLabel`, `ipAddress`, `startedAt`, `lastSeenAt`, `current`, `acceptLanguage`, `timeZone`.
3. Never return the raw session secret.
4. Update `lastSeenAt` (and language/timezone if sent) on authenticated calls (Conventions).

### Revoke steps

1. Target must belong to the same account.
2. Unknown → `404`.
3. Attempt to revoke the **current** session → `409` `CURRENT_SESSION`. Current session ends only via logout ([plan-auth.md](plan-auth.md)).
4. Revocation immediately invalidates that session (`204`).

### Tests

1. List never includes the raw secret; `current` is true only for the caller session.
2. Revoke current → `409` `CURRENT_SESSION`.
3. Revoke another session → `204` then that cookie is `401`.
4. Foreign `sessionId` → `404`.

---

## Role matrix (this plan)

| Action | Customer | Employee+ |
| --- | --- | --- |
| Names | Yes | Yes |
| Email | Yes (`/me/email`) | No |
| Password | Yes | Yes |
| Photo | No | Yes |
| Sessions | Yes | Yes |

---

## Done when

- Optimistic `version` is enforced on name and email writes.
- Email change rules in §2.5 are all covered including Guest `PREORDER` collision.
- Session payloads match §2.7 with no extra tracking data.
- JUnit / Testcontainers coverage for each sub-feature above passes (no Playwright).
