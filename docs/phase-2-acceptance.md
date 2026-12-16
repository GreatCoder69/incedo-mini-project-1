# Phase 2 acceptance checklist

## Start the local application

If the updated application is already running, open http://127.0.0.1:8080. To rebuild and launch it from the project folder:

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\Stop-Local.ps1
powershell -ExecutionPolicy Bypass -File .\scripts\Start-Local.ps1 -Rebuild
```

## Verify through the browser

| Check | Steps | Expected result |
| --- | --- | --- |
| Registration | Sign out if needed. Choose **Create a customer profile**. Use `Phase Two Reviewer`, a fresh fictional email such as `reviewer-phase2@example.test`, and a new demo password of at least 12 characters. | The app confirms creation and returns to sign-in. Your new login opens an empty dashboard. |
| Duplicate email | Try registering again with the same email before signing back in. | The app declines the duplicate. The original credentials still work. |
| Open both account types | Sign in as your new customer. Choose **Open account**, select Savings, and confirm. Repeat with Current. | Two active accounts, each at ₹0.00, with different account numbers. Open the Current card and note its full number. |
| Deposit | Open Savings. Choose Deposit, enter `1000.50`, review, and confirm. | A deposit receipt with a reference and a balance of ₹1,000.50. |
| Withdraw | Choose Withdraw, enter `100.25`, review, and confirm. | A withdrawal receipt and a balance of ₹900.25. |
| Reject an overdraft | Try withdrawing `901.00`. | “Insufficient funds” and the savings balance remains ₹900.25. |
| Reject bad inputs | Try `0`, `-1`, `1.001` or `100000.01`, then try transferring to the savings account's own number. | The app prevents each operation and balances remain unchanged. |
| Transfer | Transfer `300.10` from Savings to the Current account number. Verify the review and confirm. | Savings shows ₹600.15, Current shows ₹300.10, and the dashboard total remains ₹900.25. The transfer receipt shows the reference, destination, and amount. |
| Persist | Refresh the account page. Then stop and start the app without `-Rebuild` and sign back in. | The new customer and both account numbers still exist, and both balances are unchanged. Expect to sign in again after restart. |
| Role separation | Sign out and sign in as `admin@northstar.demo` using the local password `Northstar!2026`. Then visit `/dashboard`. | The app keeps you in Administration. The summary reflects the new customer and accounts. |
| Phone layout | Try the account detail and transaction review in browser device mode. | The form and receipt fit, and buttons remain usable without sideways scrolling. |

## Run the automated checks

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\Test-Local.ps1
```

The suite uses a separate database to verify role restrictions, transfer ledger entries, reconciliation, overdraft prevention, same-key replay, opposite-direction transfers, and desktop and mobile browser flows. The browser suite simulates a committed transaction with a lost response and verifies that retry after refresh yields the original reference and one debit or credit. You do not need to simulate a network outage manually.

If you see a pending transaction, **Retry same transaction** reuses the original request key. A lost response can mean the original request reached the server. The browser remembers the pending request in the same tab when session storage is available.

Reply **Phase 2 passed**, or share the failing check and the result you saw. Statements and admin account management start after this review.
