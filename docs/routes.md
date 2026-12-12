# REST API routes

Anticipated contract for the Spring Boot API (`java-spring-catalog`).
Paths, bodies, and error codes may change during development; behaviour must stay
aligned with [FUNCTIONAL_SPECIFICATION.md](FUNCTIONAL_SPECIFICATION.md) and
Flyway migrations in `src/main/resources/db/migration/`.

The Vue SPA is the only client. Browser routes such as `/catalog` or `/orders/:token`
are **not** API paths. Emails contain SPA URLs built from `APP_PUBLIC_BASE_URL`.

---

## How to read an endpoint

Every route uses the same blocks, in this order:

| Block              | What it is                                                                |
| ------------------ | ------------------------------------------------------------------------- |
| Heading            | HTTP **method** + full path                                               |
| Summary table      | Auth, content type, cookies                                               |
| Notes              | Behaviour that is not the payload                                         |
| **Query**          | URL query parameters (omitted if none)                                    |
| **Request body**   | JSON or multipart **sent by the client**. `None` means an empty body      |
| **Response `NNN`** | Success **HTTP status** and **JSON returned**. `Empty body` means no JSON |
| **Errors**         | Extra failure codes. `401` / `403` from the auth label are always implied |

Error JSON is always:

```json
{
  "error": {
    "code": "STOCK_INSUFFICIENT",
    "message": "Human-readable English message for the UI.",
    "details": {}
  }
}
```

---

## Conventions

| Topic           | Rule                                                                                                                                                  |
| --------------- | ----------------------------------------------------------------------------------------------------------------------------------------------------- |
| Base            | `/api/v1`                                                                                                                                             |
| JSON            | UTF-8, `application/json` unless noted. Unknown fields → `400` `VALIDATION`.                                                                          |
| IDs             | UUID v7 strings. Path tokens are secrets, never emails or order references.                                                                           |
| Money           | JSON numbers are **euros** with at most two decimals. `3.49` = €3.49, `349` = €349. Catalog query params use the same unit (`priceMin=10` → €10.00). Stored as `numeric(12, 2)`. |
| Time            | ISO-8601 timestamps with offset.                                                                                                                      |
| Auth cookie     | HTTP-only `SESSION_COOKIE_NAME` (default `catalog_session`). SameSite `SESSION_COOKIE_SAME_SITE` (default `Lax`; `None` requires Secure). No Bearer JWT. |
| CSRF            | Mutating requests (`POST`/`PATCH`/`PUT`/`DELETE`) must send header `X-Catalog-Request: 1`. Missing → `400` `CSRF`. `CORS_ALLOWED_ORIGINS` must be explicit SPA origins; `*` is ignored because the session cookie uses credentials. |
| Session extras  | Capture `Accept-Language` and optional `X-Time-Zone` (IANA) on login and later authenticated calls.                                                   |
| Pagination      | Query `page` (1-based, default `1`). Page size is **fixed per resource**. If `page` is past the last page, return the last valid page (catalog §6.5). |
| Optimistic lock | Resources with `version` require that integer on writes. Mismatch → `409` `VERSION_CONFLICT`.                                                         |
| Shopper stock   | Storefront JSON includes `stockQuantity` **only** when exact stock is 0–5. Omit at 6+. Staff APIs always send exact `stockQuantity`.                  |
| Public media    | `imageUrl` = `{S3_PUBLIC_BASE_URL}/{object_key}` for `PUBLIC` media.                                                                                  |
| Mail            | Persist `outbound_emails` (plaintext body) then follow [dependencies.md](dependencies.md). SMTP sends HTML + plaintext. Failure does not roll back the business action. |

### Auth labels

| Label | Meaning |
| --- | --- |
| Public | No cookie required. |
| Optional | Cookie used if present. |
| Session | Valid, non-revoked session required. |
| Customer | Role `CUSTOMER`. |
| Employee+ | `EMPLOYEE`, `MANAGER`, or `ADMIN`. |
| Manager+ | `MANAGER` or `ADMIN`. |
| Admin | `ADMIN` only. |
| Guest token | Path token for unpaid Guest `PREORDER`. |
| Access token | Path token for paid-order follow-up. |

Wrong or missing session → `401` `UNAUTHENTICATED`. Wrong role → `403` `FORBIDDEN` (do not leak private existence, §21).

### HTTP status meaning

| HTTP | Meaning |
| --- | --- |
| `200` | Success with a JSON body |
| `201` | Created; JSON body of the new resource |
| `204` | Success with **empty** body |
| `400` | Malformed JSON, missing CSRF header (`CSRF`), invalid types |
| `401` | Missing / expired / revoked session, or bad password where noted |
| `403` | Authenticated but not allowed |
| `404` | Unknown id, hidden storefront product, expired/unknown token |
| `409` | Conflict (unique email/SKU, one `PREORDER`, stale `version`, …) |
| `422` | Well-formed request, business rule failed |

### Shared JSON

**Address** (country always `FR`, not selectable):

```json
{
  "fullName": "Ada Lovelace",
  "line1": "1 Rue de la Paix",
  "line2": null,
  "city": "Paris",
  "postalCode": "75002",
  "country": "FR"
}
```

**Page** wrapper:

```json
{
  "page": 1,
  "pageCount": 3,
  "totalItems": 50,
  "items": []
}
```

**CartAdjustment**:

```json
{
  "productId": "018f…",
  "type": "REMOVED_HIDDEN",
  "requestedQuantity": 4,
  "resultingQuantity": 0
}
```

`type`: `REMOVED_HIDDEN` | `REMOVED_UNAVAILABLE` | `CAPPED`.

**ProductSummary** (storefront cards):

```json
{
  "id": "018f…",
  "name": "Organic Oat Drink 1 L",
  "brand": "North Field",
  "priceTtc": 3.49,
  "primaryImageUrl": "http://localhost:3902/…",
  "stockQuantity": 3
}
```

Omit `stockQuantity` when stock ≥ 6.

**Me** (see `GET /me`):

```json
{
  "id": "018f…",
  "email": "ada@example.com",
  "firstName": "Ada",
  "lastName": "Lovelace",
  "role": "CUSTOMER",
  "photoUrl": null,
  "createdAt": "2026-01-15T10:00:00Z",
  "version": 0
}
```

### Schema note (carts)

Flyway `V2__carts_staff.sql` allows a server cart for Customer and Employee+.

---

## Index

All paths are relative to `/api/v1`.

| Method | Path | Auth |
| --- | --- | --- |
| `POST` | `/auth/register` | Public |
| `POST` | `/auth/login` | Public |
| `POST` | `/auth/logout` | Session |
| `POST` | `/auth/password-resets` | Public |
| `POST` | `/auth/password-resets/confirm` | Public |
| `GET` | `/auth/invitations/{token}` | Public |
| `POST` | `/auth/invitations/{token}/accept` | Public |
| `GET` | `/me` | Session |
| `PATCH` | `/me` | Session |
| `PATCH` | `/me/email` | Customer |
| `PATCH` | `/me/password` | Session |
| `PUT` | `/me/photo` | Employee+ |
| `DELETE` | `/me/photo` | Employee+ |
| `GET` | `/me/sessions` | Session |
| `DELETE` | `/me/sessions/{sessionId}` | Session |
| `GET` | `/home` | Optional |
| `GET` | `/categories` | Optional |
| `GET` | `/catalog/products` | Optional |
| `GET` | `/catalog/products/{productId}` | Optional |
| `POST` | `/cart/validate` | Public |
| `GET` | `/cart` | Session |
| `POST` | `/cart/lines` | Session |
| `PATCH` | `/cart/lines/{productId}` | Session |
| `DELETE` | `/cart/lines/{productId}` | Session |
| `POST` | `/cart/merge` | Session |
| `GET` | `/account/overview` | Customer |
| `GET` | `/account/addresses` | Customer |
| `POST` | `/account/addresses` | Customer |
| `PATCH` | `/account/addresses/{addressId}` | Customer |
| `DELETE` | `/account/addresses/{addressId}` | Customer |
| `POST` | `/account/addresses/{addressId}/default` | Customer |
| `POST` | `/checkout/preview` | Optional |
| `POST` | `/checkout/preorders` | Optional |
| `GET` | `/account/orders` | Customer |
| `GET` | `/account/orders/{orderId}` | Customer |
| `POST` | `/account/orders/{orderId}/pay` | Customer |
| `POST` | `/account/orders/{orderId}/cancel` | Customer |
| `GET` | `/preorders/unpaid/{token}` | Guest token |
| `POST` | `/preorders/unpaid/{token}/pay` | Guest token |
| `POST` | `/preorders/unpaid/{token}/cancel` | Guest token |
| `GET` | `/orders/access/{token}` | Access token |
| `GET` | `/staff/products` | Employee+ |
| `POST` | `/staff/products` | Employee+ |
| `GET` | `/staff/products/{productId}` | Employee+ |
| `PATCH` | `/staff/products/{productId}` | Employee+ |
| `POST` | `/staff/products/{productId}/publish` | Employee+ |
| `POST` | `/staff/products/{productId}/unpublish` | Employee+ |
| `POST` | `/staff/products/{productId}/images` | Employee+ |
| `PUT` | `/staff/products/{productId}/images/order` | Employee+ |
| `DELETE` | `/staff/products/{productId}/images/{imageId}` | Employee+ |
| `PUT` | `/staff/products/{productId}/suppliers/{supplierId}` | Manager+ |
| `DELETE` | `/staff/products/{productId}/suppliers/{supplierId}` | Manager+ |
| `GET` | `/staff/stock/movements` | Employee+ |
| `GET` | `/staff/restocks` | Employee+ |
| `POST` | `/staff/restocks` | Employee+ |
| `GET` | `/staff/restocks/{restockId}` | Employee+ |
| `PATCH` | `/staff/restocks/{restockId}` | Employee+ |
| `DELETE` | `/staff/restocks/{restockId}` | Employee+ |
| `POST` | `/staff/restocks/{restockId}/send` | Employee+ |
| `POST` | `/staff/restocks/{restockId}/decision` | Employee+ |
| `GET` | `/staff/suppliers` | Employee+ |
| `POST` | `/staff/suppliers` | Manager+ |
| `GET` | `/staff/suppliers/{supplierId}` | Employee+ |
| `PATCH` | `/staff/suppliers/{supplierId}` | Manager+ |
| `GET` | `/staff/categories` | Employee+ |
| `POST` | `/staff/categories` | Manager+ |
| `PATCH` | `/staff/categories/{categoryId}` | Manager+ |
| `DELETE` | `/staff/categories/{categoryId}` | Manager+ |
| `GET` | `/staff/homepage` | Manager+ |
| `PATCH` | `/staff/homepage` | Manager+ |
| `POST` | `/staff/homepage/carousel` | Manager+ |
| `PATCH` | `/staff/homepage/carousel/{itemId}` | Manager+ |
| `DELETE` | `/staff/homepage/carousel/{itemId}` | Manager+ |
| `PUT` | `/staff/homepage/carousel/order` | Manager+ |
| `PUT` | `/staff/homepage/selections` | Manager+ |
| `GET` | `/staff/orders` | Employee+ |
| `GET` | `/staff/orders/{orderId}` | Employee+ |
| `POST` | `/staff/orders/{orderId}/start-preparation` | Employee+ |
| `POST` | `/staff/orders/{orderId}/dispatch` | Employee+ |
| `POST` | `/staff/orders/{orderId}/mark-delivered` | Employee+ |
| `POST` | `/staff/orders/{orderId}/cancel` | Employee+ |
| `POST` | `/staff/preorders/{orderId}/cancel` | Admin |
| `GET` | `/staff/logs` | Manager+ |
| `GET` | `/staff/invitations` | Manager+ |
| `POST` | `/staff/invitations` | Manager+ |
| `POST` | `/staff/invitations/{invitationId}/resend` | Manager+ |
| `GET` | `/staff/accounts` | Admin |
| `PATCH` | `/staff/accounts/{accountId}/role` | Admin |
| `GET` | `/staff/vat-rates` | Employee+ |
| `POST` | `/staff/vat-rates` | Admin |
| `PATCH` | `/staff/vat-rates/{vatRateId}` | Admin |
| `POST` | `/staff/vat-rates/{vatRateId}/activate` | Admin |
| `POST` | `/staff/vat-rates/{vatRateId}/deactivate` | Admin |
| `DELETE` | `/staff/vat-rates/{vatRateId}` | Admin |

---

## Auth

### `POST /api/v1/auth/register`

| | |
| --- | --- |
| Auth | Public |
| Content-Type | `application/json` |
| Set-Cookie | `catalog_session` |

Creates a Customer. If that email has an unpaid Guest `PREORDER`, transfer it in the same transaction (§12.8). Do not attach paid Guest orders. `guestCart` is optional and is merged after creation.

#### Request body

```json
{
  "email": "ada@example.com",
  "password": "string",
  "passwordConfirmation": "string",
  "firstName": "Ada",
  "lastName": "Lovelace",
  "guestCart": [{ "productId": "018f…", "quantity": 1 }]
}
```

#### Response `201 Created`

```json
{
  "me": { "id": "018f…", "email": "ada@example.com", "firstName": "Ada", "lastName": "Lovelace", "role": "CUSTOMER", "photoUrl": null, "createdAt": "2026-11-10T10:00:00Z", "version": 0 },
  "cart": { "itemCount": 1, "version": 1, "lines": [], "adjustments": [] },
  "adjustments": [],
  "transferredPreorderId": null
}
```

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Password mismatch or field lengths |
| `409` | `EMAIL_TAKEN` | Email already belongs to an account |

---

### `POST /api/v1/auth/login`

| | |
| --- | --- |
| Auth | Public |
| Content-Type | `application/json` |
| Set-Cookie | `catalog_session` |

One login for Customer and staff. Optional `guestCart` merges for Customer **and** Employee+. Capture UA, IP, `Accept-Language`, `X-Time-Zone`. After success the SPA sends Customer to catalog (or saved destination) and Employee+ to staff stock.

#### Request body

```json
{
  "email": "ada@example.com",
  "password": "string",
  "guestCart": [{ "productId": "018f…", "quantity": 1 }]
}
```

#### Response `200 OK`

```json
{
  "me": { "id": "018f…", "role": "CUSTOMER" },
  "cart": { "itemCount": 2, "version": 1, "lines": [], "adjustments": [] },
  "adjustments": []
}
```

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `401` | `INVALID_CREDENTIALS` | Same message whether the email exists or not |

---

### `POST /api/v1/auth/logout`

| | |
| --- | --- |
| Auth | Session |
| Content-Type | none |
| Cookie | Clears `catalog_session` |

Invalidates the **current** session only.

#### Request body

None.

#### Response `204 No Content`

Empty body.

#### Errors

None beyond `401`.

---

### `POST /api/v1/auth/password-resets`

| | |
| --- | --- |
| Auth | Public |
| Content-Type | `application/json` |

Unknown addresses and successful delivery return `204` without revealing whether the email exists. If delivery fails for a known account, return `503 EMAIL_DELIVERY_FAILED` and roll back invalidation and creation of reset tokens. This failure response may reveal whether an account exists. Guest has no password.

#### Request body

```json
{
  "email": "ada@example.com"
}
```

#### Response `204 No Content`

Empty body (even when the email is unknown).

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Missing/invalid email format |
| `429` | `RATE_LIMITED` | More than five requests from the same IP in 15 minutes. `details.retryAfterSeconds` |
| `503` | `EMAIL_DELIVERY_FAILED` | Reset email could not be sent; token changes are rolled back |

---

### `POST /api/v1/auth/password-resets/confirm`

| | |
| --- | --- |
| Auth | Public |
| Content-Type | `application/json` |

#### Request body

```json
{
  "token": "secret",
  "password": "string",
  "passwordConfirmation": "string"
}
```

#### Response `204 No Content`

Empty body.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Password mismatch |
| `404` | `NOT_FOUND` | Unknown, expired, or already used token |

---

### `GET /api/v1/auth/invitations/{token}`

| | |
| --- | --- |
| Auth | Public |
| Content-Type | none |

Email is returned so the accept form can show it. Expired after 7 days.

#### Request body

None.

#### Response `200 OK`

```json
{
  "email": "staff@example.com",
  "role": "EMPLOYEE"
}
```

`role` is `EMPLOYEE` or `MANAGER`.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Unknown, accepted, superseded, or expired |

---

### `POST /api/v1/auth/invitations/{token}/accept`

| | |
| --- | --- |
| Auth | Public |
| Content-Type | `application/json` or `multipart/form-data` |
| Set-Cookie | `catalog_session` |

Optional `photo` file (JPEG/PNG/WebP). Server resizes to 256×256.

#### Request body (JSON)

```json
{
  "password": "string",
  "passwordConfirmation": "string",
  "firstName": "Alex",
  "lastName": "Employee"
}
```

Multipart: same fields plus file part `photo`.

#### Response `201 Created`

```json
{
  "me": { "id": "018f…", "email": "staff@example.com", "role": "EMPLOYEE", "photoUrl": null, "version": 0 }
}
```

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Fields / image type |
| `404` | `NOT_FOUND` | Bad token |
| `409` | `EMAIL_TAKEN` | Email became an account since the invite |

---

## Current account

### `GET /api/v1/me`

| | |
| --- | --- |
| Auth | Session |
| Content-Type | none |

`photoUrl` is used by Employee+ only.

#### Request body

None.

#### Response `200 OK`

```json
{
  "id": "018f…",
  "email": "ada@example.com",
  "firstName": "Ada",
  "lastName": "Lovelace",
  "role": "CUSTOMER",
  "photoUrl": null,
  "createdAt": "2026-01-15T10:00:00Z",
  "version": 0
}
```

#### Errors

None beyond `401`.

---

### `PATCH /api/v1/me`

| | |
| --- | --- |
| Auth | Session |
| Content-Type | `application/json` |

Staff email is not changed here.

#### Request body

```json
{
  "firstName": "Ada",
  "lastName": "Lovelace",
  "version": 0
}
```

#### Response `200 OK`

Same JSON as `GET /me`.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Lengths |
| `409` | `VERSION_CONFLICT` | Stale `version` |

---

### `PATCH /api/v1/me/email`

| | |
| --- | --- |
| Auth | Customer |
| Content-Type | `application/json` |

The new email becomes the login identifier immediately. Order snapshots stay unchanged.

#### Request body

```json
{
  "email": "new@example.com",
  "currentPassword": "string",
  "version": 0
}
```

#### Response `200 OK`

Same JSON as `GET /me` with the new email.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `401` | `INVALID_CREDENTIALS` | Wrong current password |
| `409` | `EMAIL_TAKEN` | Email belongs to an account |
| `409` | `GUEST_PREORDER_EMAIL` | Unpaid Guest `PREORDER` already uses this email |
| `409` | `VERSION_CONFLICT` | Stale `version` |

---

### `PATCH /api/v1/me/password`

| | |
| --- | --- |
| Auth | Session |
| Content-Type | `application/json` |

#### Request body

```json
{
  "currentPassword": "string",
  "password": "string",
  "passwordConfirmation": "string"
}
```

#### Response `204 No Content`

Empty body.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Password mismatch |
| `401` | `INVALID_CREDENTIALS` | Wrong current password |

---

### `PUT /api/v1/me/photo`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | `multipart/form-data` |

Part name: `file`. JPEG/PNG/WebP. Server resizes to 256×256.

#### Request body

Multipart file `file` (not JSON).

#### Response `200 OK`

```json
{
  "photoUrl": "https://…"
}
```

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Wrong type or unreadable image |

---

### `DELETE /api/v1/me/photo`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | none |

#### Request body

None.

#### Response `204 No Content`

Empty body.

#### Errors

None beyond `401` / `403`.

---

### `GET /api/v1/me/sessions`

| | |
| --- | --- |
| Auth | Session |
| Content-Type | none |

Never return the raw session secret.

#### Request body

None.

#### Response `200 OK`

```json
{
  "items": [
    {
      "id": "018f…",
      "deviceType": "desktop",
      "browserName": "Chrome",
      "browserVersion": "130",
      "operatingSystem": "Windows",
      "userAgentLabel": "Chrome on Windows",
      "ipAddress": "203.0.113.10",
      "startedAt": "2026-11-10T09:00:00Z",
      "lastSeenAt": "2026-11-10T10:00:00Z",
      "current": true,
      "acceptLanguage": "en",
      "timeZone": "Europe/Paris"
    }
  ]
}
```

#### Errors

None beyond `401`.

---

### `DELETE /api/v1/me/sessions/{sessionId}`

| | |
| --- | --- |
| Auth | Session |
| Content-Type | none |

Revokes **another** session of the same account. The current session ends only via logout.

#### Request body

None.

#### Response `204 No Content`

Empty body.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Unknown session |
| `409` | `CURRENT_SESSION` | Tried to revoke the current session |

---

## Storefront catalog

Shopper GETs return **published** products only. An Employee+ cookie does not reveal hidden products on these paths.

---

### `GET /api/v1/home`

| | |
| --- | --- |
| Auth | Optional |
| Content-Type | none |

Skip hidden/missing selection products. Out-of-stock published products remain. Empty `products` keeps the section heading in the SPA.

#### Request body

None.

#### Response `200 OK`

```json
{
  "carousel": [
    {
      "id": "018f…",
      "imageUrl": "http://localhost:3902/…",
      "href": "/catalog?category=audio",
      "kicker": "LISTEN IN",
      "title": "Headphones for long days.",
      "ctaLabel": "Shop audio"
    }
  ],
  "hero": {
    "kicker": "MADE FOR REAL LIFE",
    "title": "Useful things, chosen with care.",
    "ctaLabel": "Shop catalog",
    "ctaHref": "/catalog"
  },
  "topLevelCategories": [{ "id": "018f…", "name": "Grocery", "slug": "grocery" }],
  "selections": {
    "description": "Staff picks this week",
    "products": []
  }
}
```

Empty `hero` kicker/title use SPA fallbacks. Empty `ctaLabel` on hero or slides hides the overlay button.

`products` is an array of ProductSummary.

#### Errors

None typical.

---

### `GET /api/v1/categories`

| | |
| --- | --- |
| Auth | Optional |
| Content-Type | none |

#### Request body

None.

#### Response `200 OK`

```json
{
  "items": [
    {
      "id": "018f…",
      "name": "Grocery",
      "slug": "grocery",
      "description": "Food & drink",
      "level": 1,
      "parentId": null,
      "children": []
    }
  ]
}
```

Three levels. `children` repeats the same shape.

#### Errors

None typical.

---

### `GET /api/v1/catalog/products`

| | |
| --- | --- |
| Auth | Optional |
| Content-Type | none |

Page size **27**. Brand facets ignore the `brand` query but keep the other filters. Facets never expose exact stock.

#### Query

| Name | Required | Rule |
| --- | --- | --- |
| `q` | no | Search name, brand, `description_plain` |
| `category` | no | Category **slug**; includes descendants |
| `brand` | no | Repeatable; OR within brands |
| `availability` | no | Only `IN_STOCK` (quantity > 0) |
| `priceMin` | no | Inclusive decimal euros |
| `priceMax` | no | Inclusive decimal euros |
| `sort` | no | `NAME_ASC` (default), `NAME_DESC`, `PRICE_ASC`, `PRICE_DESC` |
| `page` | no | 1-based |

#### Request body

None.

#### Response `200 OK`

```json
{
  "page": 1,
  "pageCount": 4,
  "totalItems": 90,
  "items": [],
  "facets": {
    "brands": [{ "value": "North Field", "count": 12 }]
  }
}
```

`items` is ProductSummary[].

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Invalid sort, availability, or price range |

---

### `GET /api/v1/catalog/products/{productId}`

| | |
| --- | --- |
| Auth | Optional |
| Content-Type | none |

Hidden or unknown → the same `404`.

#### Request body

None.

#### Response `200 OK`

```json
{
  "id": "018f…",
  "name": "Organic Oat Drink 1 L",
  "brand": "North Field",
  "priceTtc": 3.49,
  "descriptionHtml": "<p>…</p>",
  "images": [{ "url": "http://localhost:3902/…", "sortOrder": 0 }],
  "categoryPath": [{ "id": "018f…", "name": "Plant-based", "slug": "plant-based", "level": 3 }],
  "stockQuantity": 3
}
```

Omit `stockQuantity` when stock ≥ 6. Send `0` when out of stock.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Unknown or not published |

---

## Cart

Guest cart is **local**. Authenticated cart is **server-side** (Customer and Employee+).

---

### `POST /api/v1/cart/validate`

| | |
| --- | --- |
| Auth | Public |
| Content-Type | `application/json` |

Hydrates Guest lines **without** persisting. Hidden products are dropped; over-stock is capped; zero-stock stays with `selectable: false` until the shopper removes it.

#### Request body

```json
{
  "lines": [{ "productId": "018f…", "quantity": 2 }]
}
```

#### Response `200 OK`

```json
{
  "lines": [
    {
      "productId": "018f…",
      "quantity": 2,
      "name": "Organic Oat Drink 1 L",
      "brand": "North Field",
      "priceTtc": 3.49,
      "imageUrl": "http://localhost:3902/…",
      "stockQuantity": 3,
      "selectable": true
    }
  ],
  "adjustments": []
}
```

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Empty/invalid lines |

---

### `GET /api/v1/cart`

| | |
| --- | --- |
| Auth | Session |
| Content-Type | none |

Revalidates and **persists** removals/caps.

#### Request body

None.

#### Response `200 OK`

```json
{
  "itemCount": 2,
  "version": 1,
  "lines": [],
  "adjustments": []
}
```

`lines` same objects as `POST /cart/validate`.

#### Errors

None beyond `401`.

---

### `POST /api/v1/cart/lines`

| | |
| --- | --- |
| Auth | Session |
| Content-Type | `application/json` |

Product-card add uses `quantity: 1`. An existing line is increased and capped at stock.

#### Request body

```json
{
  "productId": "018f…",
  "quantity": 1
}
```

#### Response `200 OK`

Same JSON as `GET /cart` (includes `adjustments` when capped).

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Unknown or hidden product |
| `422` | `OUT_OF_STOCK` | Quantity 0, cannot add |

---

### `PATCH /api/v1/cart/lines/{productId}`

| | |
| --- | --- |
| Auth | Session |
| Content-Type | `application/json` |

`quantity` must be ≥ 1.

#### Request body

```json
{
  "quantity": 2
}
```

#### Response `200 OK`

Same JSON as `GET /cart`.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Line missing |
| `422` | `STOCK_INSUFFICIENT` | Capped or refused |

---

### `DELETE /api/v1/cart/lines/{productId}`

| | |
| --- | --- |
| Auth | Session |
| Content-Type | none |

#### Request body

None.

#### Response `200 OK`

Same JSON as `GET /cart` (remaining lines).

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Line missing |

---

### `POST /api/v1/cart/merge`

| | |
| --- | --- |
| Auth | Session |
| Content-Type | `application/json` |

Same merge rules as login (§3.5). The SPA then clears the local Guest cart.

#### Request body

```json
{
  "lines": [{ "productId": "018f…", "quantity": 2 }]
}
```

#### Response `200 OK`

Same JSON as `GET /cart`.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Malformed lines |

---

## Customer addresses and dashboard

### `GET /api/v1/account/overview`

| | |
| --- | --- |
| Auth | Customer |
| Content-Type | none |

One round-trip for the dashboard (§14.1).

#### Request body

None.

#### Response `200 OK`

```json
{
  "firstName": "Ada",
  "currentOrder": {
    "id": "018f…",
    "reference": "SO-000123",
    "status": "PLACED",
    "totalTtc": 10.47
  },
  "defaultAddress": {},
  "recentOrder": {
    "id": "018f…",
    "reference": "SO-000120",
    "status": "DELIVERED",
    "totalTtc": 6.99
  }
}
```

`currentOrder` / `defaultAddress` / `recentOrder` may be `null`. `defaultAddress` is Address + `id` when present.

#### Errors

None beyond `401` / `403`.

---

### `GET /api/v1/account/addresses`

| | |
| --- | --- |
| Auth | Customer |
| Content-Type | none |

#### Request body

None.

#### Response `200 OK`

```json
{
  "items": [
    {
      "id": "018f…",
      "fullName": "Ada Lovelace",
      "line1": "1 Rue de la Paix",
      "line2": null,
      "city": "Paris",
      "postalCode": "75002",
      "country": "FR",
      "default": true,
      "version": 0
    }
  ]
}
```

#### Errors

None beyond `401` / `403`.

---

### `POST /api/v1/account/addresses`

| | |
| --- | --- |
| Auth | Customer |
| Content-Type | `application/json` |

The first address becomes default.

#### Request body

```json
{
  "fullName": "Ada Lovelace",
  "line1": "1 Rue de la Paix",
  "line2": null,
  "city": "Paris",
  "postalCode": "75002",
  "country": "FR",
  "default": true
}
```

#### Response `201 Created`

Same object as one item in `GET /account/addresses`.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Postal code, lengths, country ≠ `FR` |

---

### `PATCH /api/v1/account/addresses/{addressId}`

| | |
| --- | --- |
| Auth | Customer |
| Content-Type | `application/json` |

Does not rewrite order snapshots.

#### Request body

```json
{
  "fullName": "Ada Lovelace",
  "line1": "1 Rue de la Paix",
  "line2": null,
  "city": "Paris",
  "postalCode": "75002",
  "country": "FR",
  "version": 0
}
```

#### Response `200 OK`

Updated address object.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Unknown or other account |
| `409` | `VERSION_CONFLICT` | Stale `version` |

---

### `DELETE /api/v1/account/addresses/{addressId}`

| | |
| --- | --- |
| Auth | Customer |
| Content-Type | none |

#### Request body

None.

#### Response `204 No Content`

Empty body.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Unknown |
| `409` | `DEFAULT_ADDRESS` | Must pick another default first |
| `409` | `LAST_ADDRESS` | Cannot delete the last address |

---

### `POST /api/v1/account/addresses/{addressId}/default`

| | |
| --- | --- |
| Auth | Customer |
| Content-Type | none |

#### Request body

None.

#### Response `200 OK`

Updated address object (`default: true`).

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Unknown |

---

## Checkout and shopper orders

Preview **does not** reserve stock.

- Customer cookie → account email; `addressId` or new `address`.
- No cookie → Guest: `email` + `address` + `lines`.
- Employee+ cookie → confirm is forbidden (`canConfirm: false` on preview, `403` on create).

---

### `POST /api/v1/checkout/preview`

| | |
| --- | --- |
| Auth | Optional |
| Content-Type | `application/json` |

Customer `lines` must be selected cart lines. Guest `lines` are the local selection. Totals use **current** prices (not frozen yet).

#### Request body

```json
{
  "lines": [{ "productId": "018f…", "quantity": 1 }],
  "addressId": "018f…",
  "address": null,
  "email": null
}
```

Guest sends `email` + `address` and omits `addressId`.

#### Response `200 OK`

```json
{
  "canConfirm": true,
  "blockReason": null,
  "email": "ada@example.com",
  "deliveryServiceLabel": "Internal simulated delivery",
  "deliveryFee": 0,
  "address": {},
  "lines": [
    {
      "productId": "018f…",
      "name": "Organic Oat Drink 1 L",
      "imageUrl": "http://localhost:3902/…",
      "quantity": 1,
      "unitTtc": 3.49,
      "vatPercentage": 5.5,
      "lineHt": 3.31,
      "lineVat": 0.18,
      "lineTtc": 3.49
    }
  ],
  "totalHt": 3.31,
  "totalVat": 0.18,
  "totalTtc": 3.49,
  "adjustments": []
}
```

Staff: `"canConfirm": false, "blockReason": "STAFF_CANNOT_ORDER"`.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Missing address/email/lines |
| `422` | `STOCK_INSUFFICIENT` | Invalid lines; `details.adjustments` set; confirm stays blocked |

---

### `POST /api/v1/checkout/preorders`

| | |
| --- | --- |
| Auth | Optional |
| Content-Type | `application/json` |

Indivisible §10.3. Persists `ORDER_PREORDER` mail (Guest unpaid-access link; Customer pending-order URL). If delivery fails, return `503 EMAIL_DELIVERY_FAILED` and roll back the order, stock reservation and movements, cart removal, and any replaced Guest `PREORDER`. If email is disabled, `SKIPPED` does not fail the operation. Guest `unpaidToken` is returned **once** on success.

#### Request body

Same JSON as `POST /checkout/preview`.

#### Response `201 Created`

Pending order JSON (see shopper order detail) plus Guest-only:

```json
{
  "unpaidToken": "secret-only-for-guest"
}
```

Customer omits `unpaidToken`.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Bad body |
| `403` | `STAFF_CANNOT_ORDER` | Employee+ |
| `409` | `EMAIL_IS_CUSTOMER` | Guest email is a Customer (must login) |
| `409` | `EMAIL_IS_STAFF` | Guest email is Employee+ |
| `409` | `PREORDER_LIMIT` | Customer already has three unpaid `PREORDER`s. `details`: `{ "limit", "count", "expiresAt", "preorders": [{ "orderId", "reference", "createdAt", "expiresAt" }] }` |
| `422` | `STOCK_INSUFFICIENT` / `PRODUCT_HIDDEN` | Revalidation failed |
| `429` | `RATE_LIMITED` | Guest: more than five preorders for the same email in 15 minutes |
| `503` | `EMAIL_DELIVERY_FAILED` | `ORDER_PREORDER` email could not be sent; the operation is rolled back |

Guest replacement of a previous unpaid `PREORDER` runs only if the new order can be created (§12.5).

---

### `GET /api/v1/account/orders`

| | |
| --- | --- |
| Auth | Customer |
| Content-Type | none |

Page size **20**, newest first. Hard-deleted `PREORDER`s are absent.

#### Query

| Name | Required | Rule |
| --- | --- | --- |
| `list` | yes | `CURRENT` = `PREORDER`,`PLACED`,`PREPARING`,`SHIPPED`. `PAST` = `DELIVERED`, retained `CANCELLED` |
| `page` | no | 1-based |

#### Request body

None.

#### Response `200 OK`

```json
{
  "page": 1,
  "pageCount": 1,
  "totalItems": 2,
  "items": [
    {
      "id": "018f…",
      "reference": "SO-000123",
      "createdAt": "2026-11-10T10:00:00Z",
      "status": "PLACED",
      "totalTtc": 10.47,
      "itemCount": 3
    }
  ]
}
```

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Missing/invalid `list` |

---

### `GET /api/v1/account/orders/{orderId}`

| | |
| --- | --- |
| Auth | Customer (own order only) |
| Content-Type | none |

Other people’s orders → `404`, not `403`.

#### Request body

None.

#### Response `200 OK`

```json
{
  "id": "018f…",
  "reference": "SO-000123",
  "status": "PREORDER",
  "shopperEmail": "ada@example.com",
  "expiresAt": "2026-11-11T10:00:00Z",
  "reservationSecondsLeft": 80000,
  "lines": [],
  "totalHt": 3.31,
  "totalVat": 0.18,
  "totalTtc": 3.49,
  "deliveryFee": 0,
  "deliveryServiceLabel": "Internal simulated delivery",
  "address": {},
  "delivery": null,
  "orderTimeline": [{ "status": "PREORDER", "at": "2026-11-10T10:00:00Z" }],
  "cancellationMotive": null,
  "actions": ["PAY", "CANCEL_PREORDER"]
}
```

`actions` values: `PAY`, `CANCEL_PREORDER`, `CANCEL_PLACED`. `lines` match preview line objects (frozen). After pay, `delivery` is `{ "status", "reference", "timeline": [{ "status", "at" }] }` with one entry per delivery status (`PENDING`, `PREPARING`, `IN_TRANSIT`, `DELIVERED`, `CANCELLED`).

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Unknown or not owned |

---

### `POST /api/v1/account/orders/{orderId}/pay`

| | |
| --- | --- |
| Auth | Customer (own `PREORDER`) |
| Content-Type | none |

Simulated pay succeeds when §12.3 checks pass. Creates delivery `PENDING`, writes history, sends `PLACED` email with a new access token (not returned here).

#### Request body

None.

#### Response `200 OK`

Same JSON as `GET /account/orders/{orderId}` with `status: "PLACED"`.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Unknown / not owned |
| `409` | `CANCEL_NOT_ALLOWED` | Not a `PREORDER` |
| `422` | `EXPIRED` | Expiry ran: stock released, order deleted, pay refused |
| `422` | `PRODUCT_HIDDEN` | Reservation kept, pay refused |

---

### `POST /api/v1/account/orders/{orderId}/cancel`

| | |
| --- | --- |
| Auth | Customer (own order) |
| Content-Type | none |

No motive. `PREORDER` → hard-delete + restore cart. `PLACED` → retain `CANCELLED` + email. Later statuses forbidden.

#### Request body

None.

#### Response `200 OK` (`PREORDER`)

```json
{
  "deleted": true,
  "cart": { "itemCount": 1, "version": 2, "lines": [], "adjustments": [] }
}
```

#### Response `200 OK` (`PLACED`)

Same JSON as `GET /account/orders/{orderId}` with `status: "CANCELLED"`.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Unknown / not owned |
| `409` | `CANCEL_NOT_ALLOWED` | After `PLACED` / wrong state |

---

### `GET /api/v1/preorders/unpaid/{token}`

| | |
| --- | --- |
| Auth | Guest unpaid token |
| Content-Type | none |

#### Request body

None.

#### Response `200 OK`

Same pending-order JSON as customer `PREORDER` detail (no account fields).

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Paid, expired, or unknown |

---

### `POST /api/v1/preorders/unpaid/{token}/pay`

| | |
| --- | --- |
| Auth | Guest unpaid token |
| Content-Type | none |

After success, the unpaid token must **not** open paid detail (`404` on GET unpaid). The JSON includes `accessToken` once so the SPA can open `/orders/{accessToken}`. The `ORDER_PLACED` email uses that same SPA path (`APP_PUBLIC_BASE_URL/orders/{accessToken}`), not the API path `/api/v1/orders/access/{token}`.

#### Request body

None.

#### Response `200 OK`

Paid shopper order JSON (`status: "PLACED"`, `accessToken` plaintext once). Do not put `unpaidToken` on this payload.

#### Errors

Same as customer pay (`404`, `409`, `422` `EXPIRED` / `PRODUCT_HIDDEN`).

---

### `POST /api/v1/preorders/unpaid/{token}/cancel`

| | |
| --- | --- |
| Auth | Guest unpaid token |
| Content-Type | none |

API returns lines for the SPA to merge into the local Guest cart.

#### Request body

None.

#### Response `200 OK`

```json
{
  "deleted": true,
  "restoredLines": [{ "productId": "018f…", "quantity": 1 }]
}
```

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Unknown / already gone |

---

### `GET /api/v1/orders/access/{token}`

| | |
| --- | --- |
| Auth | Paid access token |
| Content-Type | none |

Unpaid tokens are invalid here. No cancel action on this resource.

#### Request body

None.

#### Response `200 OK`

Same shopper order-detail JSON as `GET /account/orders/{orderId}`, including `cancellationMotive` when present. `"actions": []`.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Unknown, unpaid token, or revoked |

---

## Staff products and stock

### `GET /api/v1/staff/products`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | none |

Page size **50**. `LOW` stock = exact quantity 1–5 (spec does not name the threshold; matches “Only N left”).

#### Query

| Name | Required | Rule |
| --- | --- | --- |
| `q` | no | SKU, name, or brand |
| `category` | no | Id or slug |
| `published` | no | `true` or `false` |
| `stock` | no | `OUT` or `LOW` |
| `supplier` | no | `NONE`, `ANY`, or supplier UUID |
| `page` | no | 1-based |

#### Request body

None.

#### Response `200 OK`

```json
{
  "page": 1,
  "pageCount": 2,
  "totalItems": 60,
  "items": [
    {
      "id": "018f…",
      "sku": "OAT-1L",
      "name": "Organic Oat Drink 1 L",
      "brand": "North Field",
      "categoryPath": "Grocery › Drinks › Plant-based",
      "primaryImageUrl": "http://localhost:3902/…",
      "stockQuantity": 12,
      "published": true,
      "priceTtc": 3.49,
      "vatPercentage": 5.5,
      "supplierCount": 1,
      "updatedAt": "2026-11-10T10:00:00Z"
    }
  ]
}
```

Staff always receive exact `stockQuantity`.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Invalid query enum |

---

### `POST /api/v1/staff/products`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | `application/json` |

Starts **hidden**, stock **0**. SKU trimmed, `^[A-Za-z0-9._-]{1,64}$`, unique case-insensitive. Category must be level 3. VAT must be active. Server strips TipTap HTML to `description_plain` (1–1000).

#### Request body

```json
{
  "sku": "OAT-1L",
  "name": "Organic Oat Drink 1 L",
  "brand": "North Field",
  "priceTtc": 3.49,
  "vatRateId": "018f…",
  "categoryId": "018f…",
  "descriptionHtml": "<p>…</p>"
}
```

#### Response `201 Created`

Staff product detail JSON (see GET by id).

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | SKU pattern, empty plain description, inactive VAT, not a leaf category |
| `409` | `SKU_TAKEN` | Duplicate SKU |

---

### `GET /api/v1/staff/products/{productId}`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | none |

Includes hidden products.

#### Request body

None.

#### Response `200 OK`

```json
{
  "id": "018f…",
  "sku": "OAT-1L",
  "name": "Organic Oat Drink 1 L",
  "brand": "North Field",
  "priceTtc": 3.49,
  "vatRateId": "018f…",
  "categoryId": "018f…",
  "descriptionHtml": "<p>…</p>",
  "published": false,
  "publishedAt": null,
  "stockQuantity": 0,
  "images": [],
  "suppliers": [{ "id": "018f…", "name": "North Field Co" }],
  "version": 0,
  "createdAt": "2026-11-10T10:00:00Z",
  "updatedAt": "2026-11-10T10:00:00Z"
}
```

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Unknown id |

---

### `PATCH /api/v1/staff/products/{productId}`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | `application/json` |

Do not send `sku` (immutable). Catalog edits never rewrite order snapshots.

#### Request body

```json
{
  "name": "Organic Oat Drink 1 L",
  "brand": "North Field",
  "priceTtc": 3.49,
  "vatRateId": "018f…",
  "categoryId": "018f…",
  "descriptionHtml": "<p>…</p>",
  "version": 3
}
```

All listed fields optional except `version`.

#### Response `200 OK`

Same JSON as `GET /staff/products/{productId}`.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Field rules, missing `version`, or non-integer `version` |
| `404` | `NOT_FOUND` | Unknown |
| `409` | `SKU_IMMUTABLE` | SKU included |
| `409` | `VERSION_CONFLICT` | Stale `version` |

---

### `POST /api/v1/staff/products/{productId}/publish`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | `application/json` |

Needs ≥1 image and a valid leaf category. Stock may be 0.

#### Request body

```json
{
  "version": 3
}
```

#### Response `200 OK`

Same JSON as GET product (`published: true`).

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `409` | `PUBLISH_REQUIREMENTS` | Missing image or leaf category |
| `409` | `VERSION_CONFLICT` | Stale `version` |

---

### `POST /api/v1/staff/products/{productId}/unpublish`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | `application/json` |

Always allowed. Existing `PREORDER` payment fails until republished.

#### Request body

```json
{
  "version": 4
}
```

#### Response `200 OK`

Same JSON as GET product (`published: false`).

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `409` | `VERSION_CONFLICT` | Stale `version` |

---

### `POST /api/v1/staff/products/{productId}/images`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | `multipart/form-data` |

Max **3** images. JPEG/PNG/WebP, fit 1080×1080, keep aspect ratio. First image (`sortOrder` 0) is primary.

#### Request body

Multipart part `file`.

#### Response `201 Created`

```json
{
  "id": "018f…",
  "url": "http://localhost:3902/…",
  "sortOrder": 0,
  "width": 1080,
  "height": 720
}
```

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Type / unreadable |
| `409` | `PUBLISH_REQUIREMENTS` | Already 3 images (use a dedicated `IMAGE_LIMIT` if preferred) |

---

### `PUT /api/v1/staff/products/{productId}/images/order`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | `application/json` |

`imageIds` must be a permutation of current images.

#### Request body

```json
{
  "imageIds": ["018f-a", "018f-b"]
}
```

#### Response `200 OK`

```json
{
  "images": [{ "id": "018f-a", "url": "…", "sortOrder": 0 }]
}
```

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Not a permutation |

---

### `DELETE /api/v1/staff/products/{productId}/images/{imageId}`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | none |

Publishing afterwards still needs ≥1 image.

#### Request body

None.

#### Response `204 No Content`

Empty body.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Unknown image |

---

### `PUT /api/v1/staff/products/{productId}/suppliers/{supplierId}`

| | |
| --- | --- |
| Auth | Manager+ |
| Content-Type | none |

Link product ↔ supplier. Restock history does not block this.

#### Request body

None.

#### Response `204 No Content`

Empty body.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Unknown product or supplier |

---

### `DELETE /api/v1/staff/products/{productId}/suppliers/{supplierId}`

| | |
| --- | --- |
| Auth | Manager+ |
| Content-Type | none |

A product with no supplier cannot be added to a restock.

#### Request body

None.

#### Response `204 No Content`

Empty body.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Link missing |

---

### `GET /api/v1/staff/stock/movements`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | none |

Page size **50**, newest first. Immutable: no write routes. `saleOrderReference` remains after a hard-deleted `PREORDER`.

#### Query

| Name | Required | Rule |
| --- | --- | --- |
| `productId` | no | UUID |
| `reason` | no | `SALE_RESERVED` \| `PREORDER_RELEASED` \| `SALE_CANCELLED_RELEASE` \| `RESTOCK_ACCEPTED` |
| `from` | no | Inclusive date |
| `to` | no | Inclusive date |
| `page` | no | 1-based |

#### Request body

None.

#### Response `200 OK`

```json
{
  "page": 1,
  "pageCount": 1,
  "totalItems": 3,
  "items": [
    {
      "id": "018f…",
      "productId": "018f…",
      "productName": "Organic Oat Drink 1 L",
      "sku": "OAT-1L",
      "delta": -2,
      "resultingQuantity": 10,
      "reason": "SALE_RESERVED",
      "saleOrderReference": "SO-000123",
      "restockReference": null,
      "actorAccountId": null,
      "createdAt": "2026-11-10T10:00:00Z"
    }
  ]
}
```

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Invalid `reason` or dates |

---

## Restocks

Employee+ on all restock routes. Line comments: Manager+ may set; Employee+ may read.

---

### `GET /api/v1/staff/restocks`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | none |

Page size **50**, newest first.

#### Query

| Name | Required | Rule |
| --- | --- | --- |
| `status` | no | `DRAFT` \| `SENT` \| `ACCEPTED` \| `REFUSED` \| `PARTIALLY_ACCEPTED` |
| `q` | no | Reference or supplier name |
| `page` | no | 1-based |

#### Request body

None.

#### Response `200 OK`

```json
{
  "page": 1,
  "pageCount": 1,
  "totalItems": 1,
  "items": [
    {
      "id": "018f…",
      "reference": "RS-000010",
      "supplierName": "North Field Co",
      "status": "DRAFT",
      "lineCount": 2,
      "createdAt": "2026-11-10T10:00:00Z"
    }
  ]
}
```

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Invalid status |

---

### `POST /api/v1/staff/restocks`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | `application/json` |

Creates a shared `DRAFT` with no lines.

#### Request body

```json
{
  "supplierId": "018f…"
}
```

#### Response `201 Created`

Restock detail JSON (`status: "DRAFT"`, `lines: []`).

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Unknown supplier |

---

### `GET /api/v1/staff/restocks/{restockId}`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | none |

#### Request body

None.

#### Response `200 OK`

```json
{
  "id": "018f…",
  "reference": "RS-000010",
  "status": "DRAFT",
  "supplierId": "018f…",
  "supplierName": "North Field Co",
  "createdBy": "018f…",
  "sentBy": null,
  "decidedBy": null,
  "sentAt": null,
  "decidedAt": null,
  "version": 0,
  "lines": [
    {
      "productId": "018f…",
      "sku": "OAT-1L",
      "name": "Organic Oat Drink 1 L",
      "orderedQuantity": 24,
      "acceptedQuantity": null,
      "comment": null,
      "sortOrder": 0
    }
  ]
}
```

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Unknown |

---

### `PATCH /api/v1/staff/restocks/{restockId}`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | `application/json` |

`DRAFT` only. Products must be linked to the supplier; unique per restock. `comment` only honoured for Manager+.

#### Request body

```json
{
  "version": 0,
  "lines": [
    {
      "productId": "018f…",
      "orderedQuantity": 24,
      "comment": null
    }
  ]
}
```

#### Response `200 OK`

Same JSON as GET restock.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Quantity < 1, product not linked |
| `409` | `CANCEL_NOT_ALLOWED` | Not a `DRAFT` (use a `NOT_DRAFT` code if preferred) |
| `409` | `VERSION_CONFLICT` | Stale `version` |

---

### `DELETE /api/v1/staff/restocks/{restockId}`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | none |

`DRAFT` only. No stock change.

#### Request body

None.

#### Response `204 No Content`

Empty body.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `409` | `CANCEL_NOT_ALLOWED` | Not a `DRAFT` |

---

### `POST /api/v1/staff/restocks/{restockId}/send`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | none |

`DRAFT` with ≥1 line → `SENT`. Freezes snapshots. No stock change. Cannot return to `DRAFT`.

#### Request body

None.

#### Response `200 OK`

Same JSON as GET restock (`status: "SENT"`).

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `409` | `CANCEL_NOT_ALLOWED` | Not `DRAFT` or no lines |

---

### `POST /api/v1/staff/restocks/{restockId}/decision`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | `application/json` |

`SENT` only, once. Each `acceptedQuantity` is 0…ordered (default = ordered). Result: `ACCEPTED` / `REFUSED` / `PARTIALLY_ACCEPTED`. Stock increases by accepted > 0; one `RESTOCK_ACCEPTED` movement per such line.

#### Request body

```json
{
  "version": 1,
  "accepted": [{ "productId": "018f…", "acceptedQuantity": 20 }]
}
```

#### Response `200 OK`

Same JSON as GET restock with terminal status and `acceptedQuantity` filled.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Quantity out of range |
| `409` | `CANCEL_NOT_ALLOWED` | Not `SENT` or already decided |
| `409` | `VERSION_CONFLICT` | Stale `version` |

---

## Suppliers and categories

### `GET /api/v1/staff/suppliers`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | none |

Page size **50**. No hard delete, no active flag.

#### Query

| Name | Required | Rule |
| --- | --- | --- |
| `q` | no | Name search |
| `page` | no | 1-based |

#### Request body

None.

#### Response `200 OK`

```json
{
  "page": 1,
  "pageCount": 1,
  "totalItems": 1,
  "items": [{ "id": "018f…", "name": "North Field Co", "updatedAt": "2026-11-10T10:00:00Z" }]
}
```

#### Errors

None beyond `401` / `403`.

---

### `POST /api/v1/staff/suppliers`

| | |
| --- | --- |
| Auth | Manager+ |
| Content-Type | `application/json` |

#### Request body

```json
{
  "name": "North Field Co",
  "description": "Plant-based drinks, 1–2000 chars."
}
```

#### Response `201 Created`

```json
{
  "id": "018f…",
  "name": "North Field Co",
  "description": "…",
  "version": 0
}
```

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Lengths |
| `409` | `EMAIL_TAKEN` | Duplicate name — use `NAME_TAKEN` if preferred |

---

### `GET /api/v1/staff/suppliers/{supplierId}`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | none |

#### Request body

None.

#### Response `200 OK`

```json
{
  "id": "018f…",
  "name": "North Field Co",
  "description": "…",
  "version": 0,
  "products": [{ "id": "018f…", "sku": "OAT-1L", "name": "Organic Oat Drink 1 L" }]
}
```

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Unknown |

---

### `PATCH /api/v1/staff/suppliers/{supplierId}`

| | |
| --- | --- |
| Auth | Manager+ |
| Content-Type | `application/json` |

#### Request body

```json
{
  "name": "North Field Co",
  "description": "…",
  "version": 0
}
```

#### Response `200 OK`

Same JSON as GET supplier (without requiring `products`).

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `409` | `EMAIL_TAKEN` | Duplicate name |
| `409` | `VERSION_CONFLICT` | Stale `version` |

---

### `GET /api/v1/staff/categories`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | none |

Same tree as public GET, plus edit fields (`description` 0–32) and `productCount`
(assigned catalog products on that node; parents are `0` because products attach
only to level-3 leaves).

#### Request body

None.

#### Response `200 OK`

Same shape as `GET /categories`, with `version` and `productCount` on each node.

```json
{
  "items": [
    {
      "id": "018f…",
      "name": "Grocery",
      "slug": "grocery",
      "description": "Food & drink",
      "level": 1,
      "parentId": null,
      "version": 0,
      "productCount": 0,
      "children": [
        {
          "id": "018f…",
          "name": "Pantry",
          "slug": "pantry",
          "description": "",
          "level": 2,
          "parentId": "018f…",
          "version": 0,
          "productCount": 0,
          "children": [
            {
              "id": "018f…",
              "name": "Staples",
              "slug": "staples",
              "description": "",
              "level": 3,
              "parentId": "018f…",
              "version": 0,
              "productCount": 18,
              "children": []
            }
          ]
        }
      ]
    }
  ]
}
```

#### Errors

None beyond `401` / `403`.

---

### `POST /api/v1/staff/categories`

| | |
| --- | --- |
| Auth | Manager+ |
| Content-Type | `application/json` |

`parentId` null → level 1. Slug generated (`^[a-z0-9-]{1,80}$`). Name unique among siblings. Cannot nest under level 3.

#### Request body

```json
{
  "parentId": null,
  "name": "Grocery",
  "description": ""
}
```

#### Response `201 Created`

```json
{
  "id": "018f…",
  "parentId": null,
  "name": "Grocery",
  "slug": "grocery",
  "description": "",
  "level": 1,
  "version": 0
}
```

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Nesting / lengths |
| `409` | `EMAIL_TAKEN` | Sibling name clash |

---

### `PATCH /api/v1/staff/categories/{categoryId}`

| | |
| --- | --- |
| Auth | Manager+ |
| Content-Type | `application/json` |

Rename / description only in this version.

#### Request body

```json
{
  "name": "Grocery",
  "description": "Food & drink",
  "version": 0
}
```

#### Response `200 OK`

Updated category object.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `409` | `VERSION_CONFLICT` | Stale `version` |
| `409` | `EMAIL_TAKEN` | Sibling name clash |

---

### `DELETE /api/v1/staff/categories/{categoryId}`

| | |
| --- | --- |
| Auth | Manager+ |
| Content-Type | none |

#### Request body

None.

#### Response `204 No Content`

Empty body.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `409` | `VAT_IN_USE` | Has children or products — use `CATEGORY_IN_USE` if preferred |

Employee+ assigns a category only via product `PATCH` (existing leaf).

---

## Homepage (Manager+)

### `GET /api/v1/staff/homepage`

| | |
| --- | --- |
| Auth | Manager+ |
| Content-Type | none |

#### Request body

None.

#### Response `200 OK`

```json
{
  "version": 2,
  "selectionsDescription": "Staff picks this week",
  "hero": {
    "kicker": "MADE FOR REAL LIFE",
    "title": "Useful things, chosen with care.",
    "ctaLabel": "Shop catalog",
    "ctaHref": "/catalog"
  },
  "carousel": [
    {
      "id": "018f…",
      "sortOrder": 0,
      "imageUrl": "http://localhost:3902/…",
      "href": "/catalog?category=audio",
      "kicker": "LISTEN IN",
      "title": "Headphones for long days.",
      "ctaLabel": "Shop audio"
    }
  ],
  "selections": [
    { "productId": "018f…", "sortOrder": 0, "displayable": true }
  ],
  "warnings": ["Selection product 018f… is hidden"]
}
```

#### Errors

None beyond `401` / `403`.

---

### `PATCH /api/v1/staff/homepage`

| | |
| --- | --- |
| Auth | Manager+ |
| Content-Type | `application/json` |

#### Request body

```json
{
  "version": 2,
  "selectionsDescription": "Staff picks this week",
  "hero": {
    "kicker": "MADE FOR REAL LIFE",
    "title": "Useful things, chosen with care.",
    "ctaLabel": "Shop catalog",
    "ctaHref": "/catalog"
  }
}
```

`hero` is optional; omitted fields are left unchanged. `hero.ctaHref` uses the same validation as carousel `href`. Empty `ctaHref` stores `/catalog`.

#### Response `200 OK`

Same JSON as GET homepage.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Description > 64, or hero kicker/title/label too long, or bad `ctaHref` |
| `409` | `VERSION_CONFLICT` | Stale `version` |

---

### `POST /api/v1/staff/homepage/carousel`

| | |
| --- | --- |
| Auth | Manager+ |
| Content-Type | `multipart/form-data` |

Max 8 items. `href`: root-relative, starts with `/`, no scheme, no `//`, not `/catalog/:slug` (use `/catalog?category=`). Image fit 1080×1080.

#### Request body

Multipart part `file`. Query or form fields: `href` (required), optional `kicker` (≤40), `title` (≤80), `ctaLabel` (≤32).

#### Response `201 Created`

One carousel item object (`id`, `sortOrder`, `imageUrl`, `href`, `kicker`, `title`, `ctaLabel`).

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Bad `href` or image |
| `409` | `IMAGE_LIMIT` | Already 8 items |

---

### `PATCH /api/v1/staff/homepage/carousel/{itemId}`

| | |
| --- | --- |
| Auth | Manager+ |
| Content-Type | `application/json` |

Edit link and overlay copy. Null fields are left unchanged.

#### Request body

```json
{
  "href": "/catalog?category=audio",
  "kicker": "LISTEN IN",
  "title": "Headphones for long days.",
  "ctaLabel": "Shop audio"
}
```

#### Response `200 OK`

Updated carousel item.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Bad `href` or overlay text too long |
| `404` | `NOT_FOUND` | Unknown item |

---

### `DELETE /api/v1/staff/homepage/carousel/{itemId}`

| | |
| --- | --- |
| Auth | Manager+ |
| Content-Type | none |

Re-packs `sortOrder` 0…n.

#### Request body

None.

#### Response `204 No Content`

Empty body.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Unknown item |

---

### `PUT /api/v1/staff/homepage/carousel/order`

| | |
| --- | --- |
| Auth | Manager+ |
| Content-Type | `application/json` |

#### Request body

```json
{
  "itemIds": ["018f-a", "018f-b"]
}
```

#### Response `200 OK`

Homepage JSON or `{ "carousel": [ … ] }`.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Not a permutation |

---

### `PUT /api/v1/staff/homepage/selections`

| | |
| --- | --- |
| Auth | Manager+ |
| Content-Type | `application/json` |

Array order is display order. Max 8. Hidden products may be stored; storefront skips them.

#### Request body

```json
{
  "version": 2,
  "productIds": ["018f-a", "018f-b"]
}
```

#### Response `200 OK`

Same JSON as GET homepage.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | More than 8, unknown product |
| `409` | `VERSION_CONFLICT` | Stale `version` |

---

## Staff sale orders

SPA confirms in the UI; these POSTs are the commit. No status skipping.

---

### `GET /api/v1/staff/orders`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | none |

Page size **50**, newest first.

#### Query

| Name | Required | Rule |
| --- | --- | --- |
| `q` | no | Order reference or shopper email |
| `status` | no | Sale-order status |
| `deliveryStatus` | no | Delivery status |
| `createdFrom` | no | Inclusive date |
| `createdTo` | no | Inclusive date |
| `page` | no | 1-based |

#### Request body

None.

#### Response `200 OK`

```json
{
  "page": 1,
  "pageCount": 1,
  "totalItems": 1,
  "items": [
    {
      "id": "018f…",
      "reference": "SO-000123",
      "shopperEmail": "ada@example.com",
      "createdAt": "2026-11-10T10:00:00Z",
      "status": "PLACED",
      "deliveryStatus": "PENDING",
      "itemCount": 3,
      "totalTtc": 10.47
    }
  ]
}
```

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Invalid filters |

---

### `GET /api/v1/staff/orders/{orderId}`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | none |

Money, lines, email, and address are read-only. Employee/Manager may **view** `PREORDER` but cannot pay/cancel/edit it. Admin gets a cancel-preorder action.

#### Request body

None.

#### Response `200 OK`

Shopper order-detail JSON plus staff fields:

```json
{
  "actions": ["START_PREPARATION"],
  "actors": {
    "preparingBy": null,
    "dispatchedBy": null,
    "deliveredBy": null
  }
}
```

`actions`: `START_PREPARATION`, `DISPATCH`, `MARK_DELIVERED`, `CANCEL_PLACED`, `CANCEL_PREORDER`.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Unknown |

---

### `POST /api/v1/staff/orders/{orderId}/start-preparation`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | none |

`PLACED` → `PREPARING` and delivery `PREPARING`. Records actor/time. Sends `PREPARING` email.

#### Request body

None.

#### Response `200 OK`

Staff order detail JSON.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `409` | `CANCEL_NOT_ALLOWED` | Wrong status |

---

### `POST /api/v1/staff/orders/{orderId}/dispatch`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | none |

`PREPARING` → `SHIPPED` and delivery `IN_TRANSIT`. Sends `SHIPPED` email.

#### Request body

None.

#### Response `200 OK`

Staff order detail JSON.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `409` | `CANCEL_NOT_ALLOWED` | Wrong status |

---

### `POST /api/v1/staff/orders/{orderId}/mark-delivered`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | none |

`SHIPPED` / delivery `IN_TRANSIT` → both `DELIVERED`. Sends `DELIVERED` email.

#### Request body

None.

#### Response `200 OK`

Staff order detail JSON.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `409` | `CANCEL_NOT_ALLOWED` | Wrong status |

---

### `POST /api/v1/staff/orders/{orderId}/cancel`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | `application/json` |

`**PLACED` only.** Retain `CANCELLED`, restore stock, `SALE_CANCELLED_RELEASE`, delivery `CANCELLED`, cancellation email with motive.

#### Request body

```json
{
  "motive": "Customer requested cancellation"
}
```

`motive`: 1–280 characters, required.

#### Response `200 OK`

Staff order detail JSON (`status: "CANCELLED"`).

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Missing motive |
| `409` | `CANCEL_NOT_ALLOWED` | After PREPARING started, or not `PLACED` |

---

### `POST /api/v1/staff/preorders/{orderId}/cancel`

| | |
| --- | --- |
| Auth | Admin |
| Content-Type | `application/json` |

Motive is required for confirmation and is **not stored** after hard delete (§12.7). Same stock/cart/email behaviour as expiry (no cart restore, no email).

#### Request body

```json
{
  "motive": "Admin cancellation note"
}
```

#### Response `200 OK`

```json
{
  "deleted": true
}
```

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Missing motive |
| `409` | `CANCEL_NOT_ALLOWED` | Not a `PREORDER` |

---

## Invitations, roles, VAT

### `GET /api/v1/staff/logs`

| | |
| --- | --- |
| Auth | Manager+ |
| Content-Type | none |

Append-only application log. Page size **50**, newest first. AUDIT rows omit
`stackTrace`. ERROR rows include `stackTrace` (truncated at 8000 characters).
Query string is stripped from `httpPath`. No write routes.

#### Query

| Name | Required | Rule |
| --- | --- | --- |
| `kind` | no | `AUDIT` \| `ERROR` |
| `action` | no | Application log action name (`VAT_CREATED`, `LOGIN`, `HTTP_UNHANDLED`, …) |
| `resourceType` | no | Exact resource type (`PRODUCT`, `ORDER`, `ACCOUNT`, …) |
| `from` | no | Inclusive date |
| `to` | no | Inclusive date |
| `q` | no | Actor email contains (case-insensitive) |
| `page` | no | 1-based |

#### Request body

None.

#### Response `200 OK`

```json
{
  "page": 1,
  "pageCount": 1,
  "totalItems": 2,
  "items": [
    {
      "id": "018f…",
      "createdAt": "2026-12-13T00:00:00Z",
      "kind": "AUDIT",
      "actorKind": "ACCOUNT",
      "actorAccountId": "018f…",
      "actorEmail": "manager@localhost.com",
      "action": "VAT_CREATED",
      "resourceType": "VAT_RATE",
      "resourceId": "018f…",
      "summary": "Created VAT rate Reduced.",
      "httpMethod": null,
      "httpPath": null,
      "httpStatus": null,
      "errorCode": null
    }
  ]
}
```

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Unknown `kind` or `action` |

---

### `GET /api/v1/staff/invitations`

| | |
| --- | --- |
| Auth | Manager+ |
| Content-Type | none |

#### Request body

None.

#### Response `200 OK`

```json
{
  "items": [
    {
      "id": "018f…",
      "email": "new@example.com",
      "role": "EMPLOYEE",
      "status": "PENDING",
      "expiresAt": "2026-11-17T10:00:00Z",
      "invitedBy": "018f…"
    }
  ]
}
```

#### Errors

None beyond `401` / `403`.

---

### `POST /api/v1/staff/invitations`

| | |
| --- | --- |
| Auth | Manager+ |
| Content-Type | `application/json` |

Only Admin may set `role: "MANAGER"`. Guest-order-only email is allowed. On email-delivery failure, return `503 EMAIL_DELIVERY_FAILED` and roll back invitation creation. Email disabled as `SKIPPED` does not fail the operation.

#### Request body

```json
{
  "email": "new@example.com",
  "role": "EMPLOYEE"
}
```

#### Response `201 Created`

Invitation object (same as list item).

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `403` | `FORBIDDEN` | Manager inviting a Manager |
| `409` | `EMAIL_TAKEN` | Email belongs to an account |
| `409` | `PENDING_INVITATION` | One pending invite already exists for that email |
| `503` | `EMAIL_DELIVERY_FAILED` | Invitation email could not be sent; creation is rolled back |

---

### `POST /api/v1/staff/invitations/{invitationId}/resend`

| | |
| --- | --- |
| Auth | Manager+ |
| Content-Type | none |

New token; previous link becomes `SUPERSEDED` on success. If email delivery fails, return `503 EMAIL_DELIVERY_FAILED` and roll back the new invitation and superseding change, leaving the previous invitation pending. Email disabled as `SKIPPED` does not fail the operation. `PENDING` only.

#### Request body

None.

#### Response `200 OK`

Updated invitation object.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `409` | `CANCEL_NOT_ALLOWED` | Not `PENDING` |
| `503` | `EMAIL_DELIVERY_FAILED` | Invitation email could not be sent; the previous invitation remains pending |

---

### `GET /api/v1/staff/accounts`

| | |
| --- | --- |
| Auth | Admin |
| Content-Type | none |

Staff accounts only (`EMPLOYEE`, `MANAGER`, `ADMIN`).

#### Query

| Name | Required | Rule |
| --- | --- | --- |
| `q` | no | Email / name |

#### Request body

None.

#### Response `200 OK`

```json
{
  "items": [
    {
      "id": "018f…",
      "email": "alex@example.com",
      "firstName": "Alex",
      "lastName": "Employee",
      "role": "EMPLOYEE",
      "version": 0
    }
  ]
}
```

#### Errors

None beyond `401` / `403`.

---

### `PATCH /api/v1/staff/accounts/{accountId}/role`

| | |
| --- | --- |
| Auth | Admin |
| Content-Type | `application/json` |

Cannot change own role, promote to Admin, or convert Customer ↔ staff. Demotion is immediate.

#### Request body

```json
{
  "role": "MANAGER",
  "version": 0
}
```

`role`: `EMPLOYEE` or `MANAGER` only.

#### Response `200 OK`

Updated account object.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `403` | `FORBIDDEN` | Own account, or illegal transition |
| `409` | `VERSION_CONFLICT` | Stale `version` |

---

### `GET /api/v1/staff/vat-rates`

| | |
| --- | --- |
| Auth | Employee+ |
| Content-Type | none |

Needed on the product form.

#### Request body

None.

#### Response `200 OK`

```json
{
  "items": [
    {
      "id": "018f…",
      "name": "Reduced 5.5%",
      "percentage": 5.5,
      "active": true,
      "inUse": true,
      "version": 0
    }
  ]
}
```

#### Errors

None beyond `401` / `403`.

---

### `POST /api/v1/staff/vat-rates`

| | |
| --- | --- |
| Auth | Admin |
| Content-Type | `application/json` |

Starts active.

#### Request body

```json
{
  "name": "Standard 20%",
  "percentage": 20.0
}
```

`name` 1–40, unique. `percentage` 0–100, 2 decimals.

#### Response `201 Created`

VAT object.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `400` | `VALIDATION` | Range / length |
| `409` | `EMAIL_TAKEN` | Duplicate name |

---

### `PATCH /api/v1/staff/vat-rates/{vatRateId}`

| | |
| --- | --- |
| Auth | Admin |
| Content-Type | `application/json` |

Rename only. Percentage change is forbidden when used by a product or snapshot.

#### Request body

```json
{
  "name": "Reduced 5.5%",
  "version": 0
}
```

#### Response `200 OK`

VAT object.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `409` | `VAT_IN_USE` | Percentage included while in use |
| `409` | `VERSION_CONFLICT` | Stale `version` |

---

### `POST /api/v1/staff/vat-rates/{vatRateId}/activate`

| | |
| --- | --- |
| Auth | Admin |
| Content-Type | none |

#### Request body

None.

#### Response `200 OK`

VAT object (`active: true`).

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Unknown |

---

### `POST /api/v1/staff/vat-rates/{vatRateId}/deactivate`

| | |
| --- | --- |
| Auth | Admin |
| Content-Type | none |

Deactivated rates cannot be newly assigned; existing products may keep them.

#### Request body

None.

#### Response `200 OK`

VAT object (`active: false`).

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `404` | `NOT_FOUND` | Unknown |

---

### `DELETE /api/v1/staff/vat-rates/{vatRateId}`

| | |
| --- | --- |
| Auth | Admin |
| Content-Type | none |

#### Request body

None.

#### Response `204 No Content`

Empty body.

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `409` | `VAT_IN_USE` | Product or snapshot still references it |

---

## Internal

### `GET /api/v1/internal/demo-reset`

| | |
| --- | --- |
| Auth | Bearer `CRON_SECRET` (`Authorization: Bearer <secret>`). Not a shopper session. |
| Content-Type | none |

Vercel Cron invokes this path weekly (`vercel.json`, Sunday 00:00 UTC). GET so the platform does not need `X-Catalog-Request`. Truncates application tables, keeps Flyway history, recreates Admin, reloads the demo seed, and deletes leftover S3 objects from the previous dataset. See [demo seed](demo-seed.md).

#### Request body

None.

#### Response `200 OK`

```json
{
  "status": "RESET"
}
```

#### Errors

| HTTP | Code | When |
| --- | --- | --- |
| `401` | `UNAUTHENTICATED` | Missing, blank, or non-matching `CRON_SECRET` |
| `404` | `NOT_FOUND` | Valid secret but `APP_SEED_DEMO` is not `true` |
| `500` | `INTERNAL` | `APP_SEED_PASSWORD` is missing or shorter than 8 characters |

---

## Error code list

| Code | Typical HTTP |
| --- | --- |
| `VALIDATION` | 400 |
| `UNAUTHENTICATED` | 401 |
| `INVALID_CREDENTIALS` | 401 |
| `FORBIDDEN` | 403 |
| `STAFF_CANNOT_ORDER` | 403 |
| `NOT_FOUND` | 404 |
| `VERSION_CONFLICT` | 409 |
| `EMAIL_TAKEN` | 409 |
| `EMAIL_IS_CUSTOMER` | 409 |
| `EMAIL_IS_STAFF` | 409 |
| `GUEST_PREORDER_EMAIL` | 409 |
| `PENDING_INVITATION` | 409 |
| `SKU_TAKEN` | 409 |
| `SKU_IMMUTABLE` | 409 |
| `PREORDER_EXISTS` | 409 |
| `PREORDER_LIMIT` | 409 |
| `PUBLISH_REQUIREMENTS` | 409 |
| `VAT_IN_USE` | 409 |
| `DEFAULT_ADDRESS` | 409 |
| `LAST_ADDRESS` | 409 |
| `CURRENT_SESSION` | 409 |
| `CANCEL_NOT_ALLOWED` | 409 |
| `IMAGE_LIMIT` | 409 |
| `STOCK_INSUFFICIENT` | 422 |
| `OUT_OF_STOCK` | 422 |
| `PRODUCT_HIDDEN` | 422 |
| `EXPIRED` | 422 |
| `RATE_LIMITED` | 429 |
| `INTERNAL` | 500 |

---

## Out of scope for this API

No lookup by email or email+reference. No `/track/:token`. No reorder. No public Guest paid-order page except the access token. No Admin-creation route. No hard-delete of products or suppliers. No customer-disable route. No Stripe webhooks. No SMTP-status HTTP API (`outbound_emails` is persistence for operators unless a later staff screen is added).
