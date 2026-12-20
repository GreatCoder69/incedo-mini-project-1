# InceVault architecture

## Application structure

Locally, Spring Boot serves Angular and the REST API from one origin. On the hosted demo, Vercel serves Angular and forwards `/api/v1` requests to Spring Boot on Render. PostgreSQL stores account records in both environments. The backend includes identity, accounts, transactions, statements, administration, interest, reporting, and opt-in demo data.

```mermaid
flowchart LR
    Browser[Angular in browser] -->|Local| App[Spring Boot REST]
    Browser -->|Hosted| Vercel[Vercel]
    Vercel -->|API requests| App
    App -->|JDBC| DB[(PostgreSQL)]
    App --> Security[Spring Security sessions + CSRF]
    App --> Migrations[Flyway migrations]
```

## Identity and authorization

Spring Security authenticates BCrypt hashes. Browser sessions use HttpOnly cookies with SameSite=Lax; Secure defaults to true outside local startup scripts. The SPA obtains a session-backed CSRF token, submits it for mutations, and refreshes it after login. Tokens and passwords are not persisted in browser storage. Login rotates session identity; logout invalidates the session.

The backend checks both role and account ownership. Customers can read only owned accounts. Missing accounts and other customers' accounts both return 404. Admin summary requires ADMIN; a client-side route guard is only a UX aid. Account details and user information are returned as DTOs, never entities/password hashes.

Login attempts are limited to 20 per minute per immediate remote address in bounded, expiring in-memory state. This is a local/single-instance safeguard, not a distributed edge rate limiter. A hosted proxy configuration must be reviewed before deployment; arbitrary forwarded IP headers are not trusted.

## Data model

```mermaid
erDiagram
    APP_USER ||--o| CUSTOMER : has
    CUSTOMER ||--o{ ACCOUNT : owns
    APP_USER {
        uuid id PK
        string email UK
        string password_hash
        string display_name
        string role
        boolean enabled
    }
    CUSTOMER {
        uuid id PK
        uuid user_id FK
    }
    ACCOUNT {
        uuid id PK
        uuid customer_id FK
        string account_number UK
        string account_type
        string status
        decimal balance
        bigint version
    }
```

`V1` creates identity and account tables. Balances use NUMERIC(19,2), are constrained to be nonnegative, and closed accounts must have zero balance. Currency is INR. API balances are decimal strings. UI aggregation uses integer paise via BigInt; the server remains authoritative for all later money movement. Database timestamps use TIMESTAMPTZ; business dates display in Asia/Kolkata.

## Migration and fixtures

Flyway owns schema changes; Hibernate only validates. Never edit an applied migration—add V2 onward. Demo seeding is disabled by default, requires an explicit password and inserts missing fixtures only. It does not reset existing balances or credentials. All initial account balances are zero, so no unrecorded opening funds are introduced before the ledger exists.

## Delivery

Local PostgreSQL is project-local, persistent, loopback-only and accessed through a nonsuperuser application role. Tests use a separate database. The local Java installation is allowed to be newer than the Java 21 bytecode target; Docker and CI select Java 21. A multistage Docker build combines Angular with Spring Boot. Runtime container uses a nonroot user.

GitHub Actions is prepared to build the UI, test against PostgreSQL 17, package the app, and run browser tests. The workflow is not claimed to have run remotely until a GitHub repository exists. Docker cannot be validated locally without a Docker engine.

## Future financial rules retained

- Deposits, withdrawals and transfers: positive two-decimal INR amounts, demo maximum INR 100,000 per operation, no overdraft.
- Atomic transfer, consistent row-lock order, idempotency with request-payload checks, immutable account entries and reconciliation.
- Frozen accounts block customer money movements; closed accounts retain history and cannot reopen.
- Monthly savings interest: 3% annual demo rate / 12 on prior month closing balance; HALF_UP; opening before the period begins; duplicate-safe account/month results; deferred frozen accounts; closed accounts skipped with reasons. Rates and calculation basis saved per result.
- Scheduled interest is checked while awake, with startup catch-up and admin trigger on free hosting. No claim of midnight execution on a sleeping server.

These are agreed implementation defaults, not completed Phase 1 features or real-bank policy.

## Phase 2 implementation

Registration creates the customer and its login in one database transaction. Account numbers come from a PostgreSQL sequence and accounts open with a zero balance. The account type, ownership and status live in the existing account table.

`V2` adds `bank_transaction` and `account_entry`. A single PostgreSQL transaction claims the request key, locks the affected accounts in UUID order, validates and updates the balances, and appends the ledger entries. The unique key is scoped to the registered user. A successful retry returns the original receipt, including the balance at posting time. A failed validation rolls back the key claim. Transfer debits and credits share a transaction reference. The per-account entry index supports the statements planned for Phase 3.

Transaction bounds are ₹0.01 through ₹1,00,000 with up to two decimal places. Clients submit amounts as decimal strings. The server uses `BigDecimal` and PostgreSQL `NUMERIC`. Browser review and receipt amounts are separate from the live account balance, which is fetched after a successful post or replay.

## Phase 3 implementation

The customer statement query checks account ownership and computes a windowed sum over every visible ledger entry in account entry order. The query applies date and transaction type filters after that calculation. Page navigation reuses the highest visible entry ID as a snapshot boundary. The opening balance includes every entry before the start date, and the closing balance includes every entry through the end date. The type filter only affects displayed rows. Dates are inclusive in Asia/Kolkata, and transfers appear as debits or credits under their shared reference.

The admin directory returns bounded pages of customers and their account counts, or accounts filtered by customer, search term and status. Status changes use the same row lock as money movements. Only active accounts can freeze or close, closure requires a zero balance, and only frozen accounts can unfreeze. `V3` records the administrator, transition, reason and timestamp in the same commit as the status update. Closure preserves account ownership, transaction history and audit history.

## Phase 4 implementation

The interest worker checks for completed months on startup and every five minutes while the service is running. It processes up to twelve outstanding months per pass, oldest first, and skips future and current months. Administrators can also run a completed month. During a restart or hosting sleep, due months stay pending until the next pass. The posting date is the actual credit date. Catch-up does not backdate credits or revise a previously used balance basis.

For a completed month, a savings account must have opened before that month began. The basis is the sum of posted ledger entries before the next month’s first midnight in IST. The annual rate is fixed for each month when first processed, defaults to `0.03`, and is configurable through `BANK_INTEREST_ANNUAL_RATE`. The monthly amount is the basis times the annual rate divided by 12, rounded once to paise with `HALF_UP`. A frozen account’s nonzero credit is deferred and a later pass may post it once active. A closed account is skipped, a zero result records no posting, and current accounts are excluded.

`V4` adds period, run, and result records. The worker uses a PostgreSQL transaction-scoped advisory lock to coordinate across instances and compatible per-account row locks for each credit. Each credit and account-period result commit together. A retry skips final results and resumes unfinished work. Once the worker reacquires the advisory lock, it marks any abandoned `RUNNING` attempt as `INTERRUPTED`. Its replacements never duplicate a committed interest credit. The worker holds one connection for the guard and uses another for each account write. Interest ledger rows have a system actor, while manual run records retain the administrator identity.

Local review mode can seed one historical interest example with a genuine ledger entry and a separate user. `DEMO_INTEREST_SAMPLE` defaults to false outside the local start script. Repeated starts do not recreate or reset the sample. The automated suite disables scheduled interest and uses controlled separate fixtures so previous-phase demos are unaffected.
