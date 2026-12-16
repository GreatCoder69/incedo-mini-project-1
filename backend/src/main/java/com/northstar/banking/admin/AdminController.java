package com.northstar.banking.admin;

import java.util.Map;
import java.util.UUID;
import java.security.Principal;
import com.northstar.banking.common.Paging;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {
    private final JdbcTemplate jdbc;
    private final AdminAccounts administration;
    public AdminController(JdbcTemplate jdbc, AdminAccounts administration) {
        this.jdbc = jdbc;
        this.administration = administration;
    }
    @GetMapping("/summary")
    public Map<String, Long> summary() {
        return Map.of("customers", count("SELECT count(*) FROM customer"),
            "accounts", count("SELECT count(*) FROM account"),
            "activeAccounts", count("SELECT count(*) FROM account WHERE status = 'ACTIVE'"));
    }
    private long count(String sql) { return jdbc.queryForObject(sql, Long.class); }

    @GetMapping("/customers")
    public Paging.Slice<AdminAccounts.CustomerView> customers(@RequestParam(defaultValue = "") String q,
        @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return administration.customers(q, new Paging(page, size));
    }

    @GetMapping("/accounts")
    public Paging.Slice<AdminAccounts.AccountView> accounts(@RequestParam(defaultValue = "") String q,
        @RequestParam(required = false) AdminAccounts.Status status, @RequestParam(required = false) UUID customerId,
        @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return administration.accounts(q, status, customerId, new Paging(page, size));
    }

    @GetMapping("/accounts/{id}")
    public AdminAccounts.AccountDetail account(@PathVariable UUID id) { return administration.detail(id); }

    @PostMapping("/accounts/{id}/status")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void status(@PathVariable UUID id, @Valid @RequestBody StatusChange change, Principal principal) {
        administration.changeStatus(id, principal.getName(), change.action(), change.reason());
    }

    public record StatusChange(@NotNull AdminAccounts.Action action, @NotBlank @Size(max = 240) String reason) {}
}
