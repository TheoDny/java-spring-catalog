---
title: Session cookie SameSite stays Lax unless the SPA is another site
author: Theo
date: 2026-12-03
branch: feature/api-hardening-review
id: l-90494ba1
scope: repo
status: active
src: agent
touches:
  - ".env.example"
  - build.gradle.kts
  - docs/dependencies.md
  - docs/plans/plan-auth.md
  - docs/plans/plan-checkout.md
  - docs/plans/plan-homepage.md
  - docs/plans/plan-staff-products.md
  - docs/routes.md
  - src/main/java/com/catalog/checkout/CheckoutService.java
  - src/main/java/com/catalog/common/HtmlPlainText.java
---

## Decided
- Session cookie SameSite stays Lax by default so localhost Vite and a same-origin reverse proxy keep sending the cookie. Cross-site SPA (app. vs api.) must set SESSION_COOKIE_SAME_SITE=None and SESSION_COOKIE_SECURE=true.

## Tried and ruled out
- Switching the default to None: browsers drop None without Secure, which would break local HTTP.

## Watch out
- None without Secure throws at cookie write. Prefer proxying /api on the SPA origin.

In the code:
- SessionCookies.sameSite in src/main/java/com/catalog/identity/SessionCookies.java
- SESSION_COOKIE_SAME_SITE in application.yaml and .env.example
