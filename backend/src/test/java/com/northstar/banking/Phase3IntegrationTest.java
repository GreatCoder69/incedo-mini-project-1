package com.northstar.banking;

import static org.junit.jupiter.api.Assertions.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"spring.application.name=northstar-phase3-tests", "bank.demo.enabled=true",
        "server.servlet.session.cookie.secure=false", "server.address=127.0.0.1"})
class Phase3IntegrationTest {
    private final ObjectMapper json = new ObjectMapper();
    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Value("${bank.demo.password}") String password;

    @Test void statementKeepsBalancesAcrossDateFiltersTypeFiltersAndSnapshotPages() throws Exception {
        HttpClient customer = register("phase3-statement-" + UUID.randomUUID() + "@example.test");
        UUID account = open(customer);
        String path = "/api/v1/accounts/" + account + "/statement";
        var empty = read(customer, path, 200);
        assertEquals(0, empty.get("totalEntries").asInt());
        assertEquals("0.00", empty.get("closingBalance").asText());
        assertEquals(404, get(login("isha@northstar.demo"), path).statusCode());
        assertEquals(403, get(login("admin@northstar.demo"), path).statusCode());
        assertEquals(400, get(customer, path + "?from=2026-12-06&to=2026-12-05").statusCode());
        assertEquals(400, get(customer, path + "?page=-1").statusCode());

        var beforeMidnight = postMoney(customer, account, "DEPOSIT", "1000.00", null);
        var midnight = postMoney(customer, account, "WITHDRAWAL", "100.00", null);
        var sameDay = postMoney(customer, account, "DEPOSIT", "25.00", null);
        var nextDay = postMoney(customer, account, "WITHDRAWAL", "5.00", null);
        setPostedAt(beforeMidnight, "2026-12-04T18:29:59Z"); // 4 December in IST
        setPostedAt(midnight, "2026-12-04T18:30:00Z");       // 5 December in IST
        setPostedAt(sameDay, "2026-12-04T18:30:00Z");        // Tie on time, ordered by entry ID
        setPostedAt(nextDay, "2026-12-05T18:30:00Z");

        String dateRange = path + "?from=2026-12-05&to=2026-12-05";
        var day = read(customer, dateRange + "&size=1", 200);
        assertEquals("1000.00", day.get("openingBalance").asText());
        assertEquals("925.00", day.get("closingBalance").asText());
        assertEquals(2, day.get("totalEntries").asInt());
        assertEntry(day, sameDay, "CREDIT", "925.00");
        var daySecond = read(customer, dateRange + "&size=1&page=1&snapshot=" + day.get("snapshot").asText(), 200);
        assertEntry(daySecond, midnight, "DEBIT", "900.00");
        var filtered = read(customer, dateRange + "&type=DEPOSIT", 200);
        assertEquals(1, filtered.get("totalEntries").asInt());
        assertEquals("1000.00", filtered.get("openingBalance").asText());
        assertEquals("925.00", filtered.get("closingBalance").asText());
        assertEntry(filtered, sameDay, "CREDIT", "925.00");
        var outOfRange = read(customer, dateRange + "&page=2", 200);
        assertEquals(2, outOfRange.get("totalEntries").asInt());
        assertTrue(outOfRange.get("entries").isEmpty());

        var latest = read(customer, path + "?size=1", 200);
        assertEntry(latest, nextDay, "DEBIT", "920.00");
        var newDeposit = postMoney(customer, account, "DEPOSIT", "10.00", null);
        var pinned = read(customer, path + "?size=1&page=1&snapshot=" + latest.get("snapshot").asText(), 200);
        assertEquals(4, pinned.get("totalEntries").asInt());
        assertEntry(pinned, sameDay, "CREDIT", "925.00");
        assertEntry(read(customer, path + "?size=1", 200), newDeposit, "CREDIT", "930.00");
        var transferTarget = open(customer);
        String targetNumber = read(customer, "/api/v1/accounts/" + transferTarget, 200).get("accountNumber").asText();
        var transfer = postMoney(customer, account, "TRANSFER", "10.00", targetNumber);
        assertEntry(read(customer, path + "?type=TRANSFER", 200), transfer, "DEBIT", "920.00");
        assertEntry(read(customer, "/api/v1/accounts/" + transferTarget + "/statement?type=TRANSFER", 200), transfer, "CREDIT", "10.00");
    }

    @Test void adminSearchAndLifecycleProtectBalancesAndRetainTheAuditAndStatement() throws Exception {
        HttpClient admin = login("admin@northstar.demo");
        String email = "phase3-admin-" + UUID.randomUUID() + "@example.test";
        HttpClient customer = register(email);
        var account = open(customer);
        var otherAccount = open(customer);
        var accountPath = "/api/v1/admin/accounts/" + account;
        String number = read(customer, "/api/v1/accounts/" + account, 200).get("accountNumber").asText();
        assertEquals(403, get(customer, "/api/v1/admin/customers").statusCode());
        assertEquals(403, get(customer, accountPath).statusCode());
        assertEquals(403, change(customer, accountPath, "FREEZE", "Action denied").statusCode());
        assertEquals(403, admin.send(HttpRequest.newBuilder(uri(accountPath + "/status"))
            .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString("{}"))
            .build(), HttpResponse.BodyHandlers.ofString()).statusCode());
        String customersPath = "/api/v1/admin/customers?q=" + URLEncoder.encode(email.toUpperCase(java.util.Locale.ROOT), StandardCharsets.UTF_8);
        var customers = read(admin, customersPath, 200).get("items");
        assertEquals(1, customers.size());
        var customerId = customers.get(0).get("id").asText();
        var page = read(admin, "/api/v1/admin/accounts?customerId=" + customerId + "&size=1", 200);
        assertTrue(page.get("hasNext").asBoolean());
        assertEquals(1, page.get("items").size());
        assertNotEquals(page.get("items").get(0).get("id").asText(), read(admin,
            "/api/v1/admin/accounts?customerId=" + customerId + "&size=1&page=1", 200).get("items").get(0).get("id").asText());
        assertEquals(account.toString(), read(admin, "/api/v1/admin/accounts?q=" + number, 200).get("items").get(0).get("id").asText());

        postMoney(customer, account, "DEPOSIT", "20.00", null);
        postMoney(customer, otherAccount, "DEPOSIT", "20.00", null);
        assertEquals(409, change(admin, accountPath, "CLOSE", "Not yet at zero").statusCode());
        assertEquals(400, change(admin, accountPath, "FREEZE", "   ").statusCode());
        assertEquals(204, change(admin, accountPath, "FREEZE", "Review demo account").statusCode());
        assertEquals(409, change(admin, accountPath, "FREEZE", "Duplicate action").statusCode());
        assertEquals(409, money(customer, account, "DEPOSIT", "1", null).statusCode());
        assertEquals(409, money(customer, account, "WITHDRAWAL", "1", null).statusCode());
        assertEquals(409, money(customer, otherAccount, "TRANSFER", "1", number).statusCode());
        assertEquals(409, change(admin, accountPath, "CLOSE", "Frozen accounts must be active first").statusCode());
        var frozen = read(admin, "/api/v1/admin/accounts?q=" + number + "&status=FROZEN", 200).get("items");
        assertEquals("FROZEN", frozen.get(0).get("status").asText());
        assertEquals("20.00", frozen.get(0).get("balance").asText());
        assertEquals("20.00", read(customer, "/api/v1/accounts/" + otherAccount, 200).get("balance").asText());
        assertEquals(204, change(admin, accountPath, "UNFREEZE", "Review complete").statusCode());
        UUID withdrawal = postMoney(customer, account, "WITHDRAWAL", "20.00", null);
        assertEquals(204, change(admin, accountPath, "CLOSE", "Customer requested closure").statusCode());
        assertEquals(409, change(admin, accountPath, "UNFREEZE", "Reopen attempted").statusCode());
        assertEquals(409, money(customer, account, "DEPOSIT", "1", null).statusCode());
        var detail = read(admin, accountPath, 200);
        assertEquals("CLOSED", detail.get("account").get("status").asText());
        assertEquals(3, detail.get("audit").size());
        var close = detail.get("audit").get(0);
        assertEquals("ACTIVE", close.get("previousStatus").asText());
        assertEquals("CLOSED", close.get("newStatus").asText());
        assertEquals("admin@northstar.demo", close.get("actorEmail").asText());
        assertEquals("Customer requested closure", close.get("reason").asText());
        assertFalse(close.get("changedAt").asText().isBlank());
        var statement = read(customer, "/api/v1/accounts/" + account + "/statement", 200);
        assertEquals(2, statement.get("totalEntries").asInt());
        assertEntry(statement, withdrawal, "DEBIT", "0.00");
    }

    @Test void closingAndDepositingConcurrentlyCannotLeaveFundsInAClosedAccount() throws Exception {
        HttpClient admin = login("admin@northstar.demo");
        HttpClient customer = register("phase3-race-" + UUID.randomUUID() + "@example.test");
        UUID account = open(customer);
        String adminPath = "/api/v1/admin/accounts/" + account;
        var close = request(admin, adminPath + "/status", Map.of("action", "CLOSE", "reason", "Race check"), false);
        var deposit = request(customer, "/api/v1/accounts/" + account + "/transactions", Map.of("operation", "DEPOSIT", "amount", "10.00"), true);
        var closeResult = admin.sendAsync(close, HttpResponse.BodyHandlers.ofString());
        var depositResult = customer.sendAsync(deposit, HttpResponse.BodyHandlers.ofString());
        CompletableFuture.allOf(closeResult, depositResult).get(20, TimeUnit.SECONDS);
        var outcome = List.of(closeResult.join().statusCode(), depositResult.join().statusCode());
        var current = read(admin, adminPath, 200).get("account");
        if (outcome.equals(List.of(204, 409))) {
            assertEquals("CLOSED", current.get("status").asText());
            assertEquals("0.00", current.get("balance").asText());
        } else {
            assertEquals(List.of(409, 200), outcome);
            assertEquals("ACTIVE", current.get("status").asText());
            assertEquals("10.00", current.get("balance").asText());
        }
    }

    private URI uri(String path) { return URI.create("http://127.0.0.1:" + port + path); }

    private HttpClient login(String email) throws Exception {
        var client = HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build();
        String body = "email=" + URLEncoder.encode(email, StandardCharsets.UTF_8) + "&password=" + URLEncoder.encode(password, StandardCharsets.UTF_8);
        var response = client.send(HttpRequest.newBuilder(uri("/api/v1/auth/login")).timeout(Duration.ofSeconds(15))
            .header("X-CSRF-TOKEN", csrf(client)).header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(204, response.statusCode(), response.body());
        return client;
    }

    private HttpClient register(String email) throws Exception {
        var client = HttpClient.newBuilder().cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build();
        var registration = client.send(request(client, "/api/v1/auth/register",
            Map.of("email", email, "displayName", "Phase Three Test", "password", password), false), HttpResponse.BodyHandlers.ofString());
        assertEquals(201, registration.statusCode(), registration.body());
        return login(email);
    }

    private HttpResponse<String> get(HttpClient client, String path) throws Exception {
        return client.send(HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(15)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }
    private JsonNode read(HttpClient client, String path, int status) throws Exception {
        var response = get(client, path);
        assertEquals(status, response.statusCode(), response.body());
        return json.readTree(response.body());
    }
    private String csrf(HttpClient client) throws Exception { return read(client, "/api/v1/auth/csrf", 200).get("token").asText(); }
    private HttpRequest request(HttpClient client, String path, Map<String, String> body, boolean useKey) throws Exception {
        var request = HttpRequest.newBuilder(uri(path)).timeout(Duration.ofSeconds(15))
            .header("Content-Type", "application/json").header("X-CSRF-TOKEN", csrf(client));
        if (useKey) request.header("Idempotency-Key", UUID.randomUUID().toString());
        return request.POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build();
    }
    private UUID open(HttpClient client) throws Exception {
        var result = client.send(request(client, "/api/v1/accounts", Map.of("type", "CURRENT"), false), HttpResponse.BodyHandlers.ofString());
        assertEquals(201, result.statusCode(), result.body());
        return UUID.fromString(json.readTree(result.body()).get("id").asText());
    }
    private HttpResponse<String> change(HttpClient client, String path, String action, String reason) throws Exception {
        return client.send(request(client, path + "/status", Map.of("action", action, "reason", reason), false), HttpResponse.BodyHandlers.ofString());
    }
    private HttpResponse<String> money(HttpClient client, UUID account, String operation, String amount, String destination) throws Exception {
        var body = destination == null ? Map.of("operation", operation, "amount", amount)
            : Map.of("operation", operation, "amount", amount, "destinationAccountNumber", destination);
        return client.send(request(client, "/api/v1/accounts/" + account + "/transactions", body, true), HttpResponse.BodyHandlers.ofString());
    }
    private UUID postMoney(HttpClient client, UUID account, String operation, String amount, String destination) throws Exception {
        var response = money(client, account, operation, amount, destination);
        assertEquals(200, response.statusCode(), response.body());
        return UUID.fromString(json.readTree(response.body()).get("reference").asText());
    }
    private void setPostedAt(UUID id, String timestamp) {
        assertEquals(1, jdbc.update("UPDATE bank_transaction SET posted_at=? WHERE id=?", OffsetDateTime.parse(timestamp), id));
    }
    private void assertEntry(JsonNode statement, UUID reference, String direction, String balance) {
        var entry = statement.get("entries").get(0);
        assertEquals(reference.toString(), entry.get("reference").asText());
        assertEquals(direction, entry.get("direction").asText());
        assertEquals(balance, entry.get("runningBalance").asText());
    }
}
