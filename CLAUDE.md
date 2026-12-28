# Localys Marketplace

Classified-ads marketplace (listings, messaging, offers, Stripe Connect checkout with buyer protection, admin moderation). Live at https://localys.shop. README.md is the full manual; this file is the short version for working on the code.

## Layout

- `backend/`: Spring Boot 3.3, Java 21. Packages under `com.localys.marketplace`: `controller`, `service`, `repository`, `model` (JPA entities, most extend `AuditableEntity`), `dto`, `config`, `exceptions`.
- `frontend/`: Angular 21 with SSR. Components are **NgModule-declared** (`standalone: false`), registered in `src/app/app.module.ts`; routes in `src/app/app.routes.ts`.
- `keycloak/localys-realm.json`: realm for local development only; the server realms are configured in their Keycloak admin consoles.
- `docker-compose.prod.yml`: used by every server environment (DEV, UAT, PROD), with a different env file and ports.

## Commands

```powershell
.\local.cmd up | status | logs backend | restart | down   # local stack (Keycloak in Docker, backend, ng serve)

cd backend; mvn test                                       # needs Docker (Testcontainers PostgreSQL)
# PKIX errors on Windows: $env:MAVEN_OPTS="-Djavax.net.ssl.trustStoreType=Windows-ROOT"

cd frontend; npx tsc -p tsconfig.app.json --noEmit; npx ng build --configuration production
```

Python is not installed on the dev machine; use Node or PowerShell for scripts.

## Conventions

- **Database**: Liquibase. Add `backend/src/main/resources/db/migration/V<n>__<name>.sql` (next number after the highest) and a matching changeSet at the end of `db/changelog/db.changelog-master.yaml`. Never edit an applied migration.
- **Auth**: Keycloak is the source of truth for logins, passwords, roles and `email_verified`. The SPA never talks to Keycloak: `/auth/*` (`AuthController`) does password-grant login and keeps tokens in httpOnly cookies. `JwtFilter` skips `/auth/**`, so authenticated endpoints must live under `/api/**`. The local `users` row is synced from the JWT on each request (`KeycloakPrincipalService.syncUser`).
- **Errors**: services throw `IllegalArgumentException` with a fixed message; `GlobalExceptionHandler` maps it to `{code, message}` and an HTTP status. The frontend switches on `code`.
- **Rate limits**: add a `Rule` to `RateLimitFilter.RULES` for any new public or abusable endpoint.
- **Email**: build messages in `EmailService` from `messages*.properties` keys (en, fr, tr); `MailDispatcher` sends asynchronously. Nothing is sent unless `APP_MAIL_ENABLED=true`.
- **i18n**: every user-visible string goes in `frontend/src/assets/i18n/{en,fr,tr}.json` and `backend/src/main/resources/messages{,_fr,_tr}.properties`. Keep all three languages in step, with proper French and Turkish accents.
- **Config**: new settings go in `application.yml` as `${ENV_VAR:default}`, documented in `.env.*.example` and README §7. The `prod` profile has no defaults for secrets.
- **Tests**: integration tests extend `support/IntegrationTest` (real PostgreSQL); mock `MailDispatcher`, `JwtDecoder` and `KeycloakAdminService` with `@MockBean`. Add a test for each new backend flow.
- Comments explain *why*, in English.

## Branches and deploys

`develop` → DEV automatically; `release/YYYY.MM.DD` → UAT; `master` → PROD after the Jenkins approval. Work on `develop`; never push to `master` without being asked. Back up the PROD database before a PROD deploy (README §9).

## Do not commit

`.env*` files (except the `*.example` ones), database dumps (`*.sql` at the root, `*.dump`), anything under `uploads/`.
