package com.northstar.banking.report;

import com.northstar.banking.common.BankCalendar;
import com.northstar.banking.common.BankProblem;
import com.northstar.banking.common.BankSql;
import com.northstar.banking.common.Paging;
import com.northstar.banking.interest.InterestRuns;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.*;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BankReports {
    private static final String MONTHLY_INTEREST = BankSql.load("monthly-interest.sql");
    private static final String TOP_ACCOUNTS = BankSql.load("top-account-volume.sql");
    private final NamedParameterJdbcTemplate jdbc;
    private final InterestRuns interest;
    private final Clock clock;

    public BankReports(NamedParameterJdbcTemplate jdbc, InterestRuns interest, Clock clock) {
        this.jdbc = jdbc;
        this.interest = interest;
        this.clock = clock;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public MonthlyReport monthlyInterest(YearMonth requestedMonth, Paging paging) {
        YearMonth month = requestedMonth == null ? interest.lastCompletedMonth() : requestedMonth;
        interest.validateCompleted(month);
        var params = new MapSqlParameterSource("period", month.atDay(1)).addValue("limit", paging.size() + 1).addValue("offset", paging.offset());
        var totals = jdbc.queryForObject("""
            SELECT COUNT(*) AS account_count,
                COUNT(*) FILTER (WHERE outcome = 'CREDITED') AS credited_count,
                COUNT(*) FILTER (WHERE outcome = 'DEFERRED') AS deferred_count,
                COALESCE(SUM(credited_amount), 0.00) AS total_credited
            FROM interest_result WHERE period = :period
            """, params, (r, i) -> new InterestTotals(r.getLong("account_count"), r.getLong("credited_count"),
            r.getLong("deferred_count"), decimal(r.getBigDecimal("total_credited"))));
        var results = jdbc.query(MONTHLY_INTEREST, params, (r, i) -> new InterestRow(r.getString("account_number"), r.getString("display_name"),
            decimal(r.getBigDecimal("basis")), percentage(r.getBigDecimal("annual_rate")), decimal(r.getBigDecimal("credited_amount")),
            r.getString("outcome"), r.getObject("transaction_id", UUID.class), instant(r, "processed_at")));
        var runs = jdbc.query("""
            SELECT r.id, r.status, r.started_at, r.finished_at, r.credited_count, r.failed_count, u.email
            FROM interest_run r LEFT JOIN app_user u ON u.id = r.requested_by
            WHERE r.period = :period ORDER BY r.started_at DESC, r.id LIMIT 10
            """, params, (r, i) -> new RunRow(r.getObject("id", UUID.class), r.getString("status"), instant(r, "started_at"),
            instant(r, "finished_at"), r.getInt("credited_count"), r.getInt("failed_count"), r.getString("email")));
        String rate = jdbc.query("SELECT annual_rate FROM interest_period WHERE period = :period", params,
            (r, i) -> percentage(r.getBigDecimal("annual_rate"))).stream().findFirst().orElse(null);
        return new MonthlyReport(month.toString(), interest.lastCompletedMonth().toString(), rate, totals, paging.slice(results), runs);
    }

    public TopAccounts topAccounts(LocalDate from, LocalDate to, int limit) {
        var endDate = to == null ? LocalDate.now(clock) : to;
        var startDate = from == null ? endDate.withDayOfMonth(1) : from;
        if (BankCalendar.invalidDate(startDate) || BankCalendar.invalidDate(endDate) || startDate.isAfter(endDate)) {
            throw new BankProblem(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE", "Enter valid dates and make sure From is on or before To.");
        }
        if (limit < 1 || limit > 50) {
            throw new BankProblem(HttpStatus.BAD_REQUEST, "INVALID_LIMIT", "Choose a Top N value between 1 and 50.");
        }
        var params = new MapSqlParameterSource("start", BankCalendar.boundary(startDate))
            .addValue("end", BankCalendar.boundary(endDate.plusDays(1))).addValue("limit", limit);
        var rows = jdbc.query(TOP_ACCOUNTS, params, (r, i) -> new VolumeRow(r.getLong("rank"), r.getString("account_number"),
            r.getString("account_type"), r.getString("display_name"), r.getLong("transaction_count"), decimal(r.getBigDecimal("throughput"))));
        return new TopAccounts(startDate, endDate, limit, rows);
    }

    private static String decimal(BigDecimal value) { return value == null ? null : value.toPlainString(); }
    private static String percentage(BigDecimal rate) { return rate.movePointRight(2).stripTrailingZeros().toPlainString(); }
    private static Instant instant(ResultSet row, String column) throws SQLException {
        OffsetDateTime date = row.getObject(column, OffsetDateTime.class);
        return date == null ? null : date.toInstant();
    }

    public record InterestTotals(long accountCount, long creditedCount, long deferredCount, String totalCredited) {}
    public record InterestRow(String accountNumber, String displayName, String basis, String annualRatePercent,
                              String creditedAmount, String outcome, UUID reference, Instant processedAt) {}
    public record RunRow(UUID id, String status, Instant startedAt, Instant finishedAt, int creditedCount,
                         int failedCount, String administrator) {}
    public record MonthlyReport(String period, String latestCompletedMonth, String annualRatePercent,
                                InterestTotals totals, Paging.Slice<InterestRow> results, List<RunRow> runs) {}
    public record VolumeRow(long rank, String accountNumber, String type, String displayName, long transactionCount, String throughput) {}
    public record TopAccounts(LocalDate from, LocalDate to, int limit, List<VolumeRow> items) {}
}
