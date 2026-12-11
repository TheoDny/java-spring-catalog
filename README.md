# java-spring-catalog

Spring Boot 4.1.2 JSON API for the catalog storefront and staff workspace.

Copy [`.env.example`](.env.example) to `.env`. Start PostgreSQL, Garage, and Mailpit, then run the API:

```bash
docker compose up -d
./gradlew bootRun
```

Mailpit UI: http://localhost:8025. Garage S3: http://localhost:3900. Public images: http://localhost:3902.

To preview every outbound mail HTML without SMTP:

```bash
./gradlew previewMail
```

Then open `build/mail-preview/index.html`.

This is a Gradle project (`build.gradle.kts`). There is no `pom.xml`. If the IDE reports unresolved imports (`org.springframework`, `jakarta`, `org.slf4j`) while `./gradlew` still works, Language Support for Java is treating the folder as Maven. Set `java.import.maven.enabled` to `false` (see [`.vscode/settings.json`](.vscode/settings.json)), then run **Java: Clean Java Language Server Workspace** and reload.

Contract: [`docs/routes.md`](docs/routes.md). Schema: Flyway under [`src/main/resources/db/migration/`](src/main/resources/db/migration/).
