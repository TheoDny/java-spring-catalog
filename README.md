# java-spring-catalog

Spring Boot 4.1.2 JSON API for the catalog storefront and staff workspace.

Copy [`.env.example`](.env.example) to `.env`. Start PostgreSQL, Garage, and Mailpit with Docker Compose (see `docker-compose.yml` once added), then:

```bash
./gradlew bootRun
```

Contract: [`docs/routes.md`](docs/routes.md). Schema: [`docs/schema.sql`](docs/schema.sql).
