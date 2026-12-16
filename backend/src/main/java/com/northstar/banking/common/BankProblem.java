package com.northstar.banking.common;

import org.springframework.http.HttpStatus;

public final class BankProblem extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public BankProblem(HttpStatus status, String code, String detail) {
        super(detail);
        this.status = status;
        this.code = code;
    }

    public HttpStatus status() { return status; }
    public String code() { return code; }
}
