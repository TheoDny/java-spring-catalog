---
title: "Placed-order emails use the SPA /orders/{token} path"
author: Theo
date: 2026-12-11
branch: feature/placed-email-spa-url
id: l-855c4a7b
scope: repo
status: active
replaces: l-317d5d68
src: agent
touches:
  - docs/routes.md
  - src/main/java/com/catalog/order/OrderPaymentService.java
  - src/test/java/com/catalog/checkout/CheckoutIT.java
---

## Decided
- ORDER_PLACED mail uses APP_PUBLIC_BASE_URL + /orders/{accessToken}, the same Vue route guest pay redirects to.
- /orders/access/{token} stays the API GET only (SPA then calls it as /api/v1/orders/access/{token}).

## Tried and ruled out
- Putting /orders/access/{token} in the email: that is the API matcher, not a Vue route. The SPA only has /orders/:token, so the mailbox link 404s while in-app pay lands on the paid detail page.

## Watch out
- Customer pay still redirects to /account/orders/{id}; the email still carries the durable /orders/{token} link (spec shopper tracking). Those two paths are meant to differ.
- Do not confuse unpaid /preorders/{token} (PREORDER mail + guest redirect) with paid /orders/{token}.

In the code:
- OrderPaymentService.pay accessUrl
- CheckoutIT guestPreviewAndPreorderThenPay
- docs/routes.md POST /preorders/unpaid/{token}/pay
