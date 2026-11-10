# java-spring-catalog

Spring Boot 4.1.2 JSON API for the catalog storefront and staff workspace.

Copy [`.env.example`](.env.example) to `.env`. Start PostgreSQL, Garage, and Mailpit, then run the API:

```bash
docker compose up -d
./gradlew bootRun
```

Mailpit UI: http://localhost:8025. Garage S3: http://localhost:3900. Public images: http://localhost:3902.

Contract: [`docs/routes.md`](docs/routes.md). Schema: [`docs/schema.sql`](docs/schema.sql).
