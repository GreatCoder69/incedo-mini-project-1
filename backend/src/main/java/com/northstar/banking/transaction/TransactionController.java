package com.northstar.banking.transaction;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.security.Principal;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/accounts/{accountId}/transactions")
public class TransactionController {
    private final TransactionService transactions;

    public TransactionController(TransactionService transactions) { this.transactions = transactions; }

    @PostMapping
    public TransactionService.Receipt post(@PathVariable UUID accountId, Principal principal,
        @RequestHeader("Idempotency-Key") UUID key, @Valid @RequestBody TransactionRequest request) {
        return transactions.post(principal.getName(), accountId, key, request);
    }

    public enum Operation { DEPOSIT, WITHDRAWAL, TRANSFER }
    public record TransactionRequest(@NotNull Operation operation,
        @NotBlank @Pattern(regexp = "[0-9]{1,6}(\\.[0-9]{1,2})?", message = "Enter an amount with up to two decimal places.") String amount,
        @Pattern(regexp = "[0-9]{12}", message = "Enter a 12-digit destination account number.") String destinationAccountNumber) {}
}
