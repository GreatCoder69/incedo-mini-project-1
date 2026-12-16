SELECT a.account_number, u.display_name, r.basis, p.annual_rate, r.credited_amount,
       r.outcome, r.transaction_id, r.processed_at
FROM interest_result r
JOIN interest_period p ON p.period = r.period
JOIN account a ON a.id = r.account_id
JOIN customer c ON c.id = a.customer_id
JOIN app_user u ON u.id = c.user_id
WHERE r.period = :period
ORDER BY a.account_number
LIMIT :limit OFFSET :offset
