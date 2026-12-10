# SlotSnap

Sports court and class booking platform. Backend: Java 21, Spring Boot 3, PostgreSQL 16, Flyway.
Web client: React, TypeScript, Vite, Tailwind and React Query. The Expo mobile app is planned.

## What works now

- Registration, login, refresh-token rotation, lockout and rate limiting.
- Facilities, courts, trainers and classes with a public catalogue API.
- Court, personal-training and class bookings with a 10-minute payment hold.
- Payments through a deterministic `FakeGateway` (default) or Razorpay test mode, with
  signature verification, idempotent initiation, refunds, reconciliation and a PDF GST-style receipt.
- FIFO waitlist with positions and 15-minute promotion holds.
- Memberships (Basic/Premium/Elite) with editable benefits, credits, pro-rated upgrades.
- Notifications (in-app + SMTP + Expo push) driven by domain events.
- Admin dashboard queries, CSV export, audit log, tier editing, outbox and dead-letter monitor.
- Transactional outbox with `FOR UPDATE SKIP LOCKED`, backoff and dead letters.

## Quick start with Docker (one command)

Requirements: Docker with the Compose plugin.

```bash
make up
```

That builds the API image and starts PostgreSQL 16, MailHog and the API, then waits until
`http://127.0.0.1:8080/actuator/health` reports `UP`. MailHog shows every sent email at
`http://127.0.0.1:8025`. Demo data is seeded by default (`APP_SEED=true`).

| Command | What it does |
| --- | --- |
| `make up` | Build images, start the stack, wait for health |
| `make smoke` | Run the end-to-end smoke test |
| `make logs` | Follow container logs |
| `make down` | Stop the containers, keep the data |
| `make clean` | Stop the containers and delete the database volume |
| `make test` | Unit tests (no database) |
| `make verify` | Unit tests, integration tests and the coverage and format gates |

Docker Compose alone works too: `docker compose up -d --build`. Every setting in
`docker-compose.yml` has a default and can be overridden from the shell or a `.env` file
(`DB_PORT`, `API_PORT`, `SMTP_PORT`, `MAILHOG_UI_PORT`, `APP_SEED`, `PAYMENT_GATEWAY`, `JWT_SECRET`).

## Quick start (local, no Docker)

Requirements: Windows with PowerShell and Git Bash, JDK 21 and Maven in `.tools/`
(see `scripts/bootstrap-tools.ps1`).

```bash
# 1. Start the project-local PostgreSQL 16 on 127.0.0.1:5540
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/pg-start.ps1

# 2. Build and run the API with demo data
cd backend
mvn -DskipTests package
APP_SEED=true EMAIL_ENABLED=false java -jar target/slotsnap-backend-1.0.0.jar
```

The API listens on `http://127.0.0.1:8080`. Swagger UI: `/swagger-ui.html`.
Flyway applies `V1__initial_schema.sql` on first start.

### Demo accounts

| Role | Email | Password |
| --- | --- | --- |
| Member (Elite) | priya@slotsnap.local | Member@12345 |
| Member (Premium) | arjun@slotsnap.local | Member@12345 |
| Member (Basic) | meera@slotsnap.local | Member@12345 |
| Trainer | trainer@slotsnap.local | Trainer@12345 |
| Admin | admin@slotsnap.local | Admin@12345 |

### Smoke test

With the API running and seeded:

```bash
bash scripts/smoke-test.sh
```

It checks the public catalogue, login, a court booking, payment confirmation, the PDF receipt,
class enrolment and the first waitlist position.

## Web client

The web client lives in `web/` and talks to the API on port 8080.

```bash
# with the API already running (see above)
cd web
npm install
npm run dev        # http://127.0.0.1:5173, /api is proxied to 8080
```

| Page | What it does |
| --- | --- |
| `/` | Court catalogue with sport and search filters |
| `/courts/:id` | Live slot grid, price breakdown, booking and payment |
| `/classes` | Classes for the next 7 days, join a seat or the waitlist |
| `/bookings` | Pay a hold, cancel with a refund quote, download the PDF receipt |
| `/waitlist` | Positions, promotion holds and class-start countdowns |
| `/membership` | Plan, credits, plan comparison and saved card |
| `/notifications` | In-app inbox with read state |
| `/profile` | Phone and email/push preferences |
| `/admin` | KPIs, revenue, utilisation, peak hours, bookings, tiers, pricing, audit, outbox |

`npm run build` type-checks and builds into `web/dist`. The client uses the same session for
live updates: `/api/stream` sends availability and personal events, and those events refresh the
open screens.

## Put it online so everyone can use it

The root `Dockerfile` builds the web client, puts it inside the Spring Boot jar and serves the pages
and the API from one port. `render.yaml` describes the same thing for Render: one free web service
and one free PostgreSQL 16 database.

1. Push this repository to GitHub.
2. Sign in to <https://render.com> with the GitHub account.
3. Choose **New > Blueprint**, pick the repository and press **Apply**.
4. Wait for the first build. Render prints the public address, for example
   `https://slotsnap.onrender.com`. Every page and the API answer on it. Log in with the demo
   accounts above.

Render fills `DATABASE_URL` from the database, generates `JWT_SECRET` and starts the demo seed
(`APP_SEED=true`).

What the free plan means:

- The service sleeps after 15 minutes without traffic, so the first visit after a pause takes about
  a minute to load.
- The free database is deleted after 30 days. Set `plan: starter` in `render.yaml` for an always-on
  service and a database that stays.
- `EMAIL_ENABLED=false` on the public host, so no email is sent. The in-app inbox still works.
- The public demo uses `PAYMENT_GATEWAY=FAKE`. Add `RAZORPAY_KEY_ID` and `RAZORPAY_KEY_SECRET` for
  the Razorpay test mode, and rebuild the client with `VITE_RAZORPAY_KEY_ID` to show its window.

Any other host that runs a Dockerfile works too: the image listens on port 8080 and needs
`DATABASE_URL` (or `DB_URL`, `DB_USER`, `DB_PASSWORD`) and `JWT_SECRET`.

### Vercel

Live site: <https://slotsnap-iota.vercel.app>

Vercel runs HTTP servers from a Dockerfile as a container function, so the same root `Dockerfile`
deploys there. `vercel.json` declares one container service (`slotsnap`) and sends all traffic to it.
The Vercel project needs these settings:

| Setting | Value | Why |
| --- | --- | --- |
| `PORT` | `8080` | Vercel sends traffic to port 80 unless `PORT` says otherwise |
| `SERVER_PORT` | `8080` | The port the app listens on |
| `DATABASE_URL` | the Postgres URL | The container keeps no data, so the database is outside it |

Use `APP_SEED=true`, `EMAIL_ENABLED=false`, `PAYMENT_GATEWAY=FAKE` and a generated `JWT_SECRET` for
a public demo. The PostgreSQL integration from the Vercel Marketplace gives `DATABASE_URL`.

```bash
npx vercel login
npx vercel env add PORT production        # 8080
npx vercel env add SERVER_PORT production # 8080
npx vercel env add DATABASE_URL production
npx vercel env add JWT_SECRET production
npx vercel env add APP_SEED production    # true
npx vercel deploy --prod
```

The container starts the JVM on the first request after it has been idle, so that visit takes about
a minute. Vercel keeps the container warm for five minutes of traffic.

### One process on this machine

```bash
cd web && npm run build
cd ../backend && mvn -DskipTests package
APP_SEED=true EMAIL_ENABLED=false java -jar target/slotsnap-backend-1.0.0.jar
# open http://127.0.0.1:8080
```

The jar picks up `web/dist` on the next `mvn package`. Page routes such as `/bookings` fall back to
`index.html`; API, actuator and Swagger paths keep their own answers.

## Configuration

All settings live in `backend/src/main/resources/application.yml` and can be overridden with
environment variables: `DB_URL`, `DB_USER`, `DB_PASSWORD`, `SERVER_PORT`, `JWT_SECRET`,
`PAYMENT_GATEWAY` (`FAKE` or `RAZORPAY`), `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`,
`RAZORPAY_WEBHOOK_SECRET`, `SMTP_HOST`, `SMTP_PORT`, `EMAIL_ENABLED`, `APP_SEED`, `JOBS_ENABLED`.

The payment gateway is chosen at startup: Razorpay when the key id and secret are set, otherwise the
Fake gateway. With Razorpay, membership purchase needs a saved payment method (documented in
`docs/DECISIONS.md`).

## Tests

```bash
cd backend
mvn test           # unit tests (domain, pricing properties, contracts, architecture)
```

Unit tests do not need a database. `mvn verify` runs the unit tests, the integration tests (`*IT`),
the JaCoCo domain coverage gate and the format check.

The integration tests need a real PostgreSQL 16 because they check database guarantees. They use
Testcontainers when Docker is available (the CI path). Without Docker they use a local cluster on
port 5540 (`scripts/pg-start.ps1`) and create the `slotsnap_test` database on first run; set
`TEST_DB_URL`, `TEST_DB_USER` and `TEST_DB_PASSWORD` to point them somewhere else.

| Test class | What it proves |
| --- | --- |
| `ClassJoinConcurrencyIT` | 100 simultaneous HTTP joins on a one-seat class give exactly one enrolment and waitlist positions 1..99, with no 5xx |
| `OutboxRelayIT` | A rolled-back transaction leaves no outbox row; a committed event is published after a restart; a duplicate delivery is applied once; two relays never deliver the same event twice |
| `RazorpayWebhookIT` | A captured webhook confirms the booking once and a replay changes nothing; a second event id does not double-confirm; a wrong signature returns 401 and stores nothing |

## Continuous integration

`.github/workflows/ci.yml` runs three jobs on every push and pull request:

1. **Unit tests**: `mvn test`.
2. **Integration tests**: `mvn verify` (failsafe `*IT` classes, coverage and format gates).
3. **Docker stack smoke test**: `docker compose up`, wait for health, then `scripts/smoke-test.sh`.

## Status

This repository contains the backend, the React web client, the demo seed, the Docker stack, CI and
the integration test suite. The Expo mobile client and the diagram and API documents are not built
yet. `docs/TRACEABILITY.md` lists every requirement with its current state.
