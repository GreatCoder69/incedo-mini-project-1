# Phase 3 acceptance checklist

Open http://127.0.0.1:8080. If the app needs to be started, run `powershell -ExecutionPolicy Bypass -File .\scripts\Start-Local.ps1` from the project folder. To rebuild first, stop the app using `Stop-Local.ps1`, then use `Start-Local.ps1 -Rebuild`.

Sign in with the customer created in Phase 2. Open one fresh savings and one fresh current account at ₹0.00. Note their full account numbers. You can use a second browser profile for the local admin (`admin@northstar.demo` / `Northstar!2026`) to switch between customer and admin views easily.

| Check | Steps | Expected result |
| --- | --- | --- |
| Statement entries | Deposit ₹1,000.50 into Savings, withdraw ₹100.25, then transfer ₹300.10 from Savings to Current. Open each account's statement. | Savings shows newest first: transfer out with running balance ₹600.15, withdrawal with ₹900.25, and deposit with ₹1,000.50. Current shows a ₹300.10 transfer in. Both sides share the same reference. |
| Filtering | On Savings select **Withdrawals**, set both dates to today's IST date, and apply. | Only the ₹100.25 debit appears. Its running balance stays ₹900.25. The day summary is ₹0.00 opening and ₹600.15 closing because it includes every transaction type. Try a date with no activity for the empty state. |
| Pagination | Clear filters. Make eight more ₹1.00 deposits to Savings. Go to the next statement page. | Page 1 shows 10 of 11 entries and ₹608.15 closing. Page 2 shows the original deposit with running balance ₹1,000.50. Previous returns to page 1. |
| Admin directory | In the admin panel search by your customer's name or email, choose **View accounts**, and open **Manage** on the correct account. Also try searching by account number from the Accounts view. | The account belongs to the selected customer and shows the right type, status and balance. The customer role cannot use the admin page. |
| Freeze | Freeze Savings. Leave Reason empty first, then enter `Phase 3 review` and confirm. | Blank reason cannot be submitted. The account displays **FROZEN**, and status history records the reason, administrator and time. The Frozen directory filter includes it. |
| Block money movements | From Current try to transfer ₹1 to frozen Savings. Refresh Savings in the customer view. | The transfer is rejected with no balance change. The Savings statement remains visible. |
| Unfreeze | Unfreeze Savings with a reason. Refresh the customer view and try a ₹1 transfer from Current to Savings. | The status returns to **ACTIVE**, the history records both changes, and the transfer succeeds. Skip this extra transfer if you want the exact Current balance from the initial setup. |
| Close at zero | In the admin view find Current. Verify closure is disabled while funded. In the customer view withdraw Current's full remaining balance. Refresh the admin detail, choose **Close account**, and confirm with a reason. | The account becomes **CLOSED**, with an audit entry and no reopen action. Its old statement and zero closing balance remain available in the customer view. |
| Verify after restart | Run `Stop-Local.ps1` and then `Start-Local.ps1`, sign in again, and revisit Current and its statement. | The account is still closed, its ledger entries still appear, and the admin detail still shows the closure reason. |

Statement pagination holds the same ledger snapshot while you move between pages. **Refresh statement** or applying filters loads the latest entries. Money movements need active accounts. Closing requires an active account with exactly zero balance, so a frozen account has to be unfrozen before it can close.

## Automated verification

Run `powershell -ExecutionPolicy Bypass -File .\scripts\Test-Local.ps1` to validate against the separate test database. Checks include the IST midnight boundary, tied timestamps, filters and pagination, account ownership, admin authorization, failed and successful status changes, audit details, and a concurrent closure/deposit race. Desktop and mobile browser tests cover the statement and admin workflows.

Reply **Phase 3 passed** or share the failing check and what you saw. Phase 4 adds interest processing and reporting.
