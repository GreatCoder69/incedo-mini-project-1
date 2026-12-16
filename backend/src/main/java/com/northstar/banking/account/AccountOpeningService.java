package com.northstar.banking.account;

import com.northstar.banking.common.BankProblem;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountOpeningService {
    public enum AccountType { SAVINGS, CURRENT }

    private final JdbcTemplate jdbc;
    private final AccountService accounts;

    public AccountOpeningService(JdbcTemplate jdbc, AccountService accounts) {
        this.jdbc = jdbc;
        this.accounts = accounts;
    }

    @Transactional
    public AccountService.AccountView open(String email, AccountType type) {
        UUID id = UUID.randomUUID();
        int rows = jdbc.update("""
            INSERT INTO account(id, customer_id, account_number, account_type, status)
            SELECT ?, c.id, nextval('account_number_seq')::text, ?, 'ACTIVE'
            FROM customer c JOIN app_user u ON u.id = c.user_id WHERE u.email = ?
            """, id, type.name(), email);
        if (rows != 1) {
            throw new BankProblem(HttpStatus.FORBIDDEN, "CUSTOMER_REQUIRED", "A customer profile is required to open an account.");
        }
        return accounts.ownedById(email, id);
    }
}
