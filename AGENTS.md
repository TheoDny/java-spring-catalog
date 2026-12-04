# java-spring-catalog

JSON REST API for a demo catalog storefront and staff workspace. The Vue SPA lives in a **separate** Git repository (`vue-catalog`). This repo is Gradle, not Maven. Do not add `pom.xml`.

Client of this API: the Vue SPA only. Browser paths such as `/catalog` are not API routes.

## First moves

1. Read this file, then open only the **docs** that match the task (table below).
2. Locate code with **JCodeIndexer** MCP (`jcode-indexer`) when the server is available; otherwise search `src/main/java`.
3. Change the smallest set of Java packages, Flyway migrations, and tests that the contract requires.
4. Run `./gradlew test` after behaviour changes. Tests use Testcontainers PostgreSQL and `maxParallelForks = 1`.

Done when: the change matches `docs/FUNCTIONAL_SPECIFICATION.md` and `docs/routes.md`, schema matches Flyway + `docs/schema.sql`, and tests covering the touched behaviour pass.

## Docs (load on demand)

| Task | Read |
| --- | --- |
| Business rules, roles, stock, orders, emails | `docs/FUNCTIONAL_SPECIFICATION.md` |
| HTTP method, path, auth, body, errors | `docs/routes.md` |
| Tables, checks, money, UUID v7 | `docs/schema.sql` and `src/main/resources/db/migration/` |
| Branch, commit, merge | `docs/git-workflow.md` |
| Stack, Compose, Garage, mail | `docs/dependencies.md` |
| Local demo dataset | `docs/demo-seed.md` |
| Area implementation notes | `docs/plans/plan-<area>.md` |
| JCodeIndexer install / MCP | `docs/jcode-indexer.md` |
| Env keys | `.env.example` |

`docs/schema.sql` is the reference DDL. Runtime schema is Flyway (`V1__init.sql`, then later versions). If they diverge, treat Flyway as what the app runs and flag the gap; do not “fix” `schema.sql` silently.

## JCodeIndexer

MCP server `jcode-indexer` (stdio). JAR: `tools/jcode-indexer/java-code-indexer.jar`. If tools are missing, follow `docs/jcode-indexer.md` then retry.

| Need | Tool |
| --- | --- |
| Class / method / field | `find_symbol` (`*` wildcards) |
| Callers / callees | `get_call_graph` (`filter`: `project`) |
| HTTP handler for a URL | `find_route` then `find_api_routes` |
| `@RestController` / `@Service` / `@Entity` | `find_by_annotation` |
| Injection graph | `get_bean_dependencies` / `get_bean_dependents` |
| Tests for a type | `find_related_tests` |
| YAML / `.env` key | `search_config` |
| Gradle coordinate | `find_dependencies` |
| Stale index after large edits | `reindex` then `index_status` |

Use the index to **navigate**. Contracts and rules stay in `docs/`. After reindex, still open the file JCodeIndexer pointed at before editing.

## Stack

- Java 21, Spring Boot **4.1.2**, Gradle Kotlin DSL (`build.gradle.kts`)
- Spring Web MVC, Security (stateless cookie session), Data JPA, Validation, Mail, Flyway
- PostgreSQL 16+, Garage (S3 path-style), Mailpit
- No Lombok, no MapStruct, no JWT session, no H2
- OpenAPI UI: `/api/v1/swagger-ui` (authenticated session)

Run: copy `.env.example` → `.env`, `docker compose up -d`, `./gradlew bootRun`. API default `http://localhost:8080`. Mailpit `http://localhost:8025`. Public images `http://localhost:3902`. Prefer `127.0.0.1` in `SPRING_DATASOURCE_URL` on Windows.

If the IDE marks Spring imports unresolved while Gradle works, Language Support for Java is treating the folder as Maven. See `.vscode/settings.json` (`java.import.maven.enabled`: false).

## Layout

Base path: `/api/v1`. Package root: `com.catalog`. Controllers are thin; **services** enforce auth and rules.

| Package | Responsibility |
| --- | --- |
| `identity` | Register, login, logout, sessions, invitations consume, password reset, `MeController` |
| `account` | Customer profile, addresses |
| `catalog` | Product, category, VAT entities |
| `storefront` | Public home, categories, catalog search |
| `cart` | Server cart for logged-in shoppers |
| `checkout` | Preview and `PREORDER` |
| `order` | Pay, cancel, guest tokens, customer orders, delivery view, expiry job |
| `staff` | Staff HTTP + services (products, stock, restocks, orders, homepage, VAT, suppliers, invitations, accounts) |
| `stock` | Exact quantity and immutable movements |
| `restock` | Supplier restock orders |
| `supplier` | Suppliers and product links |
| `homepage` | Carousel and selections persistence |
| `storage` | Garage S3 media |
| `mail` | Persist `outbound_emails`, optional SMTP |
| `seed` | Local demo data (`APP_SEED_DEMO`) |
| `config` | `AppProperties`, Security, `.env` loader |
| `common` | `Errors`, `SecurityHelper`, `Ids`, money, pagination |
| `web` | `GET /api/v1/health` |

New feature: put domain types next to the existing package for that area; staff HTTP stays under `staff`.

## Invariants

These are the rules agents break. Full list: spec §22.

- One account, one role. Employee+ may use a cart and **cannot** create a shopper `PREORDER` / pay (`STAFF_CANNOT_ORDER`).
- Session: HTTP-only cookie `SESSION_COOKIE_NAME` (default `catalog_session`), opaque secret hashed in `sessions`. Not Bearer JWT.
- Mutating `/api/v1` requests need header `X-Catalog-Request: 1` or `400`.
- Authz in **services** via `SecurityHelper.requireEmployeePlus()` / `requireManagerPlus()` / `requireAdmin()` / `requireCustomer()`. Controllers do not use `@PreAuthorize`.
- Security matcher is coarse (`SecurityConfig`); role checks in services are the real RBAC.
- Money JSON is **euros** with at most two decimals (`numeric(12,2)`). `3.49` is €3.49. Use `MoneyMath`.
- IDs: UUID v7 from `Ids` (`UuidCreator.getTimeOrderedEpoch()`).
- Storefront JSON includes `stockQuantity` only for exact stock 0–5; omit at 6+. Staff APIs always send exact quantity.
- Stock increases **only** by restock acceptance. Shopper reservation starts at `PREORDER`, not cart.
- Optimistic `version` on writes → `409` `VERSION_CONFLICT`.
- Errors: `{ "error": { "code", "message", "details" } }` through `Errors` / `ApiException` / `ErrorCode`. English messages.
- Wrong session → `401` `UNAUTHENTICATED`. Wrong role → `403` `FORBIDDEN` without leaking private existence.
- Mail: persist then SMTP; SMTP failure must not roll back the business action when the caller catches it.
- UI language is English. This application is a demo: payments, delivery, and supplier decisions are simulated.

## Code shape

- Explicit constructors, records/DTOs, no Lombok.
- Throw `Errors.notFound()`, `Errors.forbidden()`, `Errors.conflict(ErrorCode, message)` — do not invent parallel error JSON.
- Pagination: 1-based `page`; if past the last page, return the last valid page (`Pagination.effectivePage`).
- JPA `ddl-auto: validate`. Schema changes are new Flyway versions **and** `docs/schema.sql`.
- Do not add major dependencies. Check `build.gradle.kts` and `docs/dependencies.md` first.
- Documentation for **new** public behaviour: update `docs/routes.md` and the spec if the rule is business-facing; do not add summary-of-work files.

## Git

Follow `docs/git-workflow.md` whenever initializing Git, committing, branching, or merging.

- Work on `feature/<short-name>` created from current `develop` (kebab-case). Merge to `develop` with `--no-ff` only when asked.
- Conventional Commits: `type(scope): imperative description`
- `vue-catalog` and this repo are separate; run Git only in this root.
- Do not rewrite `develop`, `master`, or `main`.

## Tests

- Unit: `src/test/java` with Spring test where needed.
- HTTP + DB: extend `AbstractPostgresIT` (`@ActiveProfiles("it")`, Testcontainers `postgres:16-alpine`, S3 and mail mocked).
- CSRF tests must send `X-Catalog-Request: 1` on POST/PATCH/PUT/DELETE.
- `./gradlew test` is the gate. Do not switch the IT database to H2.

## Seeded local users

With `APP_SEED_DEMO=true` (see `docs/demo-seed.md`): `employee@localhost.com`, `manager@localhost.com`, `customer@localhost.com`, password `APP_SEED_PASSWORD`. Admin is `ADMIN_EMAIL` / `ADMIN_PASSWORD` via `AdminBootstrap`, not an HTTP route.
