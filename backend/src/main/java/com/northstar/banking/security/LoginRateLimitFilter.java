package com.northstar.banking.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.web.filter.OncePerRequestFilter;

// Single-instance demo safeguard. Shared/distributed rate limits are needed before scaling.
final class LoginRateLimitFilter extends OncePerRequestFilter {
    private final ConcurrentHashMap<String, Window> attempts = new ConcurrentHashMap<>();
    private final int attemptsPerMinute;
    LoginRateLimitFilter(int attemptsPerMinute) {
        if (attemptsPerMinute < 1) throw new IllegalArgumentException("Login rate limit must be positive.");
        this.attemptsPerMinute = attemptsPerMinute;
    }
    private record Window(long minute, int count) {}
    @Override protected boolean shouldNotFilter(HttpServletRequest req) {
        return !req.getMethod().equals("POST") || !(req.getServletPath().equals("/api/v1/auth/login")
            || req.getServletPath().equals("/api/v1/auth/register"));
    }
    @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        long minute = Instant.now().getEpochSecond() / 60;
        attempts.entrySet().removeIf(entry -> entry.getValue().minute() < minute);
        // Do not trust an arbitrary X-Forwarded-For header from a client.
        if (attempts.size() > 10000) {
            SecurityErrors.write(req, res, 429, "RATE_LIMITED", "Please try again in a minute.");
            return;
        }
        Window current = attempts.compute(req.getRemoteAddr(), (key, old) ->
            old == null || old.minute() != minute ? new Window(minute, 1) : new Window(minute, old.count() + 1));
        if (current.count() > attemptsPerMinute) {
            res.setHeader("Retry-After", "60");
            SecurityErrors.write(req, res, 429, "RATE_LIMITED", "Too many sign-in attempts. Please try again in a minute.");
            return;
        }
        chain.doFilter(req, res);
    }
}
