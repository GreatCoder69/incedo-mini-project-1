WITH owned AS (
    SELECT a.id, a.account_number, a.currency
    FROM account a JOIN customer c ON c.id = a.customer_id
    JOIN app_user u ON u.id = c.user_id WHERE a.id = :accountId AND u.email = :email
), params AS (
    SELECT CAST(:start AS timestamptz) AS starts_at, CAST(:end AS timestamptz) AS ends_at,
        CAST(:type AS text) AS entry_type, CAST(:snapshot AS bigint) AS snapshot
), as_of AS (
    SELECT LEAST(COALESCE(MAX(e.entry_id), 0), p.snapshot) AS snapshot
    FROM owned o CROSS JOIN params p LEFT JOIN account_entry e ON e.account_id = o.id
    GROUP BY p.snapshot
), ledger AS (
    SELECT e.entry_id, t.id AS reference, t.posted_at, t.operation, e.signed_amount,
        SUM(e.signed_amount) OVER (ORDER BY e.entry_id ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS running_balance
    FROM owned o CROSS JOIN as_of s JOIN account_entry e ON e.account_id = o.id AND e.entry_id <= s.snapshot
    JOIN bank_transaction t ON t.id = e.transaction_id
), totals AS (
    SELECT COALESCE(SUM(l.signed_amount) FILTER (WHERE l.posted_at < p.starts_at), 0.00) AS opening,
        COALESCE(SUM(l.signed_amount) FILTER (WHERE p.ends_at IS NULL OR l.posted_at < p.ends_at), 0.00) AS closing
    FROM ledger l CROSS JOIN params p
), filtered AS (
    SELECT l.* FROM ledger l CROSS JOIN params p
    WHERE (p.starts_at IS NULL OR l.posted_at >= p.starts_at)
        AND (p.ends_at IS NULL OR l.posted_at < p.ends_at)
        AND (p.entry_type IS NULL OR l.operation = p.entry_type)
), result_count AS (SELECT COUNT(*) AS match_count FROM filtered),
results AS (SELECT * FROM filtered ORDER BY entry_id DESC LIMIT :size OFFSET :offset)
SELECT o.account_number, o.currency, s.snapshot, t.opening, t.closing, c.match_count, r.*
FROM owned o CROSS JOIN as_of s CROSS JOIN totals t CROSS JOIN result_count c
LEFT JOIN results r ON true ORDER BY r.entry_id DESC
