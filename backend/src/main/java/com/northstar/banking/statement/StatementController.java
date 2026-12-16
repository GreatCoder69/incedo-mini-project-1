package com.northstar.banking.statement;

import com.northstar.banking.common.Paging;
import java.security.Principal;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/accounts/{accountId}/statement")
public class StatementController {
    private final StatementService statements;

    public StatementController(StatementService statements) { this.statements = statements; }

    @GetMapping
    public StatementService.Statement statement(@PathVariable UUID accountId, Principal principal,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
        @RequestParam(required = false) StatementService.Kind type,
        @RequestParam(required = false) Long snapshot,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "10") int size) {
        return statements.read(principal.getName(), accountId, from, to, type, snapshot, new Paging(page, size));
    }
}
