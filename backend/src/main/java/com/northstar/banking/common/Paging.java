package com.northstar.banking.common;

import java.util.List;
import org.springframework.http.HttpStatus;

public record Paging(int page, int size) {
    public Paging {
        if (page < 0 || size < 1 || size > 50) {
            throw new BankProblem(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Page must be nonnegative and page size must be between 1 and 50.");
        }
    }

    public long offset() { return (long) page * size; }

    public <T> Slice<T> slice(List<T> rows) {
        return new Slice<>(List.copyOf(rows.subList(0, Math.min(size, rows.size()))), page, size, rows.size() > size);
    }

    public record Slice<T>(List<T> items, int page, int size, boolean hasNext) {}
}
