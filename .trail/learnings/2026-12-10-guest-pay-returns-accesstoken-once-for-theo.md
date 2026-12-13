---
title: Guest pay returns accessToken once for paid order detail
author: Theo
date: 2026-12-10
branch: feature/pay-return-access-token
id: l-098a84ac
scope: repo
status: active
src: agent
touches:
  - docs/routes.md
  - src/main/java/com/catalog/order/CustomerOrderService.java
  - src/main/java/com/catalog/order/GuestOrderService.java
  - src/main/java/com/catalog/order/OrderPaymentService.java
  - src/main/java/com/catalog/seed/DemoCommerceSeeder.java
  - src/test/java/com/catalog/checkout/CheckoutIT.java
---

## Decided
- Guest POST pay returns `accessToken` once in the JSON so the SPA can open paid order detail at `/orders/{token}`. The unpaid token stays unusable after pay.

## Tried and ruled out
- Redirecting the guest to catalog when `accessToken` is missing: pay never put that field on the body, so the SPA always left the shopper on catalog.

## Watch out
- The plaintext token exists only in this pay response and in the placed-order email. Do not add it to GET unpaid or GET shopper detail.

In the code:
- OrderPaymentService.PaidOrder
- GuestOrderService.pay
- POST /api/v1/preorders/unpaid/{token}/pay
