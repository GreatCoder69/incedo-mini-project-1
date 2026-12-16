package com.northstar.banking.interest;

import com.northstar.banking.common.BankCalendar;
import com.northstar.banking.common.BankProblem;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class InterestRuns {
    private static final Logger LOG = LoggerFactory.getLogger(InterestRuns.class);
    private static final int BATCH_SIZE = 100;
    private final JdbcTemplate jdbc;
    private final DataSource dataSource;
    private final InterestPosting posting;
    private final BigDecimal configuredRate;
    private final Clock clock;

    public InterestRuns(JdbcTemplate jdbc, DataSource dataSource, InterestPosting posting, Clock clock,
                        @Value("${bank.interest.annual-rate:0.03}") BigDecimal configuredRate) {
        this.jdbc = jdbc;
        this.dataSource = dataSource;
        this.posting = posting;
        this.clock = clock;
        this.configuredRate = configuredRate.setScale(8, RoundingMode.UNNECESSARY);
        if (configuredRate.signum() < 0 || configuredRate.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("Interest annual rate must be a decimal fraction from 0 through 1.");
        }
    }

    public YearMonth lastCompletedMonth() { return YearMonth.now(clock).minusMonths(1); }

    public RunSummary manualRun(YearMonth month, String administrator) {
        validateCompleted(month);
        return withExclusiveRun(() -> {
            UUID actor = jdbc.queryForObject("SELECT id FROM app_user WHERE email = ? AND role = 'ADMIN'", UUID.class, administrator);
            return execute(month, actor);
        });
    }

    public void catchUp() {
        withExclusiveRun(() -> {
            for (YearMonth month : pendingPeriods()) execute(month, null);
            return null;
        });
    }

    public void validateCompleted(YearMonth month) {
        if (month.getYear() < 1 || month.isAfter(lastCompletedMonth())) {
            throw new BankProblem(HttpStatus.BAD_REQUEST, "PERIOD_NOT_COMPLETE", "Select a completed month in IST.");
        }
    }

    private List<YearMonth> pendingPeriods() {
        return jdbc.query("""
            WITH first_month AS (
                SELECT date_trunc('month', MIN(created_at) AT TIME ZONE 'Asia/Kolkata') AS earliest
                FROM account WHERE account_type = 'SAVINGS'
            )
            SELECT p.month::date AS period FROM first_month f
            CROSS JOIN LATERAL generate_series(f.earliest, CAST(? AS date)::timestamp, interval '1 month') p(month)
            WHERE EXISTS (
                SELECT 1 FROM account a LEFT JOIN interest_result r ON r.account_id = a.id AND r.period = p.month::date
                WHERE a.account_type = 'SAVINGS'
                    AND a.created_at < ((p.month + interval '1 month') AT TIME ZONE 'Asia/Kolkata')
                    AND (r.account_id IS NULL OR (r.outcome = 'DEFERRED' AND a.status <> 'FROZEN'))
            ) ORDER BY p.month LIMIT 12
            """, (rs, i) -> YearMonth.from(rs.getObject("period", LocalDate.class)), lastCompletedMonth().atDay(1));
    }

    private RunSummary execute(YearMonth month, UUID actor) {
        LocalDate period = month.atDay(1);
        jdbc.update("INSERT INTO interest_period(period, annual_rate) VALUES (?, ?) ON CONFLICT (period) DO NOTHING", period, configuredRate);
        BigDecimal rate = jdbc.queryForObject("SELECT annual_rate FROM interest_period WHERE period = ?", BigDecimal.class, period);
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO interest_run(id, period, requested_by, status) VALUES (?, ?, ?, 'RUNNING')", id, period, actor);
        int credited = 0;
        int failures = 0;
        try {
            UUID last = null;
            while (true) {
                List<UUID> ids = candidates(month, last);
                for (UUID accountId : ids) {
                    try {
                        if (posting.process(month, rate, accountId)) credited++;
                    } catch (RuntimeException e) {
                        failures++;
                        LOG.error("Interest run {} failed for account {}", id, accountId, e);
                    }
                }
                if (ids.size() < BATCH_SIZE) break;
                last = ids.getLast();
            }
        } catch (RuntimeException e) {
            finish(id, "FAILED", credited, failures + 1);
            throw e;
        }
        String status = failures == 0 ? "COMPLETED" : "PARTIAL";
        finish(id, status, credited, failures);
        return new RunSummary(id, month.toString(), status, credited, failures);
    }

    private List<UUID> candidates(YearMonth month, UUID after) {
        return jdbc.query("""
            SELECT a.id FROM account a LEFT JOIN interest_result r ON r.account_id = a.id AND r.period = ?
            WHERE a.account_type = 'SAVINGS' AND a.created_at < ?
                AND (CAST(? AS uuid) IS NULL OR a.id > ?)
                AND (r.account_id IS NULL OR (r.outcome = 'DEFERRED' AND a.status <> 'FROZEN'))
            ORDER BY a.id LIMIT ?
            """, (rs, i) -> rs.getObject("id", UUID.class), month.atDay(1), BankCalendar.boundary(month.plusMonths(1).atDay(1)),
            after, after, BATCH_SIZE);
    }

    private void finish(UUID id, String status, int credited, int failures) {
        jdbc.update("""
            UPDATE interest_run SET status = ?, credited_count = ?, failed_count = ?, finished_at = clock_timestamp()
            WHERE id = ?
            """, status, credited, failures, id);
    }

    // A dedicated transaction owns the global lock. Account work uses other pool connections.
    private <T> T withExclusiveRun(Supplier<T> work) {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                if (!lock(connection)) {
                    throw new BankProblem(HttpStatus.CONFLICT, "INTEREST_BUSY", "An interest job is already running. Try again shortly.");
                }
                jdbc.update("UPDATE interest_run SET status = 'INTERRUPTED', finished_at = clock_timestamp() WHERE status = 'RUNNING'");
                return work.get();
            } finally {
                connection.rollback();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not acquire or release the interest job lock", e);
        }
    }

    private boolean lock(Connection connection) throws SQLException {
        try (var statement = connection.createStatement(); var rows = statement.executeQuery("SELECT pg_try_advisory_xact_lock(517102, 1)")) {
            return rows.next() && rows.getBoolean(1);
        }
    }

    public record RunSummary(UUID id, String period, String status, int creditedCount, int failedCount) {}
}
