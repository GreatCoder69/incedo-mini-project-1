package com.northstar.banking.common;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class ApiErrors {
    private static final Logger LOG = LoggerFactory.getLogger(ApiErrors.class);
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ProblemDetail> expected(ResponseStatusException ex, HttpServletRequest req) {
        return problem(ex.getStatusCode(), "RESOURCE_NOT_FOUND", ex.getReason(), req);
    }
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<ProblemDetail> invalid(HttpServletRequest req) {
        return problem(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "The request contains an invalid identifier.", req);
    }
    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> unexpected(Exception ex, HttpServletRequest req) {
        LOG.error("Request {} failed", req.getAttribute("requestId"), ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Something went wrong. Please try again.", req);
    }
    private ResponseEntity<ProblemDetail> problem(HttpStatusCode status, String code, String detail, HttpServletRequest req) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(status, detail);
        body.setProperty("code", code);
        body.setProperty("requestId", req.getAttribute("requestId"));
        return ResponseEntity.status(status).body(body);
    }
    @ExceptionHandler(BankProblem.class)
    ResponseEntity<ProblemDetail> banking(BankProblem ex, HttpServletRequest req) {
        return problem(ex.status(), ex.code(), ex.getMessage(), req);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ProblemDetail> validation(MethodArgumentNotValidException ex, HttpServletRequest req) {
        var errors = new java.util.LinkedHashMap<String, String>();
        ex.getBindingResult().getFieldErrors().forEach(e -> errors.putIfAbsent(e.getField(), e.getDefaultMessage()));
        var response = problem(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "Check the submitted fields and try again.", req);
        java.util.Objects.requireNonNull(response.getBody()).setProperty("fieldErrors", errors);
        return response;
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, org.springframework.web.bind.MissingRequestHeaderException.class})
    ResponseEntity<ProblemDetail> malformed(HttpServletRequest req) {
        return problem(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "The request is incomplete or uses an invalid format.", req);
    }
}
