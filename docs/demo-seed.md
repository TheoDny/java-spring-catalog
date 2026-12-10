# Demo seed

Optional local dataset so the storefront and staff workspace can be browsed without entering catalog data by hand.

## Enable

Copy `.env.example` to `.env`, start Postgres and Garage, then set:

```
APP_SEED_DEMO=true
APP_SEED_PASSWORD=DemoPassword1!
```

The seeder runs once on API startup when SKU `DEMO-001` is absent.
`.env` is loaded via `META-INF/spring.factories` (Spring Boot 4). It overrides `application.yaml` defaults; process environment variables still win.

## Weekly reset (Vercel demo)

The public demo deployment can wipe the database and reload this dataset once a week.

1. Set `APP_SEED_DEMO=true`, `APP_SEED_PASSWORD`, `ADMIN_EMAIL`, `ADMIN_PASSWORD`, and `CRON_SECRET` (at least 16 letters/numbers) on the Vercel project.
2. Root `vercel.json` schedules `GET /api/v1/internal/demo-reset` at `0 0 * * 0` (Sunday 00:00 UTC). Vercel sends `Authorization: Bearer <CRON_SECRET>`.
3. The handler truncates all application tables (Flyway history is kept), reinserts the singleton `homepage_settings` row, recreates the Admin account, runs the demo seed, and deletes leftover public/private S3 objects that belonged to the previous dataset.

Without a matching `CRON_SECRET`, the route returns `401` `UNAUTHENTICATED`. When `APP_SEED_DEMO` is not `true`, a valid secret still yields `404` `NOT_FOUND`. Leave `APP_SEED_DEMO=false` and `CRON_SECRET` empty on a real production shop.

Hobby plans run the expression at most once per day and may fire anywhere inside the scheduled hour.

The admin account is still created by `AdminBootstrap` (`ADMIN_EMAIL` / `ADMIN_PASSWORD`) and is independent of this dataset.

## What it creates

- VAT rates (standard, reduced, inactive legacy)
- A three-level category tree (Audio, Photo, Home)
- 27 products (`DEMO-001` … `DEMO-027`) with public JPEG product photos in Garage (packaged under `src/main/resources/seed/images/`): published, unpublished, in stock, low stock, and out of stock
- Three homepage carousel photos (audio, photo, home) from the same folder
- Three suppliers and product links
- Homepage carousel, selections, and description
- Accounts `employee@localhost.com`, `manager@localhost.com`, `customer@localhost.com` (password = `APP_SEED_PASSWORD`)
- A default customer address
- Restock orders in draft, sent, accepted, refused, and partially accepted
- Sale orders covering guest/customer and the main statuses, plus a pending staff invitation

## Idempotency

A second start with the same database skips the seed. Reset by dropping the database (and public Garage objects if you want a clean bucket).
