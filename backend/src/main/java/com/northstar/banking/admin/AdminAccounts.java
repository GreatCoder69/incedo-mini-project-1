package com.northstar.banking.admin;

import com.northstar.banking.common.BankProblem;
import com.northstar.banking.common.Paging;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminAccounts {
    private static final String ACCOUNTS = """
        SELECT a.*, u.display_name, u.email FROM account a
        JOIN customer c ON a.customer_id = c.id JOIN app_user u ON c.user_id = u.id
        """;
    private final NamedParameterJdbcTemplate jdbc;

    public AdminAccounts(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }

    public Paging.Slice<CustomerView> customers(String query, Paging page) {
        return page.slice(jdbc.query("""
            SELECT c.id, u.display_name, u.email, c.created_at, COUNT(a.id) AS account_count
            FROM customer c JOIN app_user u ON c.user_id = u.id LEFT JOIN account a ON c.id = a.customer_id
            WHERE strpos(lower(u.display_name), lower(:q)) > 0 OR strpos(lower(u.email), lower(:q)) > 0
            GROUP BY c.id, u.display_name, u.email ORDER BY c.created_at DESC, c.id
            LIMIT :limit OFFSET :offset
            """, search(query, page), (r, i) -> new CustomerView(r.getObject("id", UUID.class),
            r.getString("display_name"), r.getString("email"), instant(r, "created_at"), r.getLong("account_count"))));
    }

    public Paging.Slice<AccountView> accounts(String query, Status status, UUID customerId, Paging page) {
        var params = search(query, page).addValue("status", status == null ? null : status.name()).addValue("customerId", customerId);
        return page.slice(jdbc.query(ACCOUNTS + """
            WHERE (strpos(a.account_number, :q) > 0 OR strpos(lower(u.display_name), lower(:q)) > 0 OR strpos(lower(u.email), lower(:q)) > 0)
                AND (CAST(:status AS text) IS NULL OR a.status = :status)
                AND (CAST(:customerId AS uuid) IS NULL OR c.id = :customerId)
            ORDER BY a.created_at DESC, a.id LIMIT :limit OFFSET :offset
            """, params, (r, i) -> account(r)));
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public AccountDetail detail(UUID id) {
        var params = new MapSqlParameterSource("id", id);
        AccountView account = readAccount(params, false);
        List<AuditEvent> audit = jdbc.query("""
            SELECT e.action, e.previous_status, e.new_status, e.reason, e.changed_at, u.email
            FROM account_status_audit e JOIN app_user u ON u.id = e.actor_id WHERE e.account_id = :id
            ORDER BY e.id DESC LIMIT 25
            """, params, (r, i) -> new AuditEvent(r.getString("action"), r.getString("previous_status"),
            r.getString("new_status"), r.getString("reason"), r.getString("email"), instant(r, "changed_at")));
        return new AccountDetail(account, audit);
    }

    @Transactional
    public void changeStatus(UUID id, String administrator, Action action, String reason) {
        var params = new MapSqlParameterSource("id", id);
        // Use the same account row lock as posting so state changes and money movements serialize.
        AccountView account = readAccount(params, true);
        if (account.status() != action.required) {
            throw new BankProblem(HttpStatus.CONFLICT, "INVALID_STATUS_CHANGE", "This action requires an " + action.required.name().toLowerCase(java.util.Locale.ROOT) + " account. Refresh the account and try again.");
        }
        if (action == Action.CLOSE && new java.math.BigDecimal(account.balance()).signum() != 0) {
            throw new BankProblem(HttpStatus.CONFLICT, "NONZERO_BALANCE", "An account must have a zero balance before it can be closed.");
        }
        params.addValue("status", action.result.name()).addValue("previous", action.required.name())
            .addValue("email", administrator).addValue("action", action.name()).addValue("reason", reason.strip());
        jdbc.update("UPDATE account SET status = :status, version = version + 1 WHERE id = :id", params);
        int inserted = jdbc.update("""
            INSERT INTO account_status_audit(account_id, actor_id, action, previous_status, new_status, reason)
            SELECT :id, id, :action, :previous, :status, :reason FROM app_user WHERE email = :email AND role = 'ADMIN'
            """, params);
        if (inserted != 1) throw new BankProblem(HttpStatus.FORBIDDEN, "ADMIN_REQUIRED", "An administrator is required.");
    }

    private AccountView readAccount(MapSqlParameterSource params, boolean lock) {
        return jdbc.query(ACCOUNTS + "WHERE a.id = :id" + (lock ? " FOR NO KEY UPDATE OF a" : ""), params,
            (r, i) -> account(r)).stream().findFirst().orElseThrow(() -> new BankProblem(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found."));
    }

    private static MapSqlParameterSource search(String query, Paging page) {
        String q = query.strip();
        if (q.length() > 120) throw new BankProblem(HttpStatus.BAD_REQUEST, "INVALID_SEARCH", "Search must be 120 characters or fewer.");
        return new MapSqlParameterSource().addValue("q", q).addValue("limit", page.size() + 1).addValue("offset", page.offset());
    }

    private static AccountView account(ResultSet r) throws SQLException {
        return new AccountView(r.getObject("id", UUID.class), r.getObject("customer_id", UUID.class), r.getString("account_number"),
            r.getString("account_type"), Status.valueOf(r.getString("status")), r.getString("currency"), r.getBigDecimal("balance").toPlainString(),
            r.getString("display_name"), r.getString("email"), instant(r, "created_at"));
    }

    private static Instant instant(ResultSet r, String column) throws SQLException {
        return r.getObject(column, OffsetDateTime.class).toInstant();
    }

    public enum Status { ACTIVE, FROZEN, CLOSED }
    public enum Action {
        FREEZE(Status.ACTIVE, Status.FROZEN), UNFREEZE(Status.FROZEN, Status.ACTIVE), CLOSE(Status.ACTIVE, Status.CLOSED);
        private final Status required;
        private final Status result;
        Action(Status required, Status result) { this.required = required; this.result = result; }
    }
    public record CustomerView(UUID id, String displayName, String email, Instant createdAt, long accountCount) {}
    public record AccountView(UUID id, UUID customerId, String accountNumber, String type, Status status, String currency,
                              String balance, String displayName, String email, Instant openedAt) {}
    public record AuditEvent(String action, String previousStatus, String newStatus, String reason, String actorEmail, Instant changedAt) {}
    public record AccountDetail(AccountView account, List<AuditEvent> audit) {}
}
