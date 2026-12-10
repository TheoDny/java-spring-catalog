# Vercel deployment

This API can be deployed on Vercel's beta Container Runtime using the root
`Dockerfile`. The container is stateless; PostgreSQL and S3-compatible storage
must be external services.

## Vercel project

- Import this repository and use the `develop` branch.
- Select the **Container** framework preset if Vercel does not select it
  automatically from the root `Dockerfile`.
- Set `PORT=8080` so Spring Boot and the container runtime use the same port.
- For the **public demo**, set `APP_SEED_DEMO=true` so the weekly cron can restore the seed dataset. Keep `APP_SEED_DEMO=false` on a real production shop.

## Runtime environment

Configure these values in the Vercel project. Do not copy the development
credentials from `.env.example`.

| Variable | Production value |
| --- | --- |
| `POSTGRES_HOST` | Neon database host (or `PGHOST`) |
| `POSTGRES_DATABASE` | Neon database name (or `PGDATABASE`) |
| `POSTGRES_USER` | Neon integration's database user; fallback for `SPRING_DATASOURCE_USERNAME` |
| `POSTGRES_PASSWORD` | Neon integration's database password; fallback for `SPRING_DATASOURCE_PASSWORD` |
| `S3_ENDPOINT` | Provider's S3 API endpoint |
| `S3_REGION` | Provider's S3 region (`auto` for Cloudflare R2) |
| `S3_PATH_STYLE` | `true` |
| `S3_ACCESS_KEY` | S3 access key with access to the catalog buckets |
| `S3_SECRET_ACCESS_KEY` | S3 secret key |
| `S3_BUCKET_PUBLIC` | Public catalog media bucket |
| `S3_BUCKET_PRIVATE` | Private media bucket |
| `S3_PUBLIC_BASE_URL` | Public HTTPS base URL for the public bucket |
| `APP_PUBLIC_BASE_URL` | The deployed Vue storefront URL |
| `CORS_ALLOWED_ORIGINS` | The exact deployed Vue storefront origin |
| `SESSION_COOKIE_SECURE` | `true` |
| `SESSION_COOKIE_SAME_SITE` | `Lax` when the frontend proxies `/api` on the same origin |
| `ADMIN_EMAIL` | Initial administrator email |
| `ADMIN_PASSWORD` | Unique, strong initial administrator password |
| `EMAIL_ENABLED` | `false` until production SMTP is configured |
| `APP_SEED_DEMO` | `true` on the public demo so startup seed and weekly reset can run |
| `APP_SEED_PASSWORD` | Password for `employee@localhost.com`, `manager@localhost.com`, `customer@localhost.com` |
| `CRON_SECRET` | Random 16+ letter/number string; Vercel sends it as `Authorization: Bearer` to the weekly reset |

Spring Boot runs Flyway before JPA uses the schema. Lazy bean initialization is
enabled to let the container bind to Vercel's port within its startup window;
the first data-backed request on a cold instance can take longer while Flyway
and JPA initialize. The database user must be allowed to create or update the
application's schema.

Root `vercel.json` registers a production Cron Job: every Sunday at 00:00 UTC it
`GET`s `/api/v1/internal/demo-reset`. That route wipes application tables, restores
Admin + demo seed, and deletes leftover media objects. See [demo seed](demo-seed.md).
Hobby invocations may land anywhere inside the scheduled hour.

When connecting the Neon resource to Vercel, select the API project's Production
environment. The integration supplies the host, database name, user and password
as separate secrets. The app builds a credential-free JDBC URL from host and
database; it does not use the integration URL because that URI embeds credentials
in a form the PostgreSQL JDBC driver rejects. Do not copy secrets into source
control. Explicit `SPRING_DATASOURCE_*` variables take precedence.

## Frontend connection

The Vue app should request the API from its own origin (`VITE_API_BASE_URL`
empty), and Vercel should rewrite `/api/:path*` to this API project's production
origin. This keeps the session cookie first-party and preserves the API's
`SameSite=Lax` configuration. Set `VITE_PUBLIC_MEDIA_BASE_URL` to the public
media HTTPS URL if the API returns media keys without a complete image URL.

Cloudflare R2's free allowance currently includes 10 GB-month of Standard
storage with no egress fees. Provider quotas and terms can change; check usage
before relying on them for live customers.
