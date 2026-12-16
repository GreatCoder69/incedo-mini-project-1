# Phase 4 acceptance checklist

Open http://127.0.0.1:8080. If needed, start the app from the project folder with `powershell -ExecutionPolicy Bypass -File .\scripts\Start-Local.ps1`. To rebuild first, run `Stop-Local.ps1` and then `Start-Local.ps1 -Rebuild` using the same PowerShell invocation.

Sign in as `admin@northstar.demo` with the local demo password `Northstar!2026`. Open **Reports → Monthly interest**. The first local Phase 4 launch creates a separate **Interest Demo** customer with a ₹10,000.00 deposit dated in the previous month. The automatic catch-up runs after startup. It may already have posted the credit when you open Reports.

| Check | What to do | Expected result |
| --- | --- | --- |
| Historical example | View the most recent completed month and find **Interest Demo**. If the check happens after a month rollover, select the month of the sample deposit in its statement. | An annual rate of **3%**, a closing balance basis of **₹10,000.00**, and **₹25.00** credited. `₹10,000 × 0.03 ÷ 12 = ₹25.00`. Recent runs show **Automatic** if catch-up posted it. |
| Safe rerun | Select **Run interest for** that month and confirm. Refresh or repeat once more. | The completed run shows **0 new credits** after all eligible accounts for the month have been processed. The sample row and reference stay unchanged. |
| Ledger credit | Sign out and sign in as `interest@northstar.demo` with the same local demo password. Open Savings and filter its statement to **Interest**. | The initial claim for the sample month appears as one **₹25.00** credit. The account balance is **₹10,025.00** before any later months accumulate or you transact on it. |
| Period and role checks | Try the current month in the admin month picker. As the customer, also visit `/admin/reports` directly. | The current month is unavailable for processing, and the customer is redirected to the dashboard. |
| Volume report | As admin, open **Reports → Top accounts**. Set **Top N** to `1` for a range with activity, then try a range with no activity. | One ranked row for the first range. A clear empty state for the second. Ranks follow transaction count, with monetary throughput shown separately. |
| Sample in the volume report | Set the volume dates to the sample deposit's month. Increase N if necessary and find the Interest Demo account. | The sample has **1 transaction** and **₹10,000.00** throughput in that month. Savings interest credits are excluded from volume. Transfers count once for each affected account. |

Eligibility, rounding at half a paise, freeze and unfreeze deferral, closed accounts, interrupted runs, and transfer-side ranking are tested with separate historical fixtures. Newly opened accounts cannot create an eligible historical month through the normal customer UI.

Run `powershell -ExecutionPolicy Bypass -File .\scripts\Test-Local.ps1` for the automated suite. It uses its own database, disables automatic interest on the test server, and exercises manual runs and the catch-up operation with controlled data.

The report SQL is under `backend/src/main/resources/sql`. [SQL query notes and parameters](sql-reports.md).

Reply **Phase 4 passed** or tell me which check failed and what you saw. Phase 5 covers the hosting and handover checks.
