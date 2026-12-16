package com.northstar.banking.account;

import java.security.Principal;
import java.util.List;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {
    private final AccountService accounts;
    private final AccountOpeningService opening;
    public AccountController(AccountService accounts, AccountOpeningService opening) {
        this.accounts = accounts;
        this.opening = opening;
    }
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AccountService.AccountView open(@Valid @RequestBody OpenAccount request, Principal user) {
        return opening.open(user.getName(), request.type());
    }
    public record OpenAccount(@NotNull AccountOpeningService.AccountType type) {}
    @GetMapping public List<AccountService.AccountView> mine(Principal user) { return accounts.owned(user.getName()); }
    @GetMapping("/{id}") public AccountService.AccountView detail(@PathVariable UUID id, Principal user) {
        return accounts.ownedById(user.getName(), id);
    }
}
