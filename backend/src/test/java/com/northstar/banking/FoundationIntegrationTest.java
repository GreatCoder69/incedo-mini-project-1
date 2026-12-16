package com.northstar.banking;

import static org.junit.jupiter.api.Assertions.*;
import com.northstar.banking.demo.DemoData;
import java.net.*;
import java.net.http.*;
import java.util.UUID;
import java.util.List;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"bank.demo.enabled=true", "server.servlet.session.cookie.secure=false", "server.address=127.0.0.1"})
class FoundationIntegrationTest {
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Value("${bank.demo.password}") String password;

    private HttpClient client() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build();
    }
    private URI uri(String path) { return URI.create("http://127.0.0.1:" + port + path); }
    private HttpResponse<String> get(HttpClient client, String path) throws Exception {
        return client.send(HttpRequest.newBuilder(uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }
    private String token(HttpClient client) throws Exception {
        var response = get(client, "/api/v1/auth/csrf");
        assertEquals(200, response.statusCode());
        var matcher = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(response.body());
        assertTrue(matcher.find());
        return matcher.group(1);
    }
    private HttpResponse<String> post(HttpClient client, String path, String body, String csrf) throws Exception {
        var builder = HttpRequest.newBuilder(uri(path)).header("Content-Type", "application/x-www-form-urlencoded");
        if (csrf != null) builder.header("X-CSRF-TOKEN", csrf);
        return client.send(builder.POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }
    private HttpClient login(String email) throws Exception {
        var client = client();
        var response = post(client, "/api/v1/auth/login", "email=" + URLEncoder.encode(email, java.nio.charset.StandardCharsets.UTF_8)
            + "&password=" + URLEncoder.encode(password, java.nio.charset.StandardCharsets.UTF_8), token(client));
        assertEquals(204, response.statusCode(), response.body());
        return client;
    }

    private HttpResponse<String> jsonPost(HttpClient client, String path, String body, UUID key) throws Exception {
        return client.send(jsonRequest(path, body, token(client), key), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest jsonRequest(String path, String body, String csrf, UUID key) {
        var request = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(15))
            .header("Content-Type", "application/json").header("X-CSRF-TOKEN", csrf);
        if (key != null) request.header("Idempotency-Key", key.toString());
        return request.POST(HttpRequest.BodyPublishers.ofString(body)).build();
    }

    private String field(String body, String name) {
        var matcher = Pattern.compile("\"" + name + "\"\\s*:\\s*\"([^\"]+)\"").matcher(body);
        assertTrue(matcher.find(), body);
        return matcher.group(1);
    }

    private String registration(String email) {
        // Local test password is environment-configured and is never printed.
        String escaped = password.replace("\\", "\\\\").replace("\"", "\\\"");
        return "{\"email\":\"" + email + "\",\"displayName\":\"Test Customer\",\"password\":\"" + escaped + "\",\"role\":\"ADMIN\"}";
    }

    private HttpClient newCustomer() throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        var created = jsonPost(client(), "/api/v1/auth/register", registration(email), null);
        assertEquals(201, created.statusCode(), created.body());
        return login(email);
    }

    private record TestAccount(UUID id, String number) {
        String transactions() { return "/api/v1/accounts/" + id + "/transactions"; }
    }

    private TestAccount open(HttpClient client, String type) throws Exception {
        var response = jsonPost(client, "/api/v1/accounts", "{\"type\":\"" + type + "\"}", null);
        assertEquals(201, response.statusCode(), response.body());
        assertEquals("0.00", field(response.body(), "balance"));
        assertEquals(type, field(response.body(), "type"));
        return new TestAccount(UUID.fromString(field(response.body(), "id")), field(response.body(), "accountNumber"));
    }

    private String command(String operation, String amount, String destination) {
        return "{\"operation\":\"" + operation + "\",\"amount\":\"" + amount + "\""
            + (destination == null ? "" : ",\"destinationAccountNumber\":\"" + destination + "\"") + "}";
    }

    private void assertReconciled(TestAccount account, String expected) {
        BigDecimal balance = jdbc.queryForObject("SELECT balance FROM account WHERE id=?", BigDecimal.class, account.id());
        assertEquals(expected, balance.toPlainString());
        BigDecimal entries = jdbc.queryForObject("SELECT COALESCE(SUM(signed_amount),0.00) FROM account_entry WHERE account_id=?", BigDecimal.class, account.id());
        assertEquals(0, balance.compareTo(entries));
    }

    @Test void anonymousCannotReadAccountsOrAdmin() throws Exception {
        assertEquals(401, get(client(), "/api/v1/accounts").statusCode());
        assertEquals(401, get(client(), "/api/v1/admin/summary").statusCode());
    }
    @Test void csrfIsRequiredForLogin() throws Exception {
        assertEquals(403, post(client(), "/api/v1/auth/login", "email=test&password=test", null).statusCode());
    }
    @Test void invalidCredentialsDoNotAuthenticate() throws Exception {
        var client = client();
        var response = post(client, "/api/v1/auth/login", "email=aarav%40northstar.demo&password=incorrect", token(client));
        assertEquals(401, response.statusCode());
        assertTrue(response.body().contains("INVALID_CREDENTIALS"));
        assertEquals(401, get(client, "/api/v1/auth/me").statusCode());
    }
    @Test void customerSeesOnlyOwnedAccountsAndNoPasswordHash() throws Exception {
        var client = login("aarav@northstar.demo");
        var response = get(client, "/api/v1/accounts");
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains(DemoData.SAVINGS));
        assertTrue(response.body().contains(DemoData.CURRENT));
        assertFalse(response.body().contains(DemoData.OTHER_ACCOUNT));
        assertTrue(response.body().contains("\"balance\":\"0.00\""));
        var me = get(client, "/api/v1/auth/me");
        assertFalse(me.body().contains("password"));
        assertTrue(me.body().contains("CUSTOMER"));
    }
    @Test void crossCustomerAndMissingAccountBothReturn404() throws Exception {
        var client = login("aarav@northstar.demo");
        assertEquals(404, get(client, "/api/v1/accounts/" + DemoData.OTHER_ACCOUNT).statusCode());
        assertEquals(404, get(client, "/api/v1/accounts/" + UUID.randomUUID()).statusCode());
        assertEquals(400, get(client, "/api/v1/accounts/not-a-uuid").statusCode());
    }
    @Test void customerCannotAccessAdminSummary() throws Exception {
        assertEquals(403, get(login("aarav@northstar.demo"), "/api/v1/admin/summary").statusCode());
    }
    @Test void adminCanReadSummaryButCannotUseCustomerEndpoints() throws Exception {
        var client = login("admin@northstar.demo");
        var response = get(client, "/api/v1/admin/summary");
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("\"customers\":" + jdbc.queryForObject("SELECT count(*) FROM customer", Long.class)));
        assertTrue(response.body().contains("\"accounts\":" + jdbc.queryForObject("SELECT count(*) FROM account", Long.class)));
        assertEquals(403, get(client, "/api/v1/accounts").statusCode());
    }
    @Test void logoutInvalidatesSessionAndRequiresCsrf() throws Exception {
        var client = login("aarav@northstar.demo");
        assertEquals(403, post(client, "/api/v1/auth/logout", "", null).statusCode());
        assertEquals(204, post(client, "/api/v1/auth/logout", "", token(client)).statusCode());
        assertEquals(401, get(client, "/api/v1/auth/me").statusCode());
        assertEquals(401, get(client, "/api/v1/accounts").statusCode());
    }
    @Test void databaseRejectsNegativeBalances() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
            "UPDATE account SET balance=-0.01 WHERE id=?", UUID.fromString(DemoData.SAVINGS)));
        assertEquals("0.00", jdbc.queryForObject("SELECT balance FROM account WHERE id=?", java.math.BigDecimal.class,
            UUID.fromString(DemoData.SAVINGS)).toPlainString());
    }
    @Test void databaseRejectsDuplicateAccountNumbers() {
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
            "INSERT INTO account(id, customer_id, account_number, account_type, status) VALUES (?, ?, '100000000001', 'SAVINGS', 'ACTIVE')",
            UUID.randomUUID(), UUID.fromString(DemoData.CUSTOMER)));
    }
    @Test void passwordsAreHashedAndHealthDoesNotExposeDatabaseDetails() throws Exception {
        var hash = jdbc.queryForObject("SELECT password_hash FROM app_user WHERE email='aarav@northstar.demo'", String.class);
        assertNotEquals(password, hash);
        assertTrue(hash.startsWith("$2"));
        var response = get(client(), "/actuator/health");
        assertEquals(200, response.statusCode());
        assertFalse(response.body().contains("jdbc"));
        assertTrue(response.headers().firstValue("X-Request-ID").isPresent());
        assertTrue(response.headers().firstValue("Content-Security-Policy").isPresent());
    }

    @Test void registrationCreatesCustomerOnlyAndRejectsDuplicateEmail() throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        var anonymous = client();
        var response = jsonPost(anonymous, "/api/v1/auth/register", registration(email.toUpperCase(java.util.Locale.ROOT)), null);
        assertEquals(201, response.statusCode(), response.body());
        assertEquals(409, jsonPost(anonymous, "/api/v1/auth/register", registration(email), null).statusCode());
        var customer = login(email);
        assertEquals("CUSTOMER", field(get(customer, "/api/v1/auth/me").body(), "role"));
        assertEquals("[]", get(customer, "/api/v1/accounts").body());
        var savings = open(customer, "SAVINGS");
        var current = open(customer, "CURRENT");
        assertNotEquals(savings.number(), current.number());
        assertEquals(403, jsonPost(login("admin@northstar.demo"), "/api/v1/accounts", "{\"type\":\"SAVINGS\"}", null).statusCode());
    }

    @Test void transfersCreateTwoEntriesAndFailuresPreserveBalances() throws Exception {
        var customer = newCustomer();
        var recipient = newCustomer();
        var source = open(customer, "SAVINGS");
        var target = open(recipient, "CURRENT");
        assertEquals(404, jsonPost(recipient, source.transactions(), command("WITHDRAWAL", "1", null), UUID.randomUUID()).statusCode());
        assertEquals(400, jsonPost(customer, source.transactions(), command("DEPOSIT", "1.001", null), UUID.randomUUID()).statusCode());
        assertEquals(400, jsonPost(customer, source.transactions(), command("DEPOSIT", "0", null), UUID.randomUUID()).statusCode());
        assertEquals(400, jsonPost(customer, source.transactions(), command("DEPOSIT", "100000.01", null), UUID.randomUUID()).statusCode());
        assertEquals(400, jsonPost(customer, source.transactions(), command("DEPOSIT", "1.00", null), null).statusCode());
        assertEquals(200, jsonPost(customer, source.transactions(), command("DEPOSIT", "1000.50", null), UUID.randomUUID()).statusCode());
        assertEquals(200, jsonPost(customer, source.transactions(), command("WITHDRAWAL", "100.25", null), UUID.randomUUID()).statusCode());
        UUID failedKey = UUID.randomUUID();
        var declined = jsonPost(customer, source.transactions(), command("TRANSFER", "901.00", target.number()), failedKey);
        assertEquals(409, declined.statusCode());
        assertEquals("INSUFFICIENT_FUNDS", field(declined.body(), "code"));
        assertReconciled(source, "900.25");
        assertReconciled(target, "0.00");
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM bank_transaction WHERE request_id=?", Integer.class, failedKey));

        var transfer = jsonPost(customer, source.transactions(), command("TRANSFER", "300.10", target.number()), UUID.randomUUID());
        assertEquals(200, transfer.statusCode(), transfer.body());
        UUID reference = UUID.fromString(field(transfer.body(), "reference"));
        assertEquals(List.of(new BigDecimal("-300.10"), new BigDecimal("300.10")), jdbc.queryForList(
            "SELECT signed_amount FROM account_entry WHERE transaction_id=? ORDER BY signed_amount", BigDecimal.class, reference));
        assertReconciled(source, "600.15");
        assertReconciled(target, "300.10");
        assertEquals(200, jsonPost(customer, source.transactions(), command("WITHDRAWAL", "600.15", null), UUID.randomUUID()).statusCode());
        assertReconciled(source, "0.00");
    }

    @Test void parallelDuplicateRequestsReturnSameReceiptAndParallelWithdrawalsDoNotOverdraw() throws Exception {
        var customer = newCustomer();
        var source = open(customer, "SAVINGS");
        String csrf = token(customer);
        UUID key = UUID.randomUUID();
        var same = jsonRequest(source.transactions(), command("DEPOSIT", "1000.00", null), csrf, key);
        var deposits = concurrent(customer, same, same);
        assertEquals(List.of(200, 200), deposits.stream().map(HttpResponse::statusCode).toList());
        assertEquals(deposits.getFirst().body(), deposits.getLast().body());
        assertReconciled(source, "1000.00");
        assertEquals(409, jsonPost(customer, source.transactions(), command("DEPOSIT", "999.00", null), key).statusCode());

        String withdrawal = command("WITHDRAWAL", "800.00", null);
        var withdrawals = concurrent(customer, jsonRequest(source.transactions(), withdrawal, csrf, UUID.randomUUID()),
            jsonRequest(source.transactions(), withdrawal, csrf, UUID.randomUUID()));
        assertEquals(List.of(200, 409), withdrawals.stream().map(HttpResponse::statusCode).sorted().toList());
        assertReconciled(source, "200.00");
        var replay = jsonPost(customer, source.transactions(), command("DEPOSIT", "1000", null), key);
        assertEquals(deposits.getFirst().body(), replay.body());
    }

    @Test void simultaneousOppositeTransfersUseConsistentLockOrder() throws Exception {
        var customer = newCustomer();
        var a = open(customer, "SAVINGS");
        var b = open(customer, "CURRENT");
        assertEquals(200, jsonPost(customer, a.transactions(), command("DEPOSIT", "100", null), UUID.randomUUID()).statusCode());
        assertEquals(200, jsonPost(customer, b.transactions(), command("DEPOSIT", "100", null), UUID.randomUUID()).statusCode());
        String csrf = token(customer);
        var results = concurrent(customer,
            jsonRequest(a.transactions(), command("TRANSFER", "50", b.number()), csrf, UUID.randomUUID()),
            jsonRequest(b.transactions(), command("TRANSFER", "20", a.number()), csrf, UUID.randomUUID()));
        assertEquals(List.of(200, 200), results.stream().map(HttpResponse::statusCode).toList());
        assertReconciled(a, "70.00");
        assertReconciled(b, "130.00");
    }

    private List<HttpResponse<String>> concurrent(HttpClient client, HttpRequest first, HttpRequest second) throws Exception {
        var a = client.sendAsync(first, HttpResponse.BodyHandlers.ofString());
        var b = client.sendAsync(second, HttpResponse.BodyHandlers.ofString());
        CompletableFuture.allOf(a, b).get(20, TimeUnit.SECONDS);
        return List.of(a.join(), b.join());
    }
}
