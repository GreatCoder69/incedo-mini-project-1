# InceVault demo recording guide

**Recording order** · Create a customer → open two accounts → move demo funds → verify statements → manage accounts as admin → show reports → preview mobile.

## Before you record

- Open the [Render health check](https://northstar-banking-2zcz.onrender.com/actuator/health). Wait for `"status":"UP"` so the backend is awake when you start. Keep the [public InceVault link](https://northstar-banking-virid.vercel.app) ready.
- Use two separate browser profiles or two different browsers. Open the public link in both and start signed out. Use one window for **customer** and the other for **admin**. Keep them at desktop width until the last section.
- Use a fictional name such as **Riya Demo** and a fresh email such as `riya.incevault.take01@example.com`. Change the suffix for each take so you start with an empty profile. Prepare a throwaway password of at least 12 characters and your hosted `admin@northstar.demo` password. Keep both masked while recording.
- Keep this guide beside the recording window. Note today’s date in IST and the full Savings and Current account numbers as you open them. The amounts below assume you record the transactions on the same IST date.
- If the app stalls, check Render health. After a transaction timeout, use **Retry same transaction** if offered, then check the receipt and statement before submitting anything again.

## 1. Start at the public link and onboard a customer

1. Type the [public InceVault URL](https://northstar-banking-virid.vercel.app) without `/login`. Pause when it redirects to the branded sign-in page. Introduce InceVault as a customer and admin banking demo using simulated funds.
2. Click **Create a customer profile**. Enter the fictional name, fresh email, and throwaway password. Click **Create profile**. Show the confirmation on the sign-in page.
3. Sign in with the new customer. Show the greeting, **₹0.00** total balance, and empty account list.
4. Click **Open account → Savings → Confirm account opening**. Repeat for **Current**. Show both cards as **ACTIVE** with **₹0.00** each. Open each card briefly and note its full 12-digit account number from **Account information**. Go back to Savings.

## 2. Demonstrate transactions and balance checks

5. In Savings, select **Deposit** and enter `1000.50`. Click **Review transaction**, pause on the review, then click **Confirm transaction**. Point to the receipt reference, posted time in IST, and balance after the deposit of **₹1,000.50**.
6. Select **Withdraw** and enter `100.25`. Review and confirm. Savings should show **₹900.25**.
7. Select **Transfer**, enter `300.10`, and paste your new **Current** account number into **Destination account number**. Review and confirm. Note the transfer reference. Savings should show **₹600.15**. Open Current to show **₹300.10** and the matching reference in its statement.
8. Back in Savings, try a **Withdraw** of `1000.00`. Review and confirm so the backend checks the balance. Show the rejection and the unchanged **₹600.15** balance and ledger. If you want to show field validation too, enter `0.00` and click **Review transaction** to show the positive-amount requirement.

## 3. Show both statements, filters, and pagination

9. In Savings, scroll to **Account statement**. Point to the three rows in newest-first order and their running balances. Show the current account’s incoming transfer and the shared reference if you haven’t already.

   | Savings entry | Debit | Credit | Running balance |
   | --- | ---: | ---: | ---: |
   | Transfer out | ₹300.10 | | ₹600.15 |
   | Withdrawal | ₹100.25 | | ₹900.25 |
   | Deposit | | ₹1,000.50 | ₹1,000.50 |

10. Set both statement dates to today’s IST date. Select **Withdrawals → Apply filters**. Show the single withdrawal and its **₹900.25** running balance. The date-range summary still shows **₹0.00** opening and **₹600.15** closing because it includes all transaction types. Click **Clear filters** to restore all rows.
11. For pagination, make **eight** separate `1.00` deposits into Savings. Review and confirm each once. You can trim the repeated clicks in the video. With **11 entries** and a **₹608.15** closing balance, show **Next statement page** to reveal the original deposit on page two, then return with **Previous statement page**. Click **Refresh statement** or reload the page and show that the entries and balance are still there.
12. While still signed in as the customer, visit [the admin reports URL](https://northstar-banking-virid.vercel.app/admin/reports). Show that the app sends you back to the customer dashboard. Keep this customer session open for the account-status checks.

## 4. Switch to admin and manage the new accounts

13. Switch to your separate admin window. Sign in as `admin@northstar.demo` with the hosted admin password. Show the **Customers**, **Accounts**, and **Active accounts** summary, then the **Customers** and **Accounts** directory tabs.
14. Under **Customers**, search for your new customer’s email. Click **View accounts** and show both rows. Click **Manage** on Savings. Point to the customer, status, available balance, and **Status history**. Use **← Back to directory** when returning to search or filter.
15. Click **Freeze**. Show that confirmation needs a reason, then enter `Demo freeze to verify transaction controls` and click **Confirm freeze account**. Show **FROZEN** and the history entry with the reason, administrator, and timestamp. Back in the directory, set **Account status** to **Frozen** and click **Search** to show Savings in the results.
16. Switch to the customer window. Open or refresh Savings. Show the **FROZEN** badge, the visible statement, and that the move-money form is unavailable. From **Current**, try a **Transfer** of `1.00` to the frozen Savings account. Review and confirm, then show the rejection. Savings and Current should still have **₹608.15** and **₹300.10**.
17. Switch back to admin. Click **Manage** for the frozen Savings account. Click **Unfreeze**, enter `Demo complete, restore account access`, then **Confirm unfreeze account**. Show **ACTIVE** and both history entries. In the customer window, retry the same **₹1.00** transfer from Current as a new transaction. It should succeed with **₹609.15** in Savings and **₹299.10** in Current.
18. In admin, return to **Accounts**. Use **Clear customer** if it’s shown, set **Account status** to **Any status**, and search for the full **Current** account number. Click **Manage**. Show that **Close account** is disabled while it holds **₹299.10**.
19. In the customer window, withdraw the full **₹299.10** from Current using **Withdraw → Review transaction → Confirm transaction**. Back in admin, click **Refresh account**. Verify that the Current account belongs to your new demo customer and shows **₹0.00**. Click **Close account**, enter `Empty demo current account closed`, and click **Confirm close account**. Show **CLOSED** and the status history. You can demonstrate the **Closed** directory filter using that account number.
20. Briefly revisit Current in the customer window. Show **CLOSED**, its zero balance, and its preserved statement. Leave the new Savings account **ACTIVE**. Switch back to admin for reports.

## 5. Show the two admin reports

21. Click **Reports → Monthly interest**. On the live seed data, choose **November 2026** for **Interest month** and click **Show month**. Find **Interest Demo**. Point to its **₹10,000.00** closing basis, **3%** annual rate, **₹25.00** credit, and posting reference. Explain the calculation as ₹10,000 × 0.03 ÷ 12. The separate sample covers a completed month before your new customer opened an account.
22. Show **Recent interest runs** and the automatic run. Click **Run interest for 2026-11 → Confirm interest run**. Pause on **0 new credits** and **0 errors**. Point back to the existing **₹25.00** credit and its unchanged reference. Explain that the app processes completed months and protects against crediting the same account twice for a month.
23. Click **Top accounts**. Set **From date** and **To date** to today in IST, set **Top N** to `10`, and click **Apply report filters**. Find the demo customer by name or account number. With the sequence above, Savings should show **12 transactions / ₹1,409.85 throughput**, and Current **3 transactions / ₹600.20 throughput**. Rank depends on other activity that day. If needed, increase **Top N** to find both rows.
24. Change **Top N** to `1` and apply again. Show one ranked row. Explain that rank uses **transaction count** and throughput adds the money in and out. A transfer counts once per affected account, while interest credits are excluded. For an empty-state example, apply a date range before the demo data existed, such as 1 January 2020, then restore today’s dates.
25. For a short technical recap, say that the statements calculate running balances with a PostgreSQL window function, Render serves the Spring Boot API, Neon stores the ledger, and reviewers access the Angular app through one Vercel URL. Read this over the app; there’s no need to open any provider dashboards.

## 6. Finish with a brief responsive preview

26. With all banking actions complete, sign out in the customer window while it’s still at desktop width. Open Chrome DevTools with **Ctrl+Shift+I**, toggle the device toolbar with **Ctrl+Shift+M**, and choose a phone preset or set the width to about **390 px**.
27. Spend about 10 seconds on the mobile login layout. Show the compact orange header, stacked sign-in fields, and the program credit below the form. If you want a second view, resize the already-signed-in admin window to phone width and briefly show Reports. Keep this part to a layout preview.
28. Return to desktop width and end with the [public InceVault link](https://northstar-banking-virid.vercel.app). Keep the admin credentials out of the recording and share reviewer credentials separately.
