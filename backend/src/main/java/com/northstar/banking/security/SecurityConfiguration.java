package com.northstar.banking.security;

import com.northstar.banking.identity.UserRepository;
import java.util.Locale;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
public class SecurityConfiguration {
    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(12); }

    @Bean UserDetailsService userDetails(UserRepository users) {
        return email -> users.findByEmail(email.strip().toLowerCase(Locale.ROOT))
            .map(u -> User.withUsername(u.getEmail()).password(u.getPasswordHash())
                .roles(u.getRole()).disabled(!u.isEnabled()).build())
            .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
    }

    @Bean SecurityFilterChain security(HttpSecurity http, @Value("${bank.auth.attempts-per-minute:20}") int attemptsPerMinute) throws Exception {
        // Default session-backed CSRF protection is kept enabled. The SPA fetches a fresh
        // token on startup and after authentication, then sends it on every mutation.
        http.authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/v1/auth/csrf", "/api/v1/system", "/actuator/health").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/register").permitAll()
                .requestMatchers("/api/v1/admin/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").hasRole("ADMIN")
                .requestMatchers("/api/v1/accounts/**").hasRole("CUSTOMER")
                .requestMatchers("/api/**").authenticated()
                .requestMatchers(HttpMethod.GET, "/", "/index.html", "/login", "/register", "/dashboard", "/admin", "/admin/reports", "/accounts/**",
                    "/*.js", "/*.css", "/*.ico", "/*.svg", "/assets/**", "/media/**", "/error").permitAll()
                .anyRequest().denyAll())
            .formLogin(login -> login.loginProcessingUrl("/api/v1/auth/login")
                .usernameParameter("email")
                .successHandler((req, res, auth) -> { res.setStatus(204); })
                .failureHandler((req, res, ex) -> SecurityErrors.write(req, res, 401, "INVALID_CREDENTIALS", "Email or password is incorrect."))
                .permitAll())
            .logout(logout -> logout.logoutUrl("/api/v1/auth/logout")
                .invalidateHttpSession(true).deleteCookies("JSESSIONID")
                .logoutSuccessHandler((req, res, auth) -> res.setStatus(204)))
            .exceptionHandling(errors -> errors
                .authenticationEntryPoint((req, res, ex) -> SecurityErrors.write(req, res, 401, "UNAUTHENTICATED", "Please sign in to continue."))
                .accessDeniedHandler((req, res, ex) -> SecurityErrors.write(req, res, 403, "FORBIDDEN", "This request is not permitted. Refresh and sign in again if your session expired.")))
            .headers(headers -> headers.contentSecurityPolicy(csp -> csp.policyDirectives(
                "default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self'; connect-src 'self'; frame-ancestors 'none'; base-uri 'self'; form-action 'self'")))
            .addFilterBefore(new LoginRateLimitFilter(attemptsPerMinute), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
