---
title: Customers may hold three unpaid PREORDERs; guests still one per email
author: Theo
date: 2026-12-04
branch: feature/review-security
id: l-b63d6311
scope: repo
status: active
src: agent
---

## Decided
Authenticated customers may hold up to three unpaid PREORDERs. Guests still have one unpaid PREORDER per email, replaced on a new confirm. Exceeding the customer cap returns 409 PREORDER_LIMIT with limit, count, expiresAt, and each pending order's createdAt/expiresAt.

## Tried and ruled out
Keeping PREORDER_EXISTS for a single customer unpaid order: the review asked for three concurrent unpaid customer reservations.
IP-only inventory lock without a count cap: it would not match the 1/3 rule.

## Watch out
Guest replacement still sends ORDER_PREORDER for the new order only. PREORDER_EXISTS remains in the enum but is unused. Merge with feature/review-bugfixes will conflict in CheckoutService because guest replace now releases stock before validation.

In the code:
- CheckoutService.CUSTOMER_UNPAID_PREORDER_LIMIT, ErrorCode.PREORDER_LIMIT
- SaleOrderRepository.findCustomerPreorders
