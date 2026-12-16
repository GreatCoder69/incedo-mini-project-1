# Phase 1 acceptance checkpoint

Scope: local identity, database, account overview and administration foundation. **Do not start Phase 2 until the user has reviewed this checkpoint.**

## Start

Run `powershell -ExecutionPolicy Bypass -File .\scripts\Start-Local.ps1` from the project folder. Open http://127.0.0.1:8080. Use local password `Northstar!2026` for each account below.

| Check | Steps | Expected result |
| --- | --- | --- |
| Login validation | Submit empty fields; then enter an incorrect password | Field errors; incorrect password produces a clear error without signing in |
| Customer login | Sign in as `aarav@northstar.demo` | Greeting for Aarav; 2 accounts; total INR 0.00 |
| Account overview | Inspect savings/current cards | Savings ending 0001 and current ending 0002; both Active and zero balance |
| Details | Open each account | Correct full account number/type/currency/status; no transaction buttons pretending to work |
| Refresh | Refresh dashboard and account-detail URL | Page still works; account data remains visible while session is valid |
| Logout | Sign out; enter `/dashboard` directly | Login screen; protected account data unavailable |
| Second customer | Sign in as `isha@northstar.demo` | Only one account, ending 0003 |
| Ownership protection | While signed in as Isha, visit `/accounts/aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa` | Account not found; Aarav's details are not exposed |
| Customer/admin separation | While signed in as customer, visit `/admin` | Returns to customer dashboard; admin API is denied |
| Admin | Sign in as `admin@northstar.demo` | 2 customers, 3 accounts, 3 active accounts |
| Admin/customer separation | While signed in as admin, visit `/dashboard` | Returns to admin overview |
| Styling and responsive UI | Check the full desktop window, then use browser device emulation at about 390 px | Dark navigation, styled forms and account cards are visible. At phone width, cards stack and the page does not scroll sideways. Sign-out remains usable. |
| Persistence | Stop services using `Stop-Local.ps1`, start again, then log in | Same three seeded accounts, identifiers and balances; no duplicates |

All balances are intentionally zero. Transactions and onboarding are Phase 2. Do not edit database balances to test deposits.

## Automatic checks

`Test-Local.ps1` runs backend tests in `northstar_test` and browser tests against the running app. Tests cover unauthenticated access, CSRF, wrong passwords, role/ownership restrictions, logout, database constraints and desktop/mobile journeys.

`powershell -ExecutionPolicy Bypass -File .\scripts\Test-Restart.ps1` stops and restarts both local services, compares the account records including creation timestamps, and leaves the application running. Sign in again after this check.

## Report back

Reply with:

- PASS or FAIL for login, dashboard/details, second-customer isolation, admin, refresh/logout, restart persistence, and mobile layout.
- Any exact error text and the action that caused it.
- Any UI changes you want before the next phase.

No cloud hosting has been attempted. This checkpoint intentionally uses the local URL because the user requested local completion first.
