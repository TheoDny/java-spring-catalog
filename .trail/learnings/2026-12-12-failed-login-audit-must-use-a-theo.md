---
title: Failed login audit must use a new transaction
author: Theo
date: 2026-12-12
branch: feature/staff-application-logs
id: l-8d9bfcb8
scope: repo
status: active
src: agent
---

## Decided
- LOGIN_FAILED is written with ApplicationLogService.recordAuditIsolated (REQUIRES_NEW). AuthService.login is @Transactional and throws INVALID_CREDENTIALS, which rolls back the caller TX; a normal recordAudit in that method never reaches the database.
- Other AUDIT rows stay in the business transaction. ERROR rows stay REQUIRES_NEW and swallow persist failures.

## Tried and ruled out
- Same-transaction recordAudit on login failure: the row disappeared with the 401 rollback.

## Watch out
- In the code: AuthService.login, ApplicationLogService.recordAuditIsolated. Do not log unknown emails on LOGIN_FAILED.
