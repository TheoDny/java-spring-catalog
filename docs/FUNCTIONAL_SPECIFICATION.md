# Product catalog and order management — functional specification

## Document purpose

This document defines **what** the application must do and the business rules it must enforce.
It does not prescribe architecture, APIs, storage, libraries, visual style, or any other technical implementation choice.

The application is an online-store and staff-workspace demonstration.
Payments, deliveries, supplier decisions, invitations, password resets, and emails use internal simulated behavior.
The application is not intended for production commerce.

The user interface language is **English**.

Related implementation documents: [REST API routes](routes.md), [Flyway migrations](../src/main/resources/db/migration/), [git workflow](git-workflow.md).

---

## 1. Purpose and scope

### 1.1 Product purpose

The application provides one coherent environment in which:

- visitors and customers discover products, manage a cart, place sale orders, and follow delivery;
- staff publish products to the storefront, manage exact stock, replenish products from suppliers, and process customer orders;
- managers maintain suppliers, categories, product-to-supplier relationships, and storefront selections;
- administrators maintain VAT rates, staff roles, and all manager capabilities.

### 1.2 Application areas

| Area | Audience | Default landing page |
| --- | --- | --- |
| Public storefront | Guest, Customer | Home |
| Customer account | Customer | Account dashboard |
| Staff workspace | Employee, Manager, Admin | Stock list |

Employee, Manager, and Admin accounts may browse the public storefront and may use a cart. They cannot confirm a `PREORDER`, create a sale order, or pay for one.

### 1.3 Functional reference boundary

The storefront takes functional inspiration from the following kinds of pages on Official Vegan Shop:

- a merchant home page with product and category discovery;
- a category-based, searchable, filterable, and paginated catalog;
- a cart and checkout journey;
- a customer account dashboard;
- order history and order detail pages.

The application does not reproduce the reference store's branding, content, commercial data, or complete feature set.

### 1.4 In scope

- Merchant home page
- Product catalog, category navigation, search, filters, sorting, and pagination
- Product detail
- Guest and Customer carts
- Customer registration and authentication
- Customer account, addresses, sessions, and orders
- Guest checkout for unpaid `PREORDER` payment and cancellation
- Payment
- Sale-order preparation and cancellation
- Simulated delivery workflow shown on Customer order detail
- Product, image, category, VAT, supplier, stock, and restock management
- Product publication and removal from the storefront
- Stock movement history
- Staff invitations and permitted role changes
- Simulated transactional emails (HTML with a plaintext alternative)

### 1.5 Out of scope

- Real payment, saved payment methods, refunds, invoicing, or tax filing
- Real shipment carriers, carrier APIs, shipping labels, maps, or geolocation
- Delivery fees, multiple delivery methods, and collection points
- Discounts, promotions, coupons, gift cards, and loyalty programs
- Product reviews and ratings
- Favorites or wishlists
- Newsletter subscriptions
- Social login
- Product variants, bundles, and subscriptions
- Multiple currencies or countries
- Separate billing addresses
- Supplier logins or a supplier-facing portal
- Customer service tickets, returns, and exchanges
- Reordering from order history
- Looking up an order with only an email address, or with email plus order reference
- A Guest tracking UI that differs from Customer order detail
- Carrier tracking codes or carrier tracking URLs
- Changing a staff account email after invitation acceptance
- Hard deletion of products or suppliers
- Disabling Customer accounts
- Creating Admin accounts in the application
- Changing any account's role to Admin
- Technical or visual design decisions

---

## 2. Actors, accounts, and permissions

### 2.1 Roles

An account has exactly one role.

| Role | Creation method |
| --- | --- |
| **Guest** | Not logged in; this is not an account |
| **Customer** | Public registration |
| **Employee** | Invitation by Manager or Admin |
| **Manager** | Invitation by Admin |
| **Admin** | Seeded outside the application |

**Employee+** means Employee, Manager, or Admin.
**Manager+** means Manager or Admin.

### 2.2 Authentication

- All accounts use email and password.
- Email is unique across all accounts.
- Staff email is immutable after invitation acceptance.
- Customer email may change only through the authenticated Account information workflow in §2.5.
- One login page serves Customer and staff accounts.
- After login, a Customer returns to the storefront or to the protected destination they originally requested.
- After login without a protected destination, a Customer lands on the catalog.
- Employee+ lands on the staff stock list.
- A logged-in user may log out from any application area.

### 2.3 Staff cannot complete a shopper order

Employee+:

- may add published products to a cart and may open that cart;
- cannot confirm a `PREORDER`, create a sale order, or pay for one;
- sees `Confirm and create PREORDER` disabled, with a helper that a staff account cannot create a Customer order;
- cannot cancel a sale order as shopper;
- must use a separate Customer account with a different email to complete the shopper journey.

There is no dual-role account.

### 2.4 Role administration

- Admin may change another staff account from Employee to Manager or Manager to Employee.
- Admin cannot change their own role.
- Admin cannot promote any account to Admin.
- Admin cannot change a Customer into a staff member or a staff member into a Customer.
- A demotion from Manager to Employee takes effect immediately.
- If a demoted user has a Manager-only page open, their next action is refused and they are redirected to an allowed staff page.

### 2.5 Customer profile

A Customer may:

- change first name and last name;
- change their email after providing the current password;
- change password after providing the current password;
- manage delivery addresses;
- list active sessions and revoke any session except the current one;
- view current and past orders;
- open order detail for follow-up.

A Customer has no profile photo and no phone number.

Customer email change:

- the new email must be unique across all accounts;
- the current password is required;
- the change applies immediately and becomes the new login identifier;
- the change is refused when an unpaid Guest `PREORDER` already uses the new email;
- existing sale orders keep their shopper-email snapshots;
- existing Guest orders using the new email remain Guest orders and are not attached to the Customer.

### 2.6 Staff profile

Employee+ may:

- view their email and role;
- change first name and last name;
- change an optional profile photo;
- change password after providing the current password;
- list active sessions and revoke any session except the current one.

Profile photos:

- accept JPEG, PNG, or WebP only;
- are cropped and resized to a 256 × 256 square;
- may be replaced or removed.

### 2.7 Sessions

Each active session entry shows all reliably available identification data:

- device type;
- browser name and version;
- operating system;
- a coarse user-agent label;
- IP address;
- start date and time;
- last-seen date and time;
- whether it is the current session;
- client language when supplied (`Accept-Language` or equivalent);
- IANA timezone when the client supplied it.

Sessions never capture precise location, geolocation, fingerprinting data,
phone numbers, or the raw session secret.

A user may revoke another session. Revocation immediately invalidates that session.
The current session is ended only through Log out.

### 2.8 Customer registration

Public registration requires:

- email;
- password and password confirmation;
- first name;
- last name.

Registration creates a Customer account.
It does not attach Guest orders that have already reached `PLACED` or a later status.
An unpaid Guest `PREORDER` may transfer under §12.8.

### 2.9 Staff invitations

An invitation contains an email and target role.

- Manager and Admin may invite an Employee.
- Only Admin may invite a Manager.
- The invitee sets password, first name, last name, and an optional profile photo.
- The invitation expires after 7 days.
- A pending invitation may be resent.
- Resending creates a new link and immediately invalidates the previous link.
- An invitation is refused when its email already belongs to any account.
- Only one pending invitation may exist for the same email.
- If invitation email delivery fails, creation or resending is rolled back; a failed resend leaves the previous invitation pending.

An email used only by Guest sale orders is still eligible for a staff invitation.
After acceptance, that person is Employee+ and cannot complete a shopper order.
Any unpaid Guest `PREORDER` using that email remains a Guest order and ends only through Admin cancellation or 24-hour expiry.
Paid Guest orders are not opened again in the storefront. Only staff retain them.

### 2.10 Forgotten password

- Customer and staff may request a password-reset link.
- The simulated message does not reveal whether an email belongs to an account.
- The link expires after 5 minutes.
- A link may be used once.
- Requesting a new link invalidates the previous one.
- If reset-email delivery fails, the request returns an error and rolls back both invalidation of previous links and creation of the new link. This failure response may reveal whether an account exists.
- Guest has no password to reset.

---

## 3. Main functional objects

### 3.1 Product

A product has:

- SKU, required and unique;
- name, required and not necessarily unique;
- brand, required free text;
- current TTC price in EUR, required and greater than 0;
- VAT rate, required and selected from active rates;
- description, required rich text edited with TipTap;
- exactly one level-3 category, required;
- zero to three images;
- storefront visibility;
- creation date and last-update date;
- first-publication date when applicable.

Images:

- accept JPEG, PNG, or WebP only;
- are shrunk to fit within 1080 × 1080;
- preserve their aspect ratio;
- have a staff-defined display order;
- use the first image as the primary catalog image.

Publication rules:

- a new product is hidden by default;
- publishing requires at least one image and a valid leaf category;
- stock may be zero when a product is published;
- unpublishing is always allowed;
- hidden products remain visible in staff stock, supplier, and restock screens;
- Guest and Customer see only published products;
- price, VAT, description, category, or image changes never rewrite order snapshots.

Employee+ may create and fully edit products.
SKU is a staff-entered identifier: surrounding whitespace is trimmed, the
remaining value must be 1–64 characters using ASCII letters, digits, hyphens,
underscores, or periods, and comparison is case-insensitive for uniqueness.
SKU is immutable after product creation.

The product description:

- is required;
- is edited in a TipTap rich-text editor (`@tiptap/vue-3` with StarterKit);
- is stored as HTML produced by that editor;
- allows paragraphs, headings, bold, italic, bullet lists, ordered lists, and
  links;
- does not allow images, embeds, tables, or custom HTML outside the schema;
- has a plain-text length of 1–1000 characters after tags are stripped;
- is rendered as HTML on product detail and as plain text in search.

### 3.2 Category

- Categories form exactly three levels: level 1 → level 2 → level 3.
- Every node has a required name that is unique among siblings.
- Every node has an optional Manager+-editable description of 0–32 characters.
- A product may be assigned only to a level-3 leaf.
- Selecting a parent category in the catalog includes products from all descendants.
- Manager+ may create and rename categories.
- Example descriptions include Electronics: `Audio, power & accessories`,
  Audio: empty, and Coffee & tea: `Which team are you?`.
- A category cannot be deleted while it has children or products.
- Employee+ may assign an existing leaf category to a product.

### 3.3 VAT rate

- A VAT rate has a unique name, percentage, and active state.
- Admin may create, rename, activate, and deactivate VAT rates.
- Products may be newly assigned only to active rates.
- Existing products may retain a deactivated rate until staff choose another.
- A rate used by a product or sale-order snapshot cannot be deleted.
- A rate used by a product or sale-order snapshot cannot have its percentage changed.

### 3.4 Supplier

- A supplier has a required unique name and a required description of 1–2000 characters.
- Manager+ may create and edit suppliers.
- A supplier detail lists all linked products.
- Manager+ may link or unlink products.
- An unlink is allowed when restock history exists.
- Restock snapshots retain the supplier name and product information needed for history.
- Suppliers have no active flag and cannot be hard-deleted.
- A product with no linked supplier cannot be added to a restock.

### 3.5 Shopper cart

A cart line contains only:

- product;
- positive integer quantity.

No price is stored on a cart line.

- Guest cart is local to the current device.
- Customer has one server-side cart.
- Employee+ has one server-side cart and may add to it and view it.
- Quantity cannot exceed current unreserved stock.
- A hidden product cannot be newly added.

When a Customer logs in, the local Guest cart merges into the Customer cart:

1. Lines for the same product are combined.
2. Combined quantity is capped at current available stock.
3. Hidden and unavailable products are removed.
4. The shopper is informed of every adjustment.
5. The local Guest cart is cleared after a successful merge.

### 3.6 Sale order

A sale order is a shopper purchase and is distinct from a restock order.

It contains:

- human-readable order reference;
- secret unpaid-`PREORDER` token for Guest Pay/cancel only;
- shopper type at creation;
- optional Customer association;
- shopper email stored on the order;
- status and status history;
- creation and transition timestamps;
- immutable line snapshots;
- HT, VAT, and TTC totals;
- delivery-address snapshot;
- optional cancellation motive;
- one linked delivery record after payment.

Each line snapshot contains:

- product identifier for internal traceability;
- product SKU;
- product name and brand at confirmation;
- primary image reference when available;
- quantity;
- unit TTC;
- VAT percentage;
- unit HT;
- line HT, VAT, and TTC totals.

The human-readable reference is for display and communication.
It is never accepted as the sole authorization key.

### 3.7 Delivery

A Delivery is the simulated fulfilment record linked one-to-one with a paid sale order.

It contains:

- delivery reference;
- linked sale-order reference;
- delivery status and event history;
- delivery-address snapshot copied from the sale order;
- created, preparation, dispatch, delivery, and cancellation timestamps when applicable;
- staff actors responsible for preparation, dispatch, and delivery confirmation;
- cancellation motive copied from the sale order when applicable.

There is one delivery service in this version:

- visible label `Internal simulated delivery`;
- no delivery fee;
- no real carrier;
- no customer-selectable delivery method.

### 3.8 Restock order

A restock order is an inbound supplier order.
It is separate from sale orders and deliveries.
Accepted restock quantities are the only way stock increases.

### 3.9 Stock movement

Every stock change creates an immutable stock-movement entry containing:

- product;
- product name and SKU snapshots;
- signed quantity change;
- resulting stock quantity;
- movement reason;
- related sale-order or restock reference;
- responsible actor when a staff action caused the movement;
- timestamp.

Movement reasons are:

- `SALE_RESERVED`;
- `PREORDER_RELEASED`;
- `SALE_CANCELLED_RELEASE`;
- `RESTOCK_ACCEPTED`.

There is no manual stock correction in this version.

### 3.10 Homepage configuration

There is one homepage configuration with two Manager+-editable areas:

- **Header carousel**: at most eight ordered images, each linked to an internal
  application route that Manager+ can edit with an explicit **Edit link** control,
  plus optional overlay kicker, title, and button label;
- **Empty-carousel hero**: optional kicker, title, button label, and internal
  link shown only when the carousel has no slides;
- **Our selections**: at most eight ordered products and an optional
  description of 0–64 characters.

Carousel images accept JPEG, PNG, or WebP and are shrunk to fit within
1080 × 1080 while preserving aspect ratio. A carousel link must be a
root-relative application path beginning with `/`; schemes, protocol-relative
URLs, fragments-only values, and routes outside this application are refused.
Catalog destinations use `/catalog` plus query parameters such as
`?category=audio`. Paths of the form `/catalog/:slug` are invalid.
Our selections contains no categories, multiple named selections, title,
active state, or section display order.

The Manager Homepage preview renders the same Home page, including Add to cart.
In that preview, carousel, category, product, and Add to cart controls are
inert: they do not navigate and they do not change any cart.

---

## 4. Shared storefront navigation

Every storefront page provides access to:

- Home;
- category navigation;
- global product search;
- Customer account or login;
- shopper cart for Guest and Customer.

For Employee+:

- the storefront remains browsable;
- the cart entry is available and the cart can be consulted;
- product add-to-cart controls add items to the staff cart;
- `Confirm and create PREORDER` is disabled, with a helper that a staff account cannot create a Customer order;
- a clear route back to the staff workspace is available.

Category navigation exposes the three-level hierarchy.
Choosing a category opens the catalog with that category filter applied.
The search action opens the catalog with the entered search term.

---

## 5. Merchant home page

### 5.1 Purpose

The home page helps shoppers discover the catalog without first knowing a product name.
It is not a separate inventory: every displayed product follows normal visibility and stock rules.

### 5.2 Required functional sections

The page contains:

1. global navigation and search;
2. direct links to selected top-level categories;
3. a configured header carousel;
4. a fixed **Our selections** area with at most eight configured products;
5. a route to the complete catalog.

The specification defines the content and behavior of these sections, not their visual arrangement.

### 5.3 Our selections

- The shopper-facing section heading is always **Our selections**.
- Manager+ controls its description and ordered products.
- The description contains at most 64 characters.
- At most eight products retain their configured order.
- Hidden products are skipped without breaking the selection.
- Staff receive a warning when a configured entry is no longer displayable.
- Out-of-stock products may remain visible and show `Out of stock`.
- If no configured product is displayable, the area keeps its heading and offers a route to the complete catalog.

### 5.4 Product interactions

Home-page product entries use the same product-summary card and the same
one-item **Add to cart** action as catalog entries. There is no quantity
selector and no View-product-only substitute on Home.
Opening a product name or image leads to its product detail page.
Opening a category leads to the filtered catalog.

---

## 6. Catalog

### 6.1 Catalog entry points

The catalog may be opened:

- without filters;
- from a category link;
- from a home-page selection;
- from global search;
- from a brand filter already applied.

### 6.2 Search

Search matches product name, brand, and the plain-text form of the description.

- Every catalog entry point defaults to name A–Z, including non-empty search.
- Search considers only published products for Guest and Customer.
- No-result state explains that no product matches and offers a way to clear search and filters.

### 6.3 Filters

Available filters are:

- category;
- brand;
- availability;
- minimum TTC price;
- maximum TTC price.

Rules:

- Category selection includes all descendant categories.
- Multiple selected brands use OR within the brand filter.
- Different filter groups combine with AND.
- Availability has one choice, query value `IN_STOCK`: products whose quantity is greater than 0. There is no low-stock filter and no out-of-stock filter. Out-of-stock products stay in the catalog unless this filter is applied.
- Price boundaries are inclusive euro amounts. `10` means 10.00 € and `0.10` means 0.10 €.
- Invalid price ranges are refused.
- Brand values are derived from currently published matching products.
- Applied filters are visible and removable individually.
- `Clear all filters` removes filters but keeps the current search term.
- Changing search, category, filter, or sort returns to page 1.

Nobody receives numeric stock through filters or result counts.

### 6.4 Sorting

Available sorts are:

- name A–Z, query value `NAME_ASC`, the default on every catalog entry including search;
- name Z–A, query value `NAME_DESC`;
- price ascending, query value `PRICE_ASC`;
- price descending, query value `PRICE_DESC`.

There is no relevance sort and no newest-first sort.
Price sorting uses current TTC price.

### 6.5 Pagination

- The catalog is paginated.
- Each page contains 27 products.
- The shopper can move to previous, next, first, last, or a displayed page number.
- The current search, filters, and sort remain applied while changing page.
- If catalog changes make the current page invalid, the last valid page is shown.

### 6.6 Product summary

Each catalog or home-page product summary shows:

- primary image or a non-product placeholder;
- brand;
- product name;
- current TTC price in EUR;
- stock message when required;
- one-item add-to-cart action for Guest, Customer, and Employee+;
- route to product detail.

It does not have a quantity selector. The shopper payload includes `stockQuantity` only when the quantity is 0 through 5. The client shows `Out of stock` for 0, `Only N left` for 1 through 5, and no stock message when the field is absent.

### 6.7 Catalog stock messages

| Exact quantity | Storefront message | Buyable |
| --- | --- | --- |
| 0 | `Out of stock` | No |
| 1–5 | `Only N left` using the exact quantity | Yes, up to available quantity |
| 6 or more | No stock message | Yes, up to available quantity |

A published product with zero stock remains listed.

### 6.8 Add to cart

- A product card add action requests one item.
- Adding an existing product increases its cart quantity, capped at current stock.
- The shopper is told when the requested quantity was capped.
- A successful add updates the cart item count.
- Employee+ may add the item; confirmation of a `PREORDER` remains blocked later.

---

## 7. Product detail

The product detail page shows:

- all product images in staff-defined order;
- brand;
- product name;
- current TTC price;
- description rendered from stored TipTap HTML as formatted content, not as
  escaped plain text or a stripped excerpt;
- category path;
- stock message;
- quantity selector and add-to-cart action when buyable;
- links back to the assigned category and catalog.

The storefront must render the allowed TipTap schema faithfully:

- paragraphs;
- heading level used by StarterKit (shown as a section heading);
- bold and italic;
- ordered and unordered lists;
- links.

Catalog cards, Home cards, and search snippets use the stripped plain-text
form of the same description. They must not display raw HTML tags.

Rules:

- Exact stock is shown only from 1 through 5 as `Only N left`; quantity 0 shows
  `Out of stock`, and quantity 6 or more shows no number.
- Hidden products return a not-found storefront state to Guest and Customer.
- Employee+ may open hidden product detail only from the staff workspace, where it is clearly marked as hidden.
- When stock reaches zero while the page is open, add-to-cart validation refuses the operation and refreshes the stock message.
- There are no reviews, ratings, favorites, related products, or variants in this version.

---

## 8. Cart

### 8.1 Cart page

The cart page has:

- empty-cart state with a route to the catalog;
- one row per product;
- current product image, brand, name, TTC unit price, and stock message;
- editable quantity;
- line removal;
- line selection for checkout;
- a select-all control; unchecking it clears the current selection;
- estimated TTC total for selected lines;
- checkout action for selected lines.

Cart prices are current display values, not stored cart data.
They may change before a `PREORDER` is created.

### 8.2 Cart validation

The cart is revalidated:

- whenever the cart page opens;
- after a quantity change;
- immediately before opening checkout;
- immediately before confirming the order preview.

Revalidation checks:

- product still exists;
- product is published;
- quantity is positive;
- requested quantity does not exceed available stock.

Results:

- hidden products are removed;
- out-of-stock products remain visible long enough to explain the problem and must be removed before checkout;
- excessive quantities are capped;
- every automatic change is explained to the shopper;
- checkout is blocked until selected lines are valid.

### 8.3 Selected-line checkout

- A shopper may select some or all cart lines.
- At least one valid line must be selected.
- Selected lines proceed to preview.
- Unselected lines remain in the cart.
- Nothing is reserved merely by opening preview.

---

## 9. Delivery addresses

Every address contains:

- full name, required;
- line 1, required;
- line 2, optional;
- city, required;
- postal code, required;
- country, always `France`, displayed and not selectable.

### 9.1 Customer address book

A Customer may create, edit, delete, and choose a default address.

- At least one address is required before payment.
- The default address cannot be deleted until another default is selected.
- The final remaining address cannot be deleted.
- Editing or deleting an address never changes an existing order or delivery snapshot.

### 9.2 Guest address

A Guest enters an address during order preview.
It is stored only in the resulting order and delivery.
Guest has no address book.

---

## 10. Order preview and PREORDER creation

### 10.1 Preview

Opening preview creates no order and reserves no stock.

The preview uses the same **Items and totals** component as paid order detail
and the pending `PREORDER` page for the left column (or the stacked equivalent
on mobile). That component shows:

- product image, name, unit TTC, quantity, VAT rate, and line TTC;
- items subtotal, delivery `€0.00`, VAT included, and total TTC.

The right column (or the stacked block below Items and totals on mobile) is
preview-specific:

- delivery service: `Internal simulated delivery`;
- selected or entered delivery address;
- shopper email immediately above the confirmation action;
- a confirmation action labeled `Confirm and create PREORDER`;
- Back to cart.

Customer:

- selects an existing address or creates a new one;
- sees the current account email as read-only.

Guest:

- enters a required editable email;
- enters a delivery address.

Employee+:

- may reach this page from a staff cart;
- cannot activate `Confirm and create PREORDER`;
- sees a helper that a staff account cannot create a Customer order.

### 10.2 Guest email validation

Before creating a Guest `PREORDER`, the email is checked:

- existing Customer email: refuse and require login;
- existing Employee+ email: refuse because staff cannot order;
- no account: continue.

### 10.3 Confirmation

Immediately before confirmation, selected cart lines are revalidated.
Confirmation then performs one indivisible operation:

1. Validate shopper eligibility and one-`PREORDER` rules.
2. Validate products, publication, quantities, and available stock.
3. Snapshot product, money, VAT, email, and address data.
4. Create the `PREORDER` and, for Guest, a secret unpaid-access token.
5. Reserve stock by decrementing exact stock.
6. Record `SALE_RESERVED` movements.
7. Remove selected lines from the cart.
8. Leave unselected cart lines unchanged.
9. Send the simulated `PREORDER` email. If email delivery fails, roll back all database changes above, including replacement of a previous Guest `PREORDER`. If email is disabled, continue without treating `SKIPPED` as a failure.

If any step fails, no order, stock movement, or cart removal is retained.

### 10.4 After Guest confirmation

A simulated `PREORDER` email is sent with the unpaid-access link (`/preorders/:token`):

- the confirmation page is the pending-`PREORDER` URL;
- the browser keeps access to that URL on the current device;
- the Guest can pay or cancel from that page or from the email link;
- losing the URL before payment: the Guest can recover the `PREORDER` from the email;
- the order still expires and releases stock after 24 hours.

### 10.5 Pending PREORDER page

The pending page uses the same **Items and totals** component as order preview
and paid order detail. Values are the frozen snapshot.

The right column (or stacked mobile equivalent) is reservation-specific:

- remaining reservation time;
- frozen **Delivery address & Contact** including the order email;
- `Pay`;
- cancel that returns lines to the cart.

---

## 11. Money

- Currency is EUR only.
- Catalog and cart prices are TTC.
- Preview and order detail show HT, VAT, and TTC per line and as totals.
- Delivery fee is always zero.
- There are no discounts.
- `Pay` always succeeds when business validations pass.
- Money and VAT are frozen when the `PREORDER` is created.
- Later product or VAT changes do not alter any existing `PREORDER` or paid order.

Amounts are calculated consistently from the frozen unit TTC and VAT percentage.
Any rounding difference is resolved at line level and the displayed totals equal the sum of displayed lines.

---

## 12. Sale-order lifecycle

### 12.1 Statuses

```text
PREORDER → PLACED → PREPARING → SHIPPED → DELIVERED
```

Paid orders may also become `CANCELLED` under the permitted rules.
An unpaid `PREORDER` is hard-deleted instead of becoming `CANCELLED`.

### 12.2 Status permissions

| Action | Guest | Customer | Employee | Manager | Admin |
| --- | --- | --- | --- | --- | --- |
| Pay own `PREORDER` | Yes | Yes | No | No | No |
| Cancel own `PREORDER` | Yes | Yes | No | No | No |
| Cancel any `PREORDER` with motive | No | No | No | No | Yes |
| Cancel own `PLACED` order | No | Yes | No | No | No |
| Cancel `PLACED` with motive | No | No | Yes | Yes | Yes |
| Advance `PLACED` to `PREPARING` | No | No | Yes | Yes | Yes |
| Dispatch `PREPARING` order | No | No | Yes | Yes | Yes |
| Mark `SHIPPED` order delivered | No | No | Yes | Yes | Yes |

There is no status skipping or reverting.

### 12.3 Pay

Pay moves `PREORDER` to `PLACED`.

Before success it verifies:

- the `PREORDER` still exists;
- it has not reached its 24-hour expiry;
- its reservation is intact;
- all products remain published;
- the payer is the owning Customer or the Guest holding the unpaid-`PREORDER` token.

The stock check concerns the order's existing reservation, not unreserved stock remaining for other shoppers.

On success:

- order status becomes `PLACED`;
- a delivery record is created with status `PENDING`;
- a status-history entry is recorded;
- confirmation email is simulated with the order reference and the
  order-access link;
- a durable order-access token is issued for later emails;
- the order and frozen totals remain immutable.

### 12.4 Staff access to PREORDER

- Employee and Manager may view it but cannot pay, cancel, or edit it.
- Admin may cancel it with a required motive.
- Nobody may edit its lines, address, email, price, or VAT.
- Admin cancellation confirmation explains that the order will be permanently erased.

### 12.5 Unpaid PREORDER limits

Customer:

- may have at most three unpaid `PREORDER`s;
- cannot begin another checkout when that limit is reached until one pending order is paid, cancelled, or expired;
- the refusal includes each pending order id, reference, creation time, and expiry time.

Guest:

- may have at most one unpaid `PREORDER` per email;
- confirming another order with the same eligible email replaces the previous one.

Guest replacement is indivisible:

1. Validate that the new order can be created.
2. Release the old reservation without restoring its lines to a cart.
3. Hard-delete the old `PREORDER`.
4. Create and reserve the new `PREORDER`.

If the new order cannot be created, the old `PREORDER` remains unchanged.
No replacement email or explanatory message is sent.

### 12.6 Shopper cancellation of PREORDER

When the owning Guest or Customer cancels a `PREORDER`:

- release reserved stock;
- record `PREORDER_RELEASED` movements;
- hard-delete the order;
- merge its lines back into the shopper cart;
- cap restored cart quantities at stock after release;
- keep no `CANCELLED` order row;
- send no email.

### 12.7 Expiry and Admin cancellation of PREORDER

At 24 hours after creation, an unpaid `PREORDER` is expired:

- release reserved stock;
- record `PREORDER_RELEASED` movements;
- hard-delete the order;
- do not restore cart lines;
- send no email.

Admin cancellation has the same stock, deletion, cart, and email behavior.
The motive is required in the confirmation but is not retained after hard deletion.

If Pay discovers that expiry time has passed, it executes expiry behavior and refuses payment.

### 12.8 Registration while a Guest PREORDER exists

When registration creates a Customer whose email has an unpaid Guest `PREORDER`:

- transfer that `PREORDER` to the Customer;
- preserve its creation time, expiry time, snapshots, unpaid-access token, and reservation;
- show it under current orders;
- do not attach Guest orders that reached `PLACED` or later.

The transfer and account creation are indivisible.

### 12.9 Progress after PLACED

Employee+ advances one step at a time:

1. `Start preparation`: `PLACED` → `PREPARING`.
2. `Dispatch`: `PREPARING` → `SHIPPED`.
3. `Mark delivered`: `SHIPPED` → `DELIVERED`.

Each action records timestamp and responsible staff account.
No line, total, email, or address can be edited.

### 12.10 Cancellation after PLACED

Shopper:

- a Customer may cancel only their own `PLACED` order;
- a Guest cannot cancel after payment (the emailed link is follow-up only);
- provides no motive.

Employee+:

- may cancel `PLACED` only;
- must provide a motive.

Cancellation:

- retains the sale order with status `CANCELLED`;
- restores committed stock;
- records `SALE_CANCELLED_RELEASE` movements;
- cancels the linked delivery;
- sends a simulated cancellation email;
- displays a staff motive to the shopper when one exists.

Cancellation is unavailable after the PREPARING step has started.

---

## 13. Delivery workflow

### 13.1 Delivery statuses

```text
PENDING → PREPARING → IN_TRANSIT → DELIVERED
```

Before PREPARING starts, delivery may become `CANCELLED` when the linked sale order is cancelled.

### 13.2 Sale-order and delivery synchronization

| Sale order | Delivery | Trigger |
| --- | --- | --- |
| `PLACED` | `PENDING` | Successful Pay |
| `PREPARING` | `PREPARING` | Staff starts preparation |
| `SHIPPED` | `IN_TRANSIT` | Staff dispatches |
| `DELIVERED` | `DELIVERED` | Staff confirms delivery |
| `CANCELLED` | `CANCELLED` | Permitted cancellation before PREPARING |

These transitions happen together.
The application never exposes contradictory sale-order and delivery statuses.

### 13.3 Start preparation

Employee+:

- opens sale-order detail;
- verifies the frozen lines and delivery snapshot;
- confirms Start preparation.

The action records the staff actor and time and sends the `PREPARING` email
with the order-access link resent.

### 13.4 Dispatch

Employee+:

- may dispatch only a `PREPARING` order;
- confirms dispatch.

The action:

- sets sale order to `SHIPPED`;
- sets delivery to `IN_TRANSIT`;
- records dispatch actor and time;
- adds a delivery event;
- sends the `SHIPPED` email with the order reference and resends the
  order-access link.

### 13.5 Delivery confirmation

Employee+ may mark only an `IN_TRANSIT` delivery as delivered.
The action:

- sets delivery and sale order to `DELIVERED`;
- records actor and time;
- adds the final delivery event;
- sends the `DELIVERED` email with the order-access link resent.

### 13.6 Shopper tracking

There is no carrier tracking code and no lookup by email or by email plus
order reference.

Shoppers consult a paid order in exactly two ways:

1. a Customer opens it from **My orders** at `/account/orders/:orderId`;
2. anyone holding the secret link from a simulated order email opens
   `/orders/:token`.

Both routes render the same order-detail component (same **Items and totals**,
timeline, **Delivery address & Contact**, and delivery details). The token is
not an email address. It is resent in every parcel-status email (`PLACED`,
`PREPARING`, `SHIPPED`, `DELIVERED`, and paid `CANCELLED`).

An unpaid Guest `PREORDER` remains on the pending page with its unpaid-access
token. That unpaid token does not open paid-order detail. After payment, the
Guest follows the order through the emailed order-access link.

---

## 14. Customer account and order pages

### 14.1 Account dashboard

The dashboard visually presents:

- a greeting that uses the Customer first name;
- a current-order banner when a current order exists, with Placed /
  Preparing / Shipped / Delivered progress and a route to that order;
- the default delivery address and a route to Delivery addresses;
- shortcuts to Account information, Active sessions, My orders, and
  Delivery addresses;
- a recent-order card with status, TTC total, and a route to order history;
- persistent account navigation: Overview, Account information, Delivery
  addresses, Active sessions, My orders, Log out, and signed-in identity.

It does not show coupons, gift cards, saved cards, favorites, refunds,
reviews, Help links, phone numbers, or carrier tracking codes.

Personal information and password change are two sections of one Account
information page, not separate screens.
Creating or editing a delivery address opens a modal over the Delivery
addresses page; there is no standalone address-form page.

### 14.2 Current and past orders

| List | Included statuses |
| --- | --- |
| Current | `PREORDER`, `PLACED`, `PREPARING`, `SHIPPED` |
| Past | `DELIVERED`, retained `CANCELLED` |

Each list entry shows:

- order reference;
- creation date;
- current status;
- TTC total;
- item count;
- a single **View details** action.

Pay, cancellation, and delivery follow-up are available only on order detail, according to the current status.
Hard-deleted `PREORDER` records do not appear.
Lists are ordered newest first and paginated at 20 orders per page.

### 14.3 Customer order detail

The page shows:

- reference and status;
- order timeline;
- delivery status and timeline;
- frozen lines, quantities, VAT, HT, and TTC;
- total HT, VAT, delivery fee, and TTC;
- a **Delivery address & Contact** section containing the delivery-address
  snapshot and frozen shopper email;
- cancellation motive when present;
- only the actions currently permitted.

The left **Items and totals** block is the same component used on order
preview and the pending `PREORDER` page.
There is no reorder action and no carrier tracking code.
All follow-up information is on this page.

### 14.4 Order-access rules

- Guest Pay and cancel for an unpaid `PREORDER` use the pending page and the
  unpaid-access token (also in the `PREORDER` created email).
- Order email alone, and order email plus order reference, are never
  sufficient to open any order.
- After payment, the unpaid-access token does not open paid-order detail.
- Paid-order access is either Customer **My orders** or the secret link in
  simulated emails (`/orders/:token`).
- That link is included and resent in every parcel-status email.
- A hard-deleted or expired unpaid `PREORDER` produces a not-found state on
  the pending page.
- An unknown or revoked order-access token produces a not-found state.
- There is no separate Guest tracking screen and no `/track/:token` route.

---

## 15. Simulated sale-order emails

The email stored on the order is used for messages.
A Guest email is not an account and does not appear in a global user directory.

| Event | Simulated email |
| --- | --- |
| `PREORDER` created | Reservation notice with order reference and pending-order URL (Guest unpaid-access link; Customer `/account/orders/:orderId`) |
| `PREORDER` shopper-cancelled | No |
| Guest `PREORDER` replaced | No |
| `PREORDER` expired | No |
| `PREORDER` Admin-cancelled | No |
| `PLACED` | Confirmation with order reference and order-access link |
| `PREPARING` | Status update with order reference and the same order-access link |
| `SHIPPED` | Status with order reference and the same order-access link |
| `DELIVERED` | Status with order reference and the same order-access link |
| Paid order `CANCELLED` | Status, order reference, staff motive when present, and the same order-access link |

Every message shows the human-readable order reference.
Every parcel-status message includes the secret order-access URL. That URL is
not a carrier tracking page and cannot be reconstructed from the shopper
email. Customers may ignore it and open the same order from My orders.
Failure to send the `PREORDER` creation email rolls back the confirmation as described in §10.3. Failure to send paid-order lifecycle emails does not roll back their business actions.

---

## 16. Stock management and catalog placement

### 16.1 Stock rules

- New product stock starts at 0.
- Employee+ always see exact stock on staff screens.
- The storefront shows the exact remaining quantity only when it is 1–5.
- Stock cannot become negative.
- Positive quantities are integers.
- Stock decreases when a `PREORDER` reserves it.
- Stock is restored when a `PREORDER` is erased.
- Stock is restored when a paid order is cancelled before PREPARING.
- Stock increases only through accepted restock quantities.
- Dispatch and delivery do not change stock.

### 16.2 Stock list

The staff stock list shows:

- product primary image;
- SKU, name, and brand;
- category;
- exact stock;
- publication state;
- current TTC price and VAT;
- number of linked suppliers;
- last update;
- routes to product edit, movements, and restock creation.

Staff may search by SKU, name, or brand and filter by:

- category;
- published or hidden;
- out of stock;
- low stock;
- supplier availability.

### 16.3 Product creation and shelf placement

The complete workflow is:

1. Employee+ creates the product.
2. The product starts hidden with stock 0.
3. Employee+ adds product information, category, VAT, and images.
4. Manager+ links at least one supplier when replenishment is required.
5. Employee+ creates and processes a restock.
6. Employee+ publishes the product when storefront requirements are met.
7. The product appears in catalog results and eligible home-page sections.

Publication is the application's simulated **shelf placement**.
It does not require positive stock, but an out-of-stock product cannot be bought.

### 16.4 Unpublishing

- Employee+ may unpublish at any time.
- The product disappears from storefront listings and cannot be newly added.
- Existing carts remove it during validation.
- Existing `PREORDER` payment is refused while it remains hidden, but its snapshot and reservation remain until cancellation or expiry.
- Existing paid orders and delivery workflows are unaffected.

### 16.5 Stock movement registry

Employee+ uses the global immutable registry at `/staff/stock/movements`.
The list:

- is newest first;
- is paginated at 50 entries;
- may be filtered by Product, movement reason, and date range;
- links to the related retained order or restock when accessible;
- preserves reference text even when a `PREORDER` was hard-deleted.

Movement entries cannot be edited or deleted.
Product rows and links may open the registry with that product preselected.

### 16.6 Application logs

Manager+ may open `/staff/logs` to inspect an append-only application log.
Employee does not see the navigation item; opening the URL is refused.

Each row is either:

- **AUDIT** — a successful business mutation recorded in the same transaction as
  the action (who did what to which resource). Stock quantity changes stay in
  the movement registry (§16.5) and are not duplicated here. Cart edits, GET
  requests, checkout preview, and opening the logs screen are not recorded.
  Failed login is recorded without storing an unknown email.
- **ERROR** — an unhandled HTTP 5xx or a scheduled preorder-expiry job failure,
  including a truncated stack trace. Validation and other 4xx responses are not
  ERROR rows. HTTP access logs are not stored.

Actors are `ACCOUNT`, `GUEST`, or `SYSTEM`. Guest access tokens, session
cookies, passwords, and mail bodies are never stored.

The list is newest first, paginated at 50 entries, and may be filtered by kind,
action, resource type, actor email, and date range. Rows cannot be edited or
deleted. There is no purge.

---

## 17. Restock workflow

### 17.1 Statuses

```text
DRAFT → SENT → ACCEPTED | REFUSED | PARTIALLY_ACCEPTED
```

Terminal status is computed from accepted quantities:

| Accepted quantities | Result |
| --- | --- |
| Every accepted quantity equals ordered quantity | `ACCEPTED` |
| Every accepted quantity is 0 | `REFUSED` |
| Any other valid combination | `PARTIALLY_ACCEPTED` |

### 17.2 Draft management

Employee+ may create, edit, delete, and send any `DRAFT`.
Drafts belong to the shared stock workspace, not to one employee.
Deleting a draft changes no stock.

### 17.3 Building a restock

1. Select one supplier.
2. Add only products currently linked to that supplier.
3. Enter ordered quantity of at least 1 for each line.
4. Manager+ may add an optional comment per line.
5. Line comments are visible to Employee+.
6. Save the draft or send it.

A product may appear only once in a restock.
A restock must contain at least one line before it can be sent.

### 17.4 Sending

Sending:

- changes `DRAFT` to `SENT`;
- records sent actor and time;
- freezes supplier and line snapshots, including product SKU;
- prevents all further line edits;
- does not change stock.

`SENT` cannot return to `DRAFT`.

### 17.5 Simulated supplier decision

Employee+ opens a `SENT` restock.

- Every accepted-quantity field defaults to ordered quantity.
- Staff may enter an integer from 0 through ordered quantity.
- Staff confirms once.
- The resulting terminal status is computed.
- Stock increases by accepted quantities only.
- One `RESTOCK_ACCEPTED` movement is recorded for every line with accepted quantity above 0.
- The decision actor and time are recorded.

The decision is final.
A refused quantity requires a new restock to retry.

### 17.6 Restock actors and history

Every restock shows:

- created by;
- sent by;
- decided by;
- corresponding timestamps;
- supplier snapshot;
- ordered and accepted quantities;
- permitted line comments.

There is no Supplier user.
Employee+ simulates the supplier response.

---

## 18. Staff sale-order workspace

### 18.1 Order list

Employee+ may list all sale orders.

The list supports:

- search by order reference or shopper email;
- filter by sale-order status;
- filter by creation-date range;
- filter by delivery status;
- newest-first default order;
- pagination at 50 orders per page.

Each row shows reference, shopper email, created date, status, delivery status when present, item count, and TTC total.

### 18.2 Order detail

Staff detail shows:

- order and delivery references;
- statuses and complete timelines;
- frozen lines and money;
- shopper email;
- delivery-address snapshot;
- cancellation motive;
- responsible staff actors and timestamps;
- only actions permitted by the current state and role.

Money, lines, shopper, and address are always read-only.
Employee+ never pays an order.

### 18.3 Staff action confirmations

Status changes and cancellations require explicit confirmation.
The confirmation identifies:

- current state;
- resulting state;
- whether an email will be sent;
- whether stock will change;
- whether the action is irreversible.

---

## 19. Role capability summary

| Capability | Guest | Customer | Employee | Manager | Admin |
| --- | --- | --- | --- | --- | --- |
| Browse home, catalog, and product detail | Yes | Yes | Yes | Yes | Yes |
| Search, filter, and sort | Yes | Yes | Yes | Yes | Yes |
| Add to cart and view cart | Yes | Yes | Yes | Yes | Yes |
| Confirm `PREORDER` and checkout | Yes | Yes | No | No | No |
| Local cart | Yes | — | — | — | — |
| Account cart | — | Yes | Yes | Yes | Yes |
| Register as Customer | Yes | — | — | — | — |
| Own account profile and sessions | — | Yes | Yes | Yes | Yes |
| Address book | — | Yes | — | — | — |
| Own unpaid `PREORDER` | Token | Yes | — | — | — |
| Own paid orders | No | Yes | — | — | — |
| Pay sale order | Yes | Yes | No | No | No |
| View all sale orders | No | No | Yes | Yes | Yes |
| Advance fulfilment and delivery | No | No | Yes | Yes | Yes |
| Cancel own `PLACED` order | No | Yes | — | — | — |
| Staff-cancel `PLACED` with motive | No | No | Yes | Yes | Yes |
| Admin-cancel `PREORDER` | No | No | No | No | Yes |
| Exact stock and movements | No | No | Yes | Yes | Yes |
| Create and edit products | No | No | Yes | Yes | Yes |
| Publish and unpublish products | No | No | Yes | Yes | Yes |
| Manage restocks | No | No | Yes | Yes | Yes |
| Assign existing category | No | No | Yes | Yes | Yes |
| Create and rename categories | No | No | No | Yes | Yes |
| Create and edit suppliers | No | No | No | Yes | Yes |
| Link suppliers and products | No | No | No | Yes | Yes |
| Manage homepage configuration | No | No | No | Yes | Yes |
| Invite Employee | No | No | No | Yes | Yes |
| Invite Manager | No | No | No | No | Yes |
| Change Employee ↔ Manager | No | No | No | No | Yes |
| Manage VAT rates | No | No | No | No | Yes |

---

## 20. Required screens

### 20.1 Public and Customer screens

- Home
- Catalog results
- Product detail
- Cart
- Order preview
- `PREORDER` payment/cancellation
- Registration
- Login
- Forgotten password and reset
- Account dashboard
- Account information, combining personal information and password change
- Delivery address list with add/edit modal
- Active sessions
- Current orders
- Past orders
- Order detail, the only shopper follow-up page

### 20.2 Staff screens

- Stock list
- Product create and edit
- Global stock-movement registry
- Product publication state
- Restock list, create, draft detail, sent detail, and decision
- Supplier list and detail
- Category tree management
- Homepage configuration management and preview
- All sale orders
- Staff sale-order and delivery detail
- Staff invitations
- Staff role management
- VAT rate management
- Staff personal information, photo, password, and sessions

Screen names identify required capabilities and do not prescribe visual structure.

---

## 21. Empty, unavailable, and access-denied states

Every list page provides a specific empty state and a useful next action when one exists.

Required cases include:

- empty catalog result;
- empty cart;
- no Customer addresses;
- no current orders;
- no past orders;
- no stock movements;
- no restocks;
- no linked supplier;
- no displayable product in Our selections;
- expired or unknown unpaid Guest `PREORDER` token;
- hidden product opened from a storefront URL;
- forbidden staff action;
- expired invitation;
- expired password-reset link.

Access denial must not expose private order, account, or staff data.

---

## 22. Cross-workflow consistency rules

1. One account has one role; staff may use a cart but cannot create a Customer order.
2. Customer and staff emails share one uniqueness rule.
3. The storefront shows a numeric stock quantity only when it is 0 through 5.
   Quantity 0 is displayed as `Out of stock`, 1–5 as `Only N left`, and 6 or
   more with no stock message and no quantity in the shopper payload.
4. Cart stores product and quantity only.
5. Money and VAT freeze at `PREORDER` creation.
6. Sale orders, deliveries, and restocks are separate functional records.
7. A paid sale order has exactly one delivery.
8. Guest unpaid-`PREORDER` access is token-only; paid Guest orders have no storefront page.
9. A `PREORDER` is paid or hard-deleted; it is never retained as `CANCELLED`.
10. A cancellation after `PLACED` is retained.
11. Shopper `PREORDER` cancellation restores cart lines; replacement, expiry, and Admin cancellation do not.
12. Stock reservation begins at `PREORDER`, not at cart or preview.
13. Every stock change creates one immutable movement entry.
14. Restock acceptance is the only source of stock increases.
15. Product publication is independent from stock quantity.
16. Hidden products cannot be newly bought, but historical snapshots remain readable.
17. Sale-order and delivery statuses transition together according to §13.2.
18. Existing order, delivery, and restock snapshots are never rewritten by catalog edits.
19. Failure to send a `PREORDER` creation email, staff invitation email, or password-reset email rolls back that operation. Failure to send paid-order lifecycle emails does not undo the business action. Disabled email (`SKIPPED`) does not change the action.
20. The first Admin is external to this specification; the application never creates another Admin.

---

## 23. End-to-end acceptance scenarios

### 23.1 Guest purchase and delivery

1. Guest finds a published product through Home or Catalog.
2. Guest adds a valid quantity to the local cart.
3. Guest selects the line and opens preview.
4. Guest enters an unused email and a French delivery address.
5. Guest confirms; a `PREORDER` is created and stock is reserved.
6. Guest pays through the unpaid-`PREORDER` pending page.
7. Sale order becomes `PLACED`; delivery becomes `PENDING`; confirmation email is simulated.
8. The Guest has no further storefront page for that order.
9. Staff starts preparation, dispatches, and marks delivery complete.
10. Staff order detail shows completion; the shopper follow-up page exists only for Customers.

### 23.2 Customer partial-cart purchase

1. Customer has several cart lines.
2. Customer selects only some lines.
3. Customer chooses an existing address.
4. Confirmation reserves selected lines and removes only those lines from the cart.
5. Unselected lines remain.
6. Customer pays and sees the order in Current orders.

### 23.3 Shopper cancels PREORDER

1. Shopper confirms preview.
2. Stock is reserved and selected cart lines are removed.
3. Shopper cancels before payment.
4. Reservation is released.
5. Lines return to the relevant cart within available-stock limits.
6. The `PREORDER` disappears permanently.

### 23.4 Paid order cancelled by staff

1. Order is `PLACED`.
2. Employee+ enters a required motive and confirms.
3. Sale order and delivery become `CANCELLED`.
4. Stock is restored and movements are recorded.
5. Shopper receives a simulated cancellation email.
6. Order remains in Past orders with the motive.

### 23.5 Product replenishment and shelf placement

1. Employee creates a hidden product with stock 0.
2. Employee completes product data and images.
3. Manager links a supplier.
4. Employee creates and sends a restock.
5. Employee simulates accepted quantities.
6. Stock increases and movements are recorded.
7. Employee publishes the product.
8. Product appears in the catalog.
9. Product appears in Our selections only after Manager+ adds it to the
   homepage configuration.

### 23.6 Guest cart merge

1. Guest builds a local cart.
2. Guest logs into an existing Customer account.
3. Local and Customer quantities merge by product.
4. Quantities above stock are capped and explained.
5. Hidden products are removed and explained.
6. The merged server-side cart becomes the single Customer cart.

### 23.7 Concurrent stock protection

1. Two shoppers place the same low-stock product in carts.
2. The first shopper confirms preview and reserves stock.
3. The second shopper's confirmation revalidates current available stock.
4. The second confirmation is refused or capped before any order is created.
5. Stock never becomes negative.

### 23.8 Product unpublished during PREORDER

1. Shopper has a valid reserved `PREORDER`.
2. Staff unpublishes one product.
3. Pay is refused while the product remains hidden.
4. The reservation and frozen order remain until republished, shopper-cancelled, Admin-cancelled, or expired.
5. No frozen price or VAT changes.

---

## 24. Internal simulated behavior

Payment, delivery, supplier decisions, and message sending remain simulated
implementation behavior. The storefront, Home, footer, checkout, order pages,
and actions do not advertise or label payment as simulated. The delivery
service's required visible label is `Internal simulated delivery`.

Simulation changes integration behavior, not business rules. All permissions,
validations, state transitions, stock effects, histories, and user-visible
outcomes remain mandatory.
