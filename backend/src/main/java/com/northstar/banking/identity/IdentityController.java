package com.northstar.banking.identity;

import java.security.Principal;
import java.util.Map;
import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class IdentityController {
    private final UserRepository users;
    private final RegistrationService registration;
    public IdentityController(UserRepository users, RegistrationService registration) {
        this.users = users;
        this.registration = registration;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public void register(@Valid @RequestBody RegistrationRequest request) {
        registration.register(request.displayName(), request.email(), request.password());
    }

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("token", token.getToken(), "headerName", token.getHeaderName());
    }

    @GetMapping("/me")
    public UserView me(Principal principal) {
        BankUser user = users.findByEmail(principal.getName()).orElseThrow();
        return new UserView(user.getId(), user.getEmail(), user.getDisplayName(), user.getRole());
    }

    public record UserView(UUID id, String email, String displayName, String role) {}
    public record RegistrationRequest(@NotBlank @Size(max = 100) String displayName,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 12, max = 72) String password) {}
}
