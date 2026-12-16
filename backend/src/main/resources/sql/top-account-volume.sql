WITH totals AS (
    SELECT e.account_id, COUNT(*) AS transaction_count, SUM(ABS(e.signed_amount)) AS throughput
    FROM account_entry e JOIN bank_transaction t ON t.id = e.transaction_id
    WHERE t.posted_at >= :start AND t.posted_at < :end AND t.operation <> 'INTEREST'
    GROUP BY e.account_id
)
SELECT ROW_NUMBER() OVER (ORDER BY x.transaction_count DESC, a.account_number ASC) AS rank,
       a.account_number, a.account_type, u.display_name, x.transaction_count, x.throughput
FROM totals x
JOIN account a ON a.id = x.account_id
JOIN customer c ON c.id = a.customer_id
JOIN app_user u ON u.id = c.user_id
ORDER BY x.transaction_count DESC, a.account_number ASC
LIMIT :limit
