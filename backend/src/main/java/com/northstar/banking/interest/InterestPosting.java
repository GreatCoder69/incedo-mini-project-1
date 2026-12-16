package com.northstar.banking.interest;

import com.northstar.banking.common.BankCalendar;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InterestPosting {
    private final JdbcTemplate jdbc;

    public InterestPosting(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional
    public boolean process(YearMonth period, BigDecimal rate, UUID accountId) {
        var account = jdbc.queryForObject("""
            SELECT status, balance, created_at FROM account
            WHERE id = ? AND account_type = 'SAVINGS' FOR NO KEY UPDATE
            """, (rows, i) -> new Savings(rows.getString("status"), rows.getBigDecimal("balance"),
            rows.getObject("created_at", OffsetDateTime.class)), accountId);
        var old = jdbc.query("SELECT outcome, basis FROM interest_result WHERE account_id = ? AND period = ?",
            (rows, i) -> new Result(Outcome.valueOf(rows.getString("outcome")), rows.getBigDecimal("basis")), accountId, period.atDay(1))
            .stream().findFirst().orElse(null);
        if (old != null && old.outcome() != Outcome.DEFERRED) return false;

        BigDecimal basis = old == null ? null : old.basis();
        BigDecimal credited = BigDecimal.ZERO.setScale(2);
        UUID reference = null;
        Outcome outcome;
        if (!account.openedAt().isBefore(BankCalendar.boundary(period.atDay(1)))) {
            outcome = Outcome.NOT_ELIGIBLE;
        } else if (account.status().equals("CLOSED")) {
            outcome = Outcome.CLOSED;
        } else {
            if (basis == null) {
                basis = jdbc.queryForObject("""
                    SELECT COALESCE(SUM(e.signed_amount), 0.00) FROM account_entry e
                    JOIN bank_transaction t ON t.id = e.transaction_id WHERE e.account_id = ? AND t.posted_at < ?
                    """, BigDecimal.class, accountId, BankCalendar.boundary(period.plusMonths(1).atDay(1)));
            }
            BigDecimal interest = basis.multiply(rate).divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP);
            if (interest.signum() == 0) {
                outcome = Outcome.ZERO;
            } else if (account.status().equals("FROZEN")) {
                outcome = Outcome.DEFERRED;
            } else {
                outcome = Outcome.CREDITED;
                credited = interest;
                reference = post(accountId, credited, account.balance().add(credited));
            }
        }
        jdbc.update("""
            INSERT INTO interest_result(period, account_id, basis, credited_amount, outcome, transaction_id)
            VALUES (?, ?, ?, ?, ?, ?)
            ON CONFLICT (period, account_id) DO UPDATE SET basis = EXCLUDED.basis,
                credited_amount = EXCLUDED.credited_amount, outcome = EXCLUDED.outcome,
                transaction_id = EXCLUDED.transaction_id, processed_at = clock_timestamp()
            """, period.atDay(1), accountId, basis, credited, outcome.name(), reference);
        return outcome == Outcome.CREDITED;
    }

    private UUID post(UUID accountId, BigDecimal interest, BigDecimal updatedBalance) {
        UUID reference = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO bank_transaction(id, request_id, operation, account_id, amount)
            VALUES (?, ?, 'INTEREST', ?, ?)
            """, reference, reference, accountId, interest);
        jdbc.update("UPDATE account SET balance = ?, version = version + 1 WHERE id = ?", updatedBalance, accountId);
        jdbc.update("INSERT INTO account_entry(transaction_id, account_id, signed_amount, balance_after) VALUES (?, ?, ?, ?)",
            reference, accountId, interest, updatedBalance);
        return reference;
    }

    private enum Outcome { CREDITED, ZERO, DEFERRED, CLOSED, NOT_ELIGIBLE }
    private record Savings(String status, BigDecimal balance, OffsetDateTime openedAt) {}
    private record Result(Outcome outcome, BigDecimal basis) {}
}
