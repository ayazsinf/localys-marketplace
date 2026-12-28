# Localys Marketplace

A classified-ads marketplace: people publish listings, browse and search them, message sellers, make offers and buy with buyer protection. Every account can both sell and buy; admins moderate listings and users.

Live site: **https://localys.shop**

---

## Contents

1. [Features](#1-features)
2. [Tech stack](#2-tech-stack)
3. [Repository layout](#3-repository-layout)
4. [Environments and addresses](#4-environments-and-addresses)
5. [Running locally](#5-running-locally)
6. [Tests](#6-tests)
7. [Configuration](#7-configuration)
8. [Deployment: develop → UAT → PROD](#8-deployment-develop--uat--prod)
9. [Server operations](#9-server-operations)
10. [Troubleshooting](#10-troubleshooting)
11. [Roles and moderation](#11-roles-and-moderation)

---

## 1. Features

**Listings**
- Create, edit and remove listings with up to 10 photos, category, condition, price, location and delivery options (hand delivery, shipping).
- Listings stay online for 45 days. An expired listing can be **relisted unchanged** from *My listings*; a live one can be **renewed** (moved back to the top) once a week.
- Paid **featured listings** (boost) through Stripe.
- New and edited listings go through **moderation** before they are public (optional auto-approval rules).

**Buying and selling**
- Search with filters (category, price, condition, delivery, area on a map), saved searches with alerts.
- Favorites, price-drop alerts, offers and counter-offers.
- Cart, checkout and **Stripe Connect** payments with a platform commission.
- **Buyer protection**: payment is held until delivery is confirmed; disputes and refunds.
- Parcel tracking links and printable address labels.
- Seller wallet and payouts; public seller profiles and reviews.

**Communication**
- Real-time messaging (WebSocket) with photos, blocking and safety warnings.
- In-app notifications, email notifications and **web push**.

**Platform**
- Accounts with Keycloak; password reset and email confirmation by email link; account closing, data export, user suspension.
- Admin area: pending listings, reports, disputes, users, home page banners, contact inbox.
- Server-side rendering of public pages, SEO tags, sitemap, installable PWA.
- English, French and Turkish.

## 2. Tech stack

| Part | Technology |
|---|---|
| Backend | Java 21, Spring Boot 3.3, Spring Security (OAuth2 resource server), Spring Data JPA, WebSocket/STOMP |
| Database | PostgreSQL, schema managed by **Liquibase** (`backend/src/main/resources/db`) |
| Auth | Keycloak 24 (`localys-realm`; clients `localys-frontend` and `localys-backend`) |
| Frontend | Angular 21 with server-side rendering (Node), PWA service worker |
| Media | Cloudflare R2 (S3 API); older photos are still served from the server's `uploads` folder |
| Payments | Stripe and Stripe Connect |
| Infrastructure | Docker Compose, nginx, Let's Encrypt (certbot), Jenkins |

## 3. Repository layout

```text
backend/                 Spring Boot application
  src/main/resources/
    application*.yml     configuration per profile (local, dev, docker, uat, prod)
    db/changelog/        Liquibase master changelog
    db/migration/        SQL migrations (V1 ... V49)
frontend/                Angular application (browser + SSR server)
keycloak/                realm export used for local development
docker-compose.*.yml     compose files; docker-compose.prod.yml is used on every VPS environment
Jenkinsfile              multibranch pipeline (develop → DEV, release/* → UAT, master → PROD)
Jenkinsfile.promote      manual redeploy job with parameters
local.ps1 / local.cmd    start and stop the local environment on Windows
docs/                    runbook, CI/CD notes, local debugging, Docker cheatsheet
```

## 4. Environments and addresses

| Environment | Git branch | Address | Server folder | Env file |
|---|---|---|---|---|
| **Local** | any | Frontend http://localhost:4200 · Backend http://localhost:8080 · Keycloak http://localhost:8081 | your machine | `.env` |
| **DEV** | `develop` | http://51.255.200.173:18080 | `/opt/localys/localys-marketplace-dev` | `.env.dev` |
| **UAT** | `release/*` | **https://uat.localys.shop** (also http://51.255.200.173:28080) | `/opt/localys/localys-marketplace-uat` | `.env.uat` |
| **PROD** | `master` | **https://localys.shop** | `/opt/localys/localys-marketplace` | `.env.prod` |

Other addresses (all on the same VPS, behind the PROD nginx):

| Service | Address |
|---|---|
| API (PROD) | https://localys.shop/api and https://api.localys.shop |
| Keycloak (PROD) | https://keycloak.localys.shop |
| Jenkins | https://jenkins.localys.shop |
| GitHub | https://github.com/ayazsinf/localys-marketplace |

The PROD nginx container owns ports 80/443 and routes every domain: `uat.localys.shop` is proxied to the UAT stack on port 28080, `jenkins.localys.shop` to Jenkins on the host.

## 5. Running locally

### Prerequisites
- Java 21, Maven, Node.js 22 + npm
- Docker Desktop (for Keycloak and for the tests)

### Start
1. Create `.env` in the repository root (ask a team member for the values; `.env.dev.example` lists the names). Locally the database is the remote dev PostgreSQL given in `.env`.
2. Start everything:

   ```powershell
   .\local.cmd up
   ```

   This starts Keycloak in Docker (`docker-compose.dev-auth.yml`), the backend with the `local` profile and the Angular dev server.

| Command | What it does |
|---|---|
| `.\local.cmd status` | shows what is running |
| `.\local.cmd logs backend` | follows the backend log (`frontend`, `keycloak` also work) |
| `.\local.cmd restart` | restarts all three |
| `.\local.cmd down` | stops everything |

Logs and PID files go to `.local-dev/`. See `docs/local-debug.md` to run the backend from IntelliJ instead.

## 6. Tests

Backend tests are integration tests on a real PostgreSQL started by **Testcontainers**, so Docker must be running.

```powershell
cd backend
mvn test
```

On Windows, if Maven fails with `PKIX path building failed`, use the Windows certificate store:

```powershell
$env:MAVEN_OPTS="-Djavax.net.ssl.trustStoreType=Windows-ROOT"
```

Frontend checks:

```powershell
cd frontend
npx tsc -p tsconfig.app.json --noEmit
npx ng build --configuration production
```

## 7. Configuration

Each server environment reads its own env file (`.env.dev`, `.env.uat`, `.env.prod`) in its server folder. These files are not in Git; `.env.*.example` lists the variables.

**Required: the backend will not start without them** (the `prod` profile has no defaults):

| Variable | Purpose |
|---|---|
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | application database |
| `KEYCLOAK_DB`, `KEYCLOAK_DB_USERNAME`, `KEYCLOAK_DB_PASSWORD`, `KEYCLOAK_ADMIN`, `KEYCLOAK_ADMIN_PASSWORD` | Keycloak and its database |
| `R2_BUCKET`, `R2_ENDPOINT`, `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY`, `R2_PUBLIC_BASE_URL` | photo storage |

**Needed for a feature to work:**

| Variable | Without it |
|---|---|
| `KEYCLOAK_ADMIN_CLIENT_SECRET` | account closing and user suspension fail (secret of the `localys-backend` client in Keycloak → Credentials) |
| `STRIPE_SECRET_KEY`, `STRIPE_WEBHOOK_SECRET` | payments are off / payment confirmations are rejected |
| `APP_MAIL_ENABLED=true` + `SPRING_MAIL_*`, `MAIL_FROM` | no emails are sent: **nobody can reset a forgotten password or confirm their email address** |
| `APP_PUBLIC_URL` | links in emails (password reset, email confirmation, notifications) point to the wrong site |
| `APP_PUSH_VAPID_PUBLIC_KEY`, `APP_PUSH_VAPID_PRIVATE_KEY`, `APP_PUSH_SUBJECT` | web push is off (`npx web-push generate-vapid-keys`) |

Useful optional settings, with their defaults: `APP_LISTINGS_MAX_ACTIVE_DAYS` (45), `APP_MODERATION_AUTO_APPROVAL_ENABLED` (false), `APP_COMMISSION_RATE` (0.05), `APP_BOOST_PRICE` (4.99) and `APP_BOOST_DAYS` (7), `APP_SITE_URL` (https://localys.shop).

## 8. Deployment: develop → UAT → PROD

Jenkins job **`pipe-localys`** (multibranch pipeline, `Jenkinsfile`) is triggered by a GitHub webhook on every push and decides by branch:

| Push to | Jenkins does |
|---|---|
| `develop` | deploys DEV automatically |
| `release/*` | deploys UAT automatically |
| `master` | waits for approval (**"Deploy to PRODUCTION?"**, 30 minutes), then deploys PROD |
| anything else (PRs, feature branches) | nothing |

Each deploy runs in the environment's server folder: `git fetch`, `git clean` (keeps the env files, `nginx`, `certbot`, `uploads`), checkout of the branch, then `docker compose -f docker-compose.prod.yml up -d --build` and an nginx restart.

### Step 1: develop → DEV

```powershell
git switch develop
git pull
# work, commit
git push origin develop
```

Check http://51.255.200.173:18080.

### Step 2: release → UAT

Freeze what is on `develop` into a release branch named after the date:

```powershell
git switch develop
git pull
git switch -c release/YYYY.MM.DD
git push origin release/YYYY.MM.DD
```

UAT updates on its own. Test on https://uat.localys.shop. A fix found during testing goes to `develop` first, then into the release branch:

```powershell
git switch release/YYYY.MM.DD
git merge develop
git push origin release/YYYY.MM.DD
```

### Step 3: master → PROD

1. Back up the PROD database (see [Backups](#backups)).
2. Merge the tested release into `master`, either with a pull request on GitHub or locally:

   ```powershell
   git switch master
   git pull
   git merge --no-ff release/YYYY.MM.DD
   git push origin master
   ```

3. In Jenkins open **pipe-localys → master → the new build** and click **Deploy** within 30 minutes.
4. Check https://localys.shop, log in, open a listing and look at the backend log (see [Logs](#logs)).

### Redeploy without a new commit

Use the job **`pipe-localys-promote`** (`Jenkinsfile.promote`) with **Build with Parameters**:
- `TARGET_ENV=uat`, `SOURCE_BRANCH=release/YYYY.MM.DD`
- `TARGET_ENV=prod`, `SOURCE_BRANCH=master` (asks for approval)

If a push did not start a build (for example while Jenkins was down), open **pipe-localys** and click **Scan Multibranch Pipeline Now**.

## 9. Server operations

Connect with `ssh ubuntu@51.255.200.173`. All environments, Jenkins and the certificates live on this VPS.

### Logs

```bash
docker ps                                                  # every container of every environment
docker logs --tail 200 localys-marketplace-backend-1       # PROD backend
docker logs --tail 200 localys-marketplace-uat-backend-1   # UAT backend
docker logs --tail 200 localys-marketplace-dev-backend-1   # DEV backend
sudo journalctl -u jenkins -n 100                          # Jenkins
```

### Restart one service with a changed env file

```bash
cd /opt/localys/localys-marketplace-uat
sudo APP_ENV_FILE=.env.uat HTTP_PORT=28080 HTTPS_PORT=28443 \
  docker compose --env-file .env.uat -f docker-compose.prod.yml up -d --no-build backend
```

For PROD use the folder `/opt/localys/localys-marketplace`, `.env.prod` and ports 80/443.

### Backups

Backups are kept in `/opt/localys/backups`. Before every PROD deploy:

```bash
ts=$(date +%Y%m%d%H%M%S)
docker exec localys-marketplace-db-1 sh -c 'pg_dump -U "$POSTGRES_USER" -d "$POSTGRES_DB" -Fc' \
  > /opt/localys/backups/prod_appdb_$ts.dump
```

Restore into the PROD database (stop the backend first):

```bash
docker exec -i localys-marketplace-db-1 sh -c 'pg_restore -U "$POSTGRES_USER" -d "$POSTGRES_DB" --clean --if-exists' \
  < /opt/localys/backups/prod_appdb_<timestamp>.dump
```

### nginx

- Config: `/opt/localys/localys-marketplace/nginx/conf.d/localys.conf` (on the server only, not in Git).
- Test and reload without downtime:

  ```bash
  docker exec localys-marketplace-nginx-1 nginx -t && docker exec localys-marketplace-nginx-1 nginx -s reload
  ```

### TLS certificate

- One Let's Encrypt certificate covers `localys.shop`, `www`, `app`, `api`, `keycloak`, `jenkins` and `uat`. Files: `/opt/localys/localys-marketplace/certbot/conf`.
- Renewal runs every day at 03:17 from `/etc/cron.d/localys-certbot` and reloads nginx; log in `/var/log/localys-certbot.log`.
- Adding a domain: add it to the port-80 `server_name` in `localys.conf`, reload nginx, then:

  ```bash
  sudo docker run --rm \
    -v /opt/localys/localys-marketplace/certbot/conf:/etc/letsencrypt \
    -v /opt/localys/localys-marketplace/certbot/www:/var/www/certbot \
    certbot/certbot certonly --webroot -w /var/www/certbot --cert-name localys.shop --expand \
    -d localys.shop -d www.localys.shop -d app.localys.shop -d api.localys.shop \
    -d keycloak.localys.shop -d jenkins.localys.shop -d uat.localys.shop -d <new-domain>
  ```

### Jenkins

- Runs as a system service (`systemctl status jenkins`) and needs **Java 21**, set in `/etc/systemd/system/jenkins.service.d/override.conf` with `JENKINS_JAVA_CMD`.
- It reads the repository with the credential **`localys`** (a GitHub token of `ayazsinf`). The token expires: renew it on GitHub and update it under *Manage Jenkins → Credentials*.

### Photos

New photos go to R2. Photos uploaded before the switch stay in `/opt/localys/localys-marketplace/uploads` and are served by nginx at `/uploads/...`; the folder must stay readable (`755` folders, `644` files).

## 10. Troubleshooting

| Symptom | Cause and fix |
|---|---|
| Backend restarts in a loop, log shows `Could not resolve placeholder 'R2_BUCKET'` (or another name) | the variable is missing from the env file: add it and restart the backend |
| Site opens but nothing loads, no login | the backend is down: read its log |
| Jenkins build fails at once with `Bad credentials` (401) | the GitHub token in the `localys` credential expired |
| Pushes no longer deploy, `jenkins.localys.shop` is down | `systemctl status jenkins`; after an upgrade Jenkins may need a newer Java |
| Photos return 403 | `uploads` folders lost read permission: `sudo find uploads -type d -exec chmod 755 {} +` and `-type f ... 644` |
| `uat.localys.shop` shows a certificate warning | the domain is missing from the certificate or from `localys.conf` |
| Listings disappear from search | they expired (45 days); sellers relist them from *My listings* |
| `git push` from Windows asks which account | the remote must name the user: `git remote set-url origin https://ayazsinf@github.com/ayazsinf/localys-marketplace.git` |

More detail: `docs/deploy-runbook.md`, `docs/ci-cd-release-flow.md`, `docs/local-debug.md`, `docs/docker-cheatsheet.md`.

## 11. Roles and moderation

Two roles only:
- **`ROLE_USER`**: every registered account. Publishes, manages its own listings, buys, messages, makes offers.
- **`ROLE_ADMIN`**: moderation. Approves or rejects listings, handles reports and disputes, manages users, banners and the contact inbox.

Listing lifecycle:
1. A new or edited listing is **pending** (unless auto-approval rules accept it).
2. An admin **approves** or **rejects** it; only approved listings are public.
3. After 45 days it **expires** and leaves the search results; the seller can relist it unchanged.
4. A seller can remove a listing (sold here, sold elsewhere, no longer available); an admin can remove one too.

New roles (support, approver, super admin) are added only when a clear need appears.
