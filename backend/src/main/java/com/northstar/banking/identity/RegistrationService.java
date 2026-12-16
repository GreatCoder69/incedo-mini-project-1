package com.northstar.banking.identity;

import com.northstar.banking.common.BankProblem;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RegistrationService {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;

    public RegistrationService(JdbcTemplate jdbc, PasswordEncoder encoder) {
        this.jdbc = jdbc;
        this.encoder = encoder;
    }

    @Transactional
    public void register(String displayName, String email, String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BankProblem(HttpStatus.BAD_REQUEST, "INVALID_PASSWORD", "Password must fit within 72 UTF-8 bytes.");
        }
        UUID id = UUID.randomUUID();
        int inserted = jdbc.update("""
            INSERT INTO app_user(id, email, password_hash, display_name, role)
            VALUES (?, ?, ?, ?, 'CUSTOMER') ON CONFLICT (email) DO NOTHING
            """, id, email.strip().toLowerCase(Locale.ROOT), encoder.encode(password), displayName.strip());
        if (inserted == 0) {
            throw new BankProblem(HttpStatus.CONFLICT, "EMAIL_UNAVAILABLE", "This email cannot be registered. Try signing in.");
        }
        jdbc.update("INSERT INTO customer(id, user_id) VALUES (?, ?)", UUID.randomUUID(), id);
    }
}
