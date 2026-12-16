package com.northstar.banking.demo;

import java.util.UUID;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.YearMonth;
import com.northstar.banking.common.BankCalendar;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "bank.demo.enabled", havingValue = "true")
public class DemoData implements ApplicationRunner {
    public static final String CUSTOMER = "11111111-1111-4111-8111-111111111111";
    public static final String SECOND_CUSTOMER = "22222222-2222-4222-8222-222222222222";
    public static final String SAVINGS = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa";
    public static final String CURRENT = "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb";
    public static final String OTHER_ACCOUNT = "cccccccc-cccc-4ccc-8ccc-cccccccccccc";
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final String password;
    private final String adminPassword;
    private final boolean secureCookies;
    private final Clock clock;
    private final boolean interestSample;
    public DemoData(JdbcTemplate jdbc, PasswordEncoder encoder, Clock clock, @Value("${bank.demo.password}") String password,
                    @Value("${bank.demo.admin-password:}") String adminPassword,
                    @Value("${server.servlet.session.cookie.secure}") boolean secureCookies,
                    @Value("${bank.demo.interest-sample:false}") boolean interestSample) {
        this.jdbc = jdbc; this.encoder = encoder; this.password = password;
        this.adminPassword = adminPassword.isBlank() && !secureCookies ? password : adminPassword;
        this.secureCookies = secureCookies;
        this.clock = clock; this.interestSample = interestSample;
    }
    @Override @Transactional public void run(ApplicationArguments args) {
        validatePassword("DEMO_PASSWORD", password);
        validatePassword("DEMO_ADMIN_PASSWORD", adminPassword);
        if (secureCookies && password.equals(adminPassword)) {
            throw new IllegalStateException("Hosted customer and administrator passwords must be different.");
        }
        user(CUSTOMER, "aarav@northstar.demo", "Aarav Sharma", "CUSTOMER");
        user(SECOND_CUSTOMER, "isha@northstar.demo", "Isha Mehta", "CUSTOMER");
        user("33333333-3333-4333-8333-333333333333", "admin@northstar.demo", "Bank administrator", "ADMIN");
        customer(CUSTOMER); customer(SECOND_CUSTOMER);
        account(SAVINGS, CUSTOMER, "100000000001", "SAVINGS");
        account(CURRENT, CUSTOMER, "100000000002", "CURRENT");
        account(OTHER_ACCOUNT, SECOND_CUSTOMER, "100000000003", "SAVINGS");
        if (interestSample) seedInterestSample();
    }

    private void seedInterestSample() {
        String userId = "44444444-4444-4444-8444-444444444444";
        UUID accountId = UUID.fromString("dddddddd-dddd-4ddd-8ddd-dddddddddddd");
        user(userId, "interest@northstar.demo", "Interest Demo", "CUSTOMER");
        customer(userId);
        YearMonth period = YearMonth.now(clock).minusMonths(1);
        var opened = BankCalendar.boundary(period.atDay(1).minusDays(1));
        BigDecimal amount = new BigDecimal("10000.00");
        int inserted = jdbc.update("""
            INSERT INTO account(id, customer_id, account_number, account_type, status, balance, created_at)
            SELECT ?, ?, nextval('account_number_seq')::text, 'SAVINGS', 'ACTIVE', ?, ?
            WHERE NOT EXISTS (SELECT 1 FROM account WHERE id = ?) ON CONFLICT (id) DO NOTHING
            """, accountId, UUID.fromString(userId), amount, opened, accountId);
        if (inserted == 0) return;
        UUID reference = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO bank_transaction(id, actor_id, request_id, operation, account_id, amount, posted_at)
            VALUES (?, ?, ?, 'DEPOSIT', ?, ?, ?)
            """, reference, UUID.fromString(userId), reference, accountId, amount, BankCalendar.boundary(period.atDay(10)));
        jdbc.update("INSERT INTO account_entry(transaction_id, account_id, signed_amount, balance_after) VALUES (?, ?, ?, ?)",
            reference, accountId, amount, amount);
    }
    private void user(String id, String email, String name, String role) {
        if (jdbc.queryForObject("SELECT count(*) FROM app_user WHERE email = ?", Integer.class, email) == 0) {
            jdbc.update("INSERT INTO app_user(id, email, password_hash, display_name, role) VALUES (?, ?, ?, ?, ?)",
                UUID.fromString(id), email, encoder.encode("ADMIN".equals(role) ? adminPassword : password), name, role);
        }
    }

    private void validatePassword(String setting, String candidate) {
        if (candidate.isBlank() || candidate.length() < 12 || candidate.getBytes(StandardCharsets.UTF_8).length > 72
                || (secureCookies && (candidate.startsWith("REPLACE_WITH_") || candidate.equals("Northstar!2026")))) {
            throw new IllegalStateException(setting + " must be a custom password of at least 12 characters and at most 72 UTF-8 bytes.");
        }
    }
    private void customer(String id) {
        jdbc.update("INSERT INTO customer(id, user_id) VALUES (?, ?) ON CONFLICT DO NOTHING", UUID.fromString(id), UUID.fromString(id));
    }
    private void account(String id, String owner, String number, String type) {
        jdbc.update("INSERT INTO account(id, customer_id, account_number, account_type, status) VALUES (?, ?, ?, ?, 'ACTIVE') ON CONFLICT DO NOTHING",
            UUID.fromString(id), UUID.fromString(owner), number, type);
    }
}
