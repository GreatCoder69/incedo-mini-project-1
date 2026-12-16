package com.northstar.banking.transaction;

import com.northstar.banking.common.BankProblem;
import com.northstar.banking.transaction.TransactionController.Operation;
import com.northstar.banking.transaction.TransactionController.TransactionRequest;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransactionService {
    private static final BigDecimal LIMIT = new BigDecimal("100000.00");
    private static final BigDecimal MAX_BALANCE = new BigDecimal("99999999999999999.99");
    private final JdbcTemplate jdbc;

    public TransactionService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Transactional
    public Receipt post(String email, UUID accountId, UUID key, TransactionRequest request) {
        BigDecimal amount = new BigDecimal(request.amount()).setScale(2);
        if (amount.signum() <= 0 || amount.compareTo(LIMIT) > 0) {
            throw new BankProblem(HttpStatus.BAD_REQUEST, "INVALID_AMOUNT", "Enter an amount from ₹0.01 to ₹1,00,000.00.");
        }
        boolean transfer = request.operation() == Operation.TRANSFER;
        if (transfer != (request.destinationAccountNumber() != null)) {
            throw new BankProblem(HttpStatus.BAD_REQUEST, "INVALID_DESTINATION", "Provide a destination account number only for transfers.");
        }

        List<UUID> owners = jdbc.query("""
            SELECT u.id FROM app_user u JOIN customer c ON c.user_id = u.id
            JOIN account a ON a.customer_id = c.id WHERE u.email = ? AND a.id = ?
            """, (rs, row) -> rs.getObject("id", UUID.class), email, accountId);
        if (owners.isEmpty()) throw new BankProblem(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account not found.");
        UUID actorId = owners.getFirst();
        UUID destinationId = transfer ? destination(request.destinationAccountNumber()) : null;
        if (accountId.equals(destinationId)) {
            throw new BankProblem(HttpStatus.BAD_REQUEST, "SAME_ACCOUNT", "Choose a different destination account.");
        }

        // Claim the actor's request key in the same transaction as the ledger changes.
        UUID transactionId = UUID.randomUUID();
        int inserted = jdbc.update("""
            INSERT INTO bank_transaction(id, actor_id, request_id, operation, account_id, destination_id, amount)
            VALUES (?, ?, ?, ?, ?, ?, ?) ON CONFLICT (actor_id, request_id) DO NOTHING
            """, transactionId, actorId, key, request.operation().name(), accountId, destinationId, amount);
        if (inserted == 0) return replay(actorId, key, request.operation(), accountId, destinationId, amount);

        // NO KEY UPDATE is compatible with the foreign keys' KEY SHARE locks. All writes
        // acquire account row locks in database UUID order before inspecting the balances.
        var locked = jdbc.query("""
            SELECT id, account_number, status, balance FROM account
            WHERE id IN (?, ?) ORDER BY id FOR NO KEY UPDATE
            """, (rs, row) -> new LockedAccount(rs.getObject("id", UUID.class),
            rs.getString("account_number"), rs.getString("status"), rs.getBigDecimal("balance")),
            accountId, transfer ? destinationId : accountId);
        LockedAccount source = locked.stream().filter(a -> a.id().equals(accountId)).findFirst().orElseThrow();
        LockedAccount target = transfer ? locked.stream().filter(a -> a.id().equals(destinationId)).findFirst().orElseThrow() : null;
        requireActive(source);
        if (target != null) requireActive(target);

        BigDecimal delta = request.operation() == Operation.DEPOSIT ? amount : amount.negate();
        BigDecimal newBalance = balanceAfter(source, delta);
        BigDecimal targetBalance = target == null ? null : balanceAfter(target, amount);
        Instant postedAt = jdbc.queryForObject("""
            UPDATE bank_transaction SET posted_at = clock_timestamp() WHERE id = ? RETURNING posted_at
            """, OffsetDateTime.class, transactionId).toInstant();
        recordEntry(transactionId, source, delta, newBalance);
        if (target != null) recordEntry(transactionId, target, amount, targetBalance);
        return new Receipt(transactionId, request.operation().name(), source.number(),
            target == null ? null : target.number(), amount.toPlainString(), newBalance.toPlainString(), postedAt);
    }

    private UUID destination(String accountNumber) {
        return jdbc.query("SELECT id FROM account WHERE account_number = ?", (rs, row) -> rs.getObject("id", UUID.class), accountNumber)
            .stream().findFirst().orElseThrow(() -> new BankProblem(HttpStatus.NOT_FOUND, "DESTINATION_NOT_FOUND", "Destination account not found."));
    }

    private Receipt replay(UUID actorId, UUID key, Operation operation, UUID accountId, UUID destinationId, BigDecimal amount) {
        return jdbc.queryForObject("""
            SELECT t.*, a.account_number, d.account_number AS destination_number, e.balance_after
            FROM bank_transaction t JOIN account a ON a.id = t.account_id
            JOIN account_entry e ON e.transaction_id = t.id AND e.account_id = t.account_id
            LEFT JOIN account d ON d.id = t.destination_id
            WHERE t.actor_id = ? AND t.request_id = ?
            """, (rs, row) -> {
                if (!operation.name().equals(rs.getString("operation")) || !accountId.equals(rs.getObject("account_id", UUID.class))
                    || !Objects.equals(destinationId, rs.getObject("destination_id", UUID.class)) || amount.compareTo(rs.getBigDecimal("amount")) != 0) {
                    throw new BankProblem(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT", "This request key was already used for a different transaction.");
                }
                return new Receipt(rs.getObject("id", UUID.class), rs.getString("operation"), rs.getString("account_number"),
                    rs.getString("destination_number"), rs.getBigDecimal("amount").toPlainString(),
                    rs.getBigDecimal("balance_after").toPlainString(), rs.getObject("posted_at", OffsetDateTime.class).toInstant());
            }, actorId, key);
    }

    private void requireActive(LockedAccount account) {
        if (!"ACTIVE".equals(account.status())) {
            throw new BankProblem(HttpStatus.CONFLICT, "ACCOUNT_INACTIVE", "Money movements require active accounts.");
        }
    }

    private BigDecimal balanceAfter(LockedAccount account, BigDecimal delta) {
        BigDecimal result = account.balance().add(delta);
        if (result.signum() < 0) throw new BankProblem(HttpStatus.CONFLICT, "INSUFFICIENT_FUNDS", "Insufficient funds for this transaction.");
        if (result.compareTo(MAX_BALANCE) > 0) throw new BankProblem(HttpStatus.CONFLICT, "BALANCE_LIMIT", "This transaction exceeds the account balance limit.");
        return result;
    }

    private void recordEntry(UUID transactionId, LockedAccount account, BigDecimal delta, BigDecimal newBalance) {
        jdbc.update("UPDATE account SET balance = ?, version = version + 1 WHERE id = ?", newBalance, account.id());
        jdbc.update("INSERT INTO account_entry(transaction_id, account_id, signed_amount, balance_after) VALUES (?, ?, ?, ?)",
            transactionId, account.id(), delta, newBalance);
    }

    private record LockedAccount(UUID id, String number, String status, BigDecimal balance) {}
    public record Receipt(UUID reference, String operation, String accountNumber, String destinationAccountNumber,
                          String amount, String balanceAfter, Instant postedAt) {}
}
