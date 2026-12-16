package com.northstar.banking;

import static org.junit.jupiter.api.Assertions.*;
import com.northstar.banking.common.BankCalendar;
import com.northstar.banking.interest.InterestPosting;
import com.northstar.banking.interest.InterestRuns;
import java.math.BigDecimal;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.Map;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"spring.application.name=northstar-phase4-tests", "bank.demo.enabled=true", "bank.interest.automatic=false",
        "bank.interest.annual-rate=0.03", "server.servlet.session.cookie.secure=false", "server.address=127.0.0.1"})
class Phase4IntegrationTest {
    private static final UUID OWNER = UUID.fromString("11111111-1111-4111-8111-111111111111");
    @LocalServerPort int port;
    @Value("${bank.demo.password}") String password;
    @Autowired JdbcTemplate jdbc;
    @Autowired DataSource dataSource;
    @Autowired Clock clock;
    @Autowired InterestRuns runs;
    @Autowired InterestPosting posting;
    private final ObjectMapper json = new ObjectMapper();

    @Test void monthCloseBasisRoundingEligibilityAndRetryAreCorrect() throws Exception {
        YearMonth month = runs.lastCompletedMonth();
        LocalDate openedBefore = month.atDay(1).minusDays(1);
        var eligible = account("SAVINGS", "ACTIVE", openedBefore);
        var frozen = account("SAVINGS", "FROZEN", openedBefore);
        var current = account("CURRENT", "ACTIVE", openedBefore);
        var newSavings = account("SAVINGS", "ACTIVE", month.atDay(1));
        var closed = account("SAVINGS", "CLOSED", openedBefore);
        var zero = account("SAVINGS", "ACTIVE", openedBefore);
        entry("DEPOSIT", eligible, null, "10002.00", BankCalendar.boundary(month.atEndOfMonth().plusDays(1)).minusSeconds(1));
        entry("DEPOSIT", eligible, null, "80.00", BankCalendar.boundary(month.atEndOfMonth().plusDays(1)));
        entry("DEPOSIT", frozen, null, "10000.00", BankCalendar.boundary(month.atDay(2)));
        entry("DEPOSIT", current, null, "10000.00", BankCalendar.boundary(month.atDay(2)));
        entry("DEPOSIT", newSavings, null, "10000.00", BankCalendar.boundary(month.atDay(2)));
        entry("DEPOSIT", zero, null, "1.00", BankCalendar.boundary(month.atDay(2)));

        var admin = login("admin@northstar.demo");
        var customer = login(jdbc.queryForObject("""
            SELECT u.email FROM account a JOIN customer c ON c.id=a.customer_id JOIN app_user u ON u.id=c.user_id WHERE a.id=?
            """, String.class, eligible));
        assertEquals(403, get(customer, "/api/v1/admin/reports/interest").statusCode());
        assertEquals(403, run(customer, month.toString()).statusCode());
        assertEquals(400, run(admin, YearMonth.now(clock).toString()).statusCode());
        assertEquals(400, run(admin, "2026-99").statusCode());
        try (var guard = dataSource.getConnection()) {
            guard.setAutoCommit(false);
            try (var lock = guard.createStatement()) { lock.execute("SELECT pg_advisory_xact_lock(517102, 1)"); }
            assertEquals(409, run(admin, month.toString()).statusCode());
            guard.rollback();
        }
        var first = run(admin, month.toString());
        assertEquals(201, first.statusCode(), first.body());
        assertEquals("COMPLETED", json.readTree(first.body()).get("status").asText());
        assertOutcome(month, eligible, "CREDITED", "10002.00", "25.01");
        assertOutcome(month, frozen, "DEFERRED", "10000.00", "0.00");
        assertOutcome(month, closed, "CLOSED", null, "0.00");
        assertOutcome(month, newSavings, "NOT_ELIGIBLE", null, "0.00");
        assertOutcome(month, zero, "ZERO", "1.00", "0.00");
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM interest_result WHERE account_id=?", Integer.class, current));
        assertBalance(eligible, "10107.01");
        assertBalance(frozen, "10000.00");
        var reference = reference(month, eligible);
        assertNotNull(reference);

        var statement = read(customer, "/api/v1/accounts/" + eligible + "/statement?type=INTEREST");
        assertEquals(1, statement.get("totalEntries").asInt());
        var credit = statement.get("entries").get(0);
        assertEquals(reference.toString(), credit.get("reference").asText());
        assertEquals("CREDIT", credit.get("direction").asText());
        assertEquals("25.01", credit.get("amount").asText());

        jdbc.update("UPDATE account SET status='ACTIVE' WHERE id=?", frozen);
        var changedRate = new InterestRuns(jdbc, dataSource, posting, clock, new BigDecimal("0.09"));
        assertEquals("COMPLETED", changedRate.manualRun(month, "admin@northstar.demo").status());
        assertOutcome(month, frozen, "CREDITED", "10000.00", "25.00");
        assertEquals(reference, reference(month, eligible));
        assertBalance(eligible, "10107.01");
        assertBalance(frozen, "10025.00");
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM bank_transaction WHERE account_id=? AND operation='INTEREST'", Integer.class, frozen));
        var replay = run(admin, month.toString());
        assertEquals(201, replay.statusCode(), replay.body());
        assertEquals(0, json.readTree(replay.body()).get("creditedCount").asInt());

        var report = read(admin, "/api/v1/admin/reports/interest?month=" + month + "&size=1");
        assertEquals(month.toString(), report.get("period").asText());
        assertEquals("3", report.get("annualRatePercent").asText());
        assertTrue(report.get("totals").get("accountCount").asInt() >= 5);
        assertTrue(report.get("results").get("hasNext").asBoolean());
        assertEquals("admin@northstar.demo", report.get("runs").get(0).get("administrator").asText());
    }

    @Test void catchUpRecoversAnInterruptedRunWithoutPayingItsExistingCreditAgain() {
        YearMonth month = runs.lastCompletedMonth().minusMonths(2);
        var paid = account("SAVINGS", "ACTIVE", month.atDay(1).minusDays(2));
        var waiting = account("SAVINGS", "ACTIVE", month.atDay(1).minusDays(2));
        entry("DEPOSIT", paid, null, "2000", BankCalendar.boundary(month.atDay(4)));
        entry("DEPOSIT", waiting, null, "3000", BankCalendar.boundary(month.atDay(5)));
        jdbc.update("INSERT INTO interest_period(period, annual_rate) VALUES (?, 0.03) ON CONFLICT DO NOTHING", month.atDay(1));
        UUID interrupted = UUID.randomUUID();
        jdbc.update("INSERT INTO interest_run(id, period, status) VALUES (?, ?, 'RUNNING')", interrupted, month.atDay(1));
        assertTrue(posting.process(month, new BigDecimal("0.03"), paid));
        UUID priorReference = reference(month, paid);
        runs.catchUp();
        assertEquals("INTERRUPTED", jdbc.queryForObject("SELECT status FROM interest_run WHERE id=?", String.class, interrupted));
        assertOutcome(month, paid, "CREDITED", "2000.00", "5.00");
        assertOutcome(month, waiting, "CREDITED", "3000.00", "7.50");
        assertEquals(priorReference, reference(month, paid));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM interest_result WHERE account_id=? AND period=?", Integer.class, paid, month.atDay(1)));
        assertEquals(1, jdbc.queryForObject("""
            SELECT COUNT(*) FROM interest_run WHERE period=? AND requested_by IS NULL AND status='COMPLETED'
            AND started_at >= (SELECT started_at FROM interest_run WHERE id=?)
            """, Integer.class, month.atDay(1), interrupted));
    }

    @Test void topReportCountsEachTransferSideSeparatelyAndExcludesInterest() throws Exception {
        var day = jdbc.queryForObject("""
            SELECT d::date FROM generate_series(DATE '2020-01-01', DATE '2020-12-31', INTERVAL '1 day') d
            WHERE NOT EXISTS (SELECT 1 FROM bank_transaction WHERE (posted_at AT TIME ZONE 'Asia/Kolkata')::date = d::date)
            ORDER BY d LIMIT 1
            """, LocalDate.class);
        var a = account("CURRENT", "ACTIVE", day.minusDays(1));
        var b = account("CURRENT", "ACTIVE", day.minusDays(1));
        var c = account("CURRENT", "ACTIVE", day.minusDays(1));
        var at = BankCalendar.boundary(day);
        // Deliberately give the lower-volume account more throughput.
        entry("DEPOSIT", a, null, "100", at);
        entry("TRANSFER", a, b, "30", at.plusHours(1));
        entry("WITHDRAWAL", a, null, "10", at.plusHours(2));
        entry("DEPOSIT", c, null, "9000", at.plusHours(3));
        entry("INTEREST", b, null, "3", at.plusHours(4));
        entry("DEPOSIT", b, null, "5000", at.plusDays(1));
        var admin = login("admin@northstar.demo");
        String path = "/api/v1/admin/reports/top-accounts?from=" + day + "&to=" + day;
        var report = read(admin, path + "&limit=3").get("items");
        assertEquals(3, report.size());
        assertVolume(report.get(0), a, 3, "140.00");
        assertVolume(report.get(1), b, 1, "30.00");
        assertVolume(report.get(2), c, 1, "9000.00");
        assertEquals(1, read(admin, path + "&limit=1").get("items").size());
        assertEquals(400, get(admin, path + "&limit=51").statusCode());
    }

    private UUID account(String type, String status, LocalDate created) {
        UUID id = UUID.randomUUID();
        // Isolate fixture ownership from the seed customer accounts used by earlier phases.
        UUID user = UUID.randomUUID();
        UUID customer = UUID.randomUUID();
        jdbc.update("INSERT INTO app_user(id, email, password_hash, display_name, role) SELECT ?, ?, password_hash, 'Report Test', 'CUSTOMER' FROM app_user WHERE id=?",
            user, user + "@example.test", OWNER);
        jdbc.update("INSERT INTO customer(id,user_id) VALUES (?,?)", customer, user);
        jdbc.update("""
            INSERT INTO account(id, customer_id, account_number, account_type, status, created_at)
            VALUES (?, ?, nextval('account_number_seq')::text, ?, ?, ?)
            """, id, customer, type, status, BankCalendar.boundary(created));
        return id;
    }

    private void entry(String operation, UUID account, UUID destination, String amount, OffsetDateTime postedAt) {
        UUID reference = UUID.randomUUID();
        BigDecimal value = new BigDecimal(amount);
        jdbc.update("""
            INSERT INTO bank_transaction(id, actor_id, request_id, operation, account_id, destination_id, amount, posted_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """, reference, operation.equals("INTEREST") ? null : OWNER, reference, operation, account, destination, value, postedAt);
        ledger(reference, account, operation.equals("TRANSFER") || operation.equals("WITHDRAWAL") ? value.negate() : value);
        if (destination != null) ledger(reference, destination, value);
    }

    private void ledger(UUID reference, UUID account, BigDecimal delta) {
        BigDecimal balance = jdbc.queryForObject("UPDATE account SET balance = balance + ? WHERE id = ? RETURNING balance", BigDecimal.class, delta, account);
        jdbc.update("INSERT INTO account_entry(transaction_id, account_id, signed_amount, balance_after) VALUES (?, ?, ?, ?)", reference, account, delta, balance);
    }

    private void assertOutcome(YearMonth month, UUID account, String outcome, String basis, String credit) {
        jdbc.queryForObject("SELECT outcome, basis, credited_amount FROM interest_result WHERE account_id=? AND period=?", (r, i) -> {
            assertEquals(outcome, r.getString("outcome"));
            assertEquals(basis, r.getString("basis"));
            assertEquals(credit, r.getString("credited_amount"));
            return true;
        }, account, month.atDay(1));
    }

    private UUID reference(YearMonth month, UUID account) {
        return jdbc.queryForObject("SELECT transaction_id FROM interest_result WHERE account_id=? AND period=?", UUID.class, account, month.atDay(1));
    }

    private void assertBalance(UUID account, String amount) {
        assertEquals(amount, jdbc.queryForObject("SELECT balance FROM account WHERE id=?", String.class, account));
        assertEquals(0, new BigDecimal(amount).compareTo(jdbc.queryForObject("SELECT SUM(signed_amount) FROM account_entry WHERE account_id=?", BigDecimal.class, account)));
    }

    private void assertVolume(JsonNode row, UUID account, int count, String throughput) {
        assertEquals(jdbc.queryForObject("SELECT account_number FROM account WHERE id=?", String.class, account), row.get("accountNumber").asText());
        assertEquals(count, row.get("transactionCount").asInt());
        assertEquals(throughput, row.get("throughput").asText());
    }

    private URI uri(String path) { return URI.create("http://127.0.0.1:" + port + path); }

    private HttpClient login(String email) throws Exception {
        var client = HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build();
        String body = "email=" + URLEncoder.encode(email, StandardCharsets.UTF_8) + "&password=" + URLEncoder.encode(password, StandardCharsets.UTF_8);
        var response = client.send(HttpRequest.newBuilder(uri("/api/v1/auth/login")).timeout(Duration.ofSeconds(20))
            .header("X-CSRF-TOKEN", csrf(client)).header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(204, response.statusCode(), response.body());
        return client;
    }
    private HttpResponse<String> get(HttpClient client, String path) throws Exception {
        return client.send(HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(20)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }
    private JsonNode read(HttpClient client, String path) throws Exception {
        var response = get(client, path);
        assertEquals(200, response.statusCode(), response.body());
        return json.readTree(response.body());
    }
    private String csrf(HttpClient client) throws Exception { return read(client, "/api/v1/auth/csrf").get("token").asText(); }
    private HttpResponse<String> run(HttpClient client, String month) throws Exception {
        return client.send(HttpRequest.newBuilder(uri("/api/v1/admin/interest/runs")).timeout(Duration.ofSeconds(30))
            .header("X-CSRF-TOKEN", csrf(client)).header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(Map.of("month", month)))).build(), HttpResponse.BodyHandlers.ofString());
    }
}
