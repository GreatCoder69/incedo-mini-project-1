# PostgreSQL reports

The application runs the SQL in `backend/src/main/resources/sql`. The `:name` placeholders are bound by Spring. If running a query outside the application, bind the parameters in your SQL client or substitute typed literals in a local copy.

| SQL file | Parameters | Result |
| --- | --- | --- |
| `running-balance.sql` | `accountId` (UUID), `email` (owner), `start` (optional inclusive timestamp), `end` (optional exclusive timestamp), `type` (optional operation), `snapshot` (optional highest entry ID), `size`, `offset` | `SUM(signed_amount) OVER (ORDER BY entry_id …)` computes each balance before any filtering or pagination. Opening and closing balances include all transaction types in the relevant date ranges. |
| `monthly-interest.sql` | `period` (first date of the selected month), `limit`, `offset` | Savings results by account with month-end basis, stored annual rate, credited amount, outcome, posting reference and processing time. The API separately returns totals and the ten most recent attempts. |
| `top-account-volume.sql` | `start` (inclusive timestamp), `end` (exclusive timestamp), `limit` (1–50) | Accounts ranked by posted deposit, withdrawal and transfer count. Each account affected by a transfer gets one count. `SUM(ABS(signed_amount))` is throughput. The lower account number wins a count tie. Interest is excluded. |

The UI sends calendar dates. The server turns them into midnight boundaries in Asia/Kolkata. An inclusive ending date is implemented using the next day’s midnight as the exclusive SQL cutoff.
