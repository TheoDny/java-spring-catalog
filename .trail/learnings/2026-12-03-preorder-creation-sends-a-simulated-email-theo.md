---
title: PREORDER creation sends a simulated email with the pending-order URL
author: Theo
date: 2026-12-03
branch: feature/preorder-created-email
id: l-317d5d68
scope: repo
status: active
src: agent
touches:
  - docs/FUNCTIONAL_SPECIFICATION.md
  - docs/plans/plan-checkout.md
  - docs/routes.md
  - docs/schema.sql
  - src/main/java/com/catalog/checkout/CheckoutService.java
  - src/main/java/com/catalog/mail/EmailKind.java
  - src/test/java/com/catalog/checkout/CheckoutIT.java
---

## Decided
- Creating a PREORDER persists an ORDER_PREORDER row and, when EMAIL_ENABLED is true, sends SMTP. Guest body uses the unpaid-access SPA URL `/preorders/{token}`; Customer body uses `/account/orders/{id}`. Pay still sends ORDER_PLACED with the durable `/orders/access/{token}` link.
- Spec §10.4 and §15 previously said no PREORDER email (URL-loss meant the Guest could not recover). That was reversed so the Guest can reopen the pending page from Mailpit/inbox.

## Tried and ruled out
- Reusing ORDER_PLACED at PREORDER time: that kind is the paid confirmation with the order-access token, which does not exist until pay.
- Putting the plaintext unpaid token only in the JSON response: Guest still could not recover after losing the tab.

## Watch out
- Guest replacement of a previous unpaid PREORDER still has no "replacement" mail for the deleted order; the new PREORDER still gets ORDER_PREORDER.
- Flyway V5 must widen `outbound_emails.kind` before JPA can persist ORDER_PREORDER.

In the code:
- `EmailKind.ORDER_PREORDER`, Flyway `V5__outbound_emails_order_preorder.sql`, `CheckoutService.sendPreorderCreatedMail`
- Docs: `docs/FUNCTIONAL_SPECIFICATION.md` §10.4 §15, `docs/routes.md` POST `/checkout/preorders`
