package com.northstar.banking.report;

import com.northstar.banking.common.BankProblem;
import com.northstar.banking.common.Paging;
import com.northstar.banking.interest.InterestRuns;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.security.Principal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin")
public class ReportController {
    private final BankReports reports;
    private final InterestRuns runs;

    public ReportController(BankReports reports, InterestRuns runs) { this.reports = reports; this.runs = runs; }

    @GetMapping("/reports/interest")
    public BankReports.MonthlyReport interest(@RequestParam(required = false) String month,
        @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return reports.monthlyInterest(month == null ? null : parseMonth(month), new Paging(page, size));
    }

    @PostMapping("/interest/runs")
    @ResponseStatus(HttpStatus.CREATED)
    public InterestRuns.RunSummary run(@Valid @RequestBody RunRequest request, Principal administrator) {
        return runs.manualRun(parseMonth(request.month()), administrator.getName());
    }

    @GetMapping("/reports/top-accounts")
    public BankReports.TopAccounts topAccounts(
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
        @RequestParam(defaultValue = "10") int limit) {
        return reports.topAccounts(from, to, limit);
    }

    private YearMonth parseMonth(String raw) {
        try {
            if (raw.matches("[0-9]{4}-[0-9]{2}")) return YearMonth.parse(raw);
        } catch (DateTimeParseException ignored) { /* Return a consistent validation error. */ }
        throw new BankProblem(HttpStatus.BAD_REQUEST, "INVALID_MONTH", "Enter a month in YYYY-MM format.");
    }

    public record RunRequest(@NotBlank String month) {}
}
