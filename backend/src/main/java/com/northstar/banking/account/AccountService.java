package com.northstar.banking.account;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
public class AccountService {
    private final AccountRepository accounts;
    public AccountService(AccountRepository accounts) { this.accounts = accounts; }
    public List<AccountView> owned(String email) {
        return accounts.findOwned(email).stream().map(AccountView::from).toList();
    }
    public AccountView ownedById(String email, UUID id) {
        return owned(email).stream().filter(a -> a.id().equals(id)).findFirst()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found."));
    }
    public record AccountView(UUID id, String accountNumber, String type, String status,
                              String currency, String balance, Instant openedAt) {
        static AccountView from(Account a) {
            return new AccountView(a.getId(), a.getAccountNumber(), a.getAccountType(), a.getStatus(),
                a.getCurrency(), a.getBalance().toPlainString(), a.getCreatedAt());
        }
    }
}
