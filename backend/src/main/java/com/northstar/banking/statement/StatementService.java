package com.northstar.banking.statement;

import com.northstar.banking.common.BankProblem;
import com.northstar.banking.common.Paging;
import com.northstar.banking.common.BankCalendar;
import com.northstar.banking.common.BankSql;
import java.time.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class StatementService {
    // Window over all visible entries. Apply the date and type filters only after computing each balance.
    private static final String STATEMENT = BankSql.load("running-balance.sql");

    private final NamedParameterJdbcTemplate jdbc;

    public StatementService(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Statement read(String email, UUID accountId, LocalDate from, LocalDate to, Kind type, Long snapshot, Paging paging) {
        if ((from != null && BankCalendar.invalidDate(from)) || (to != null && BankCalendar.invalidDate(to)) || (from != null && to != null && from.isAfter(to))) {
            throw new BankProblem(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE", "Enter valid dates and make sure From is on or before To.");
        }
        if (snapshot != null && snapshot < 0) {
            throw new BankProblem(HttpStatus.BAD_REQUEST, "INVALID_SNAPSHOT", "Refresh the statement and try again.");
        }
        var args = new MapSqlParameterSource()
            .addValue("accountId", accountId).addValue("email", email)
            .addValue("start", BankCalendar.boundary(from)).addValue("end", BankCalendar.boundary(to == null ? null : to.plusDays(1)))
            .addValue("type", type == null ? null : type.name()).addValue("snapshot", snapshot)
            .addValue("size", paging.size()).addValue("offset", paging.offset());
        return jdbc.query(STATEMENT, args, rows -> {
            if (!rows.next()) throw new BankProblem(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found.");
            String accountNumber = rows.getString("account_number");
            String currency = rows.getString("currency");
            String savedSnapshot = rows.getString("snapshot");
            String opening = rows.getBigDecimal("opening").toPlainString();
            String closing = rows.getBigDecimal("closing").toPlainString();
            long count = rows.getLong("match_count");
            List<Entry> items = new ArrayList<>();
            do {
                UUID reference = rows.getObject("reference", UUID.class);
                if (reference != null) {
                    var amount = rows.getBigDecimal("signed_amount");
                    items.add(new Entry(reference, rows.getObject("posted_at", OffsetDateTime.class).toInstant(),
                        rows.getString("operation"), amount.signum() < 0 ? "DEBIT" : "CREDIT",
                        amount.abs().toPlainString(), rows.getBigDecimal("running_balance").toPlainString()));
                }
            } while (rows.next());
            return new Statement(accountNumber, currency, savedSnapshot, opening, closing, count,
                paging.page(), paging.size(), List.copyOf(items));
        });
    }

    public enum Kind { DEPOSIT, WITHDRAWAL, TRANSFER, INTEREST }
    public record Entry(UUID reference, Instant postedAt, String type, String direction, String amount, String runningBalance) {}
    public record Statement(String accountNumber, String currency, String snapshot, String openingBalance, String closingBalance,
                            long totalEntries, int page, int size, List<Entry> entries) {}
}
