# Northstar Banking

Java + Angular banking capstone. **Current checkpoint: Phase 5 — release and hosting setup.**

This is an educational application with synthetic data. No real money or payment integrations.

## Run locally on Windows

Prerequisites: JDK 21 or newer, Node.js 22.12+ or 24 LTS, PowerShell, internet for the first dependency download. No system PostgreSQL installation is needed.

From the project directory:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\Start-Local.ps1
```

Open **http://127.0.0.1:8080**. The first run builds the application and downloads project-local PostgreSQL. Subsequent starts reuse the build and database. Use `-Rebuild` after code changes; stop an existing app first.

| Role | Email | Local demo password |
| --- | --- | --- |
| Customer (two accounts) | aarav@northstar.demo | Northstar!2026 |
| Customer (one account) | isha@northstar.demo | Northstar!2026 |
| Administrator | admin@northstar.demo | Northstar!2026 |
| Historical savings interest example | interest@northstar.demo | Northstar!2026 |

These credentials are for local synthetic data only. Set a different `DEMO_PASSWORD` for a public deployment. Seeding never resets existing passwords or account balances.

Stop without deleting data:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\Stop-Local.ps1
```

Rebuild and test:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\Build-Local.ps1
powershell -ExecutionPolicy Bypass -File .\scripts\Test-Local.ps1
```

Stop the review application before rebuilding. The test script uses `northstar_test` and a temporary web server on port 8081, separate from the review data on port 8080. Browser tests use installed Chrome on Windows, or Playwright Chromium in CI. For another environment run `npx playwright install chromium` inside `frontend` first.

## Available now

- Customer/admin login, logout, session expiry and backend role checks.
- Customer account list and detail, ownership checks, precise decimal balances.
- Live admin summary, searchable customer and account directories, account details and status history.
- Freeze and unfreeze active and frozen accounts respectively, and close active accounts with a zero balance.
- PostgreSQL constraints, Flyway migrations and idempotent demo seeding.
- Responsive Angular UI, error/loading states and direct-link refresh support.
- API/security/database tests and desktop/mobile browser tests.
- Local scripts, Docker build definition, Render configuration and CI definition.
- Customer registration, opening savings and current accounts, and simulated deposits, withdrawals, and transfers with receipts.
- Transaction ledger in PostgreSQL, protected against overdrafts and duplicate submissions.
- Account statements with inclusive IST date filters, transaction type filters, and paginated running balances.
- Automatic monthly savings interest with catch-up, a safe manual run, and a monthly interest report.
- Top-N accounts by posted transaction count, with separate monetary throughput.

The release config uses Vercel for Angular, Render for Spring Boot, and Neon for PostgreSQL. See the [deployment guide](docs/deployment.md) to supply provider settings and publish one link.

## Stack

Java release target 21; Spring Boot 4.2.0; Maven Wrapper 3.9.9; PostgreSQL 17.12 locally; Angular 21.2.27; Angular CLI/build 21.2.32; Material/CDK 21.2.14; TypeScript 5.9.3; RxJS 7.8.2; springdoc 3.2.1; Playwright 1.58.2. Dependency versions are committed in the POM and npm lockfile. Node 24 and Java 21 are selected in Docker/CI.

## Project layout

- `backend/` — Spring application, migrations and integration tests.
- `frontend/` — Angular app and Playwright tests.
- `scripts/` — local database/start/build/test helpers.
- `docs/` — architecture, scope, deployment and phase acceptance.
- `backend/src/main/resources/sql/` — SQL used by the statements and admin reports.
- `.local/` — ignored database files, generated local credentials and logs. Do not commit or delete this directory if you want to retain data.

Local services bind only to `127.0.0.1`: application port 8080, database port 55432. Local HTTP deliberately uses a non-Secure session cookie; public hosting defaults to HTTPS-only Secure cookies.

## Troubleshooting

- Startup failure: inspect `.local/app.log`, `.local/app-error.log`, and `.local/postgres.log`.
- Port occupied: stop the existing project using `Stop-Local.ps1`; do not terminate an unknown process.
- After an application restart, sign in again. Financial/account records remain in PostgreSQL; login sessions are in memory.
- First-time downloads require internet. Maven and npm may need normal filesystem/network access on managed computers.
- Docker Desktop is not required for local Phase 1. The Docker deployment definition needs validation when a Docker-capable environment is available.
- Database files are currently inside a OneDrive-backed workspace. Do not open the same database on two machines or treat OneDrive synchronization as a database backup. For ongoing use, move database storage outside synchronization or use Neon.

Start with [the Phase 5 release checklist](docs/phase-5-acceptance.md).
