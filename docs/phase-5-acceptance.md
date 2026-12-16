# Phase 5 release checklist

## Local check with placeholders

1. Keep `.env` at its placeholders and use `powershell -ExecutionPolicy Bypass -File .\scripts\Start-Local.ps1` from the project folder.
2. Open http://127.0.0.1:8080 and sign in. Verify a customer dashboard and account statement. Open **Reports** as admin and verify the monthly interest example and top accounts.
3. For a clean build, run `Stop-Local.ps1` and `Start-Local.ps1 -Rebuild` using the same PowerShell invocation. `Test-Local.ps1` runs the backend and browser suites on the test database. `npm run test:hosting` from `frontend` checks the Vercel configuration without cloud credentials.

## Hosted acceptance

Follow the [deployment guide](deployment.md) to supply the Neon and Render settings, push the repository, and connect Vercel.

| Check | Expected result |
| --- | --- |
| Open the Vercel production URL in a private browser | Northstar loads and `/api/v1/system` on the same origin returns Phase 5 JSON. |
| Sign in as a customer, then refresh an account detail URL | The browser stays on the Vercel domain. The session works after refresh and the statement renders. |
| Move demo money | Deposit and transfer a small amount. Both balances and statement entries update with the same transfer reference. Sign-out returns you to sign-in. |
| Verify roles | A customer is redirected out of `/admin/reports`. The separate admin password works and the Reports page shows monthly interest and top accounts. |
| Verify persistence | Restart or redeploy Render, sign in again through Vercel, and confirm the same transaction reference and balances remain. |
| Verify the share link | Open the stable production URL in another browser or device. Confirm the reviewer can reach sign-in without provider access. |

## Short evaluation demo

1. Start with the public Vercel link. Register a fictional customer and open Savings and Current accounts.
2. Deposit ₹1,000.50, withdraw ₹100.25, and transfer ₹300.10 from Savings to Current. Show the receipt and the running balance.
3. Attempt an overdraft and confirm both balances remain unchanged.
4. Use the admin login to find the new customer, freeze the savings account, demonstrate a declined transfer, and unfreeze it with a recorded reason.
5. Open Reports and show the sample interest calculation. Run the same completed month again and show zero new credits. Show the top-account ranking and explain the volume count.
