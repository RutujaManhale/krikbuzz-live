package com.krikbuzz.auth;

import com.krikbuzz.config.AppProps;
import com.krikbuzz.core.RateLimiter;
import com.krikbuzz.data.Entities.AuditEvent;
import com.krikbuzz.data.Entities.User;
import com.krikbuzz.data.Repos;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    /** There is deliberately no "role" field: a client cannot ask to be an admin. */
    public record SignupRequest(@NotBlank @Email @Size(max = 254) String email,
                                @NotNull @Size(min = 8, max = 72) String password,
                                @NotBlank @Size(max = 60) String name) { }
    public record LoginRequest(@NotBlank @Size(max = 254) String email,
                               @NotNull @Size(max = 72) String password) { }
    public record UserView(String id, String name, String email, String role) { }
    public record AuthResponse(String token, UserView user) { }

    private final Repos.Users users;
    private final Repos.Audits audits;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwt;
    private final RateLimiter limiter = new RateLimiter(10, 60_000, System::currentTimeMillis);
    private final String dummyHash;

    public AuthController(Repos.Users users, Repos.Audits audits, PasswordEncoder encoder, JwtEncoder jwt) {
        this.users = users;
        this.audits = audits;
        this.encoder = encoder;
        this.jwt = jwt;
        this.dummyHash = encoder.encode("timing-equaliser");
    }

    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse signup(@Valid @RequestBody SignupRequest request) {
        String email = normalise(request.email());
        limit(email);
        checkBytes(request.password());
        if (users.findByEmail(email).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
        }
        var user = new User();
        user.email = email;
        user.name = request.name().strip();
        user.passwordHash = encoder.encode(request.password());
        users.saveAndFlush(user); // unique email constraint covers two requests at once
        audits.save(new AuditEvent("SIGNUP", user.id));
        return respond(user);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        String email = normalise(request.email());
        limit(email);
        checkBytes(request.password());
        var user = users.findByEmail(email).orElse(null);
        // Always run BCrypt so the response time does not reveal whether the email exists.
        boolean ok = encoder.matches(request.password(), user == null ? dummyHash : user.passwordHash);
        if (user == null || !ok) {
            audits.save(new AuditEvent("LOGIN_FAILED", user == null ? null : user.id));
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong email or password");
        }
        return respond(user);
    }

    private static String normalise(String email) { return email.strip().toLowerCase(Locale.ROOT); }

    private void limit(String email) {
        if (!limiter.tryAcquire(email)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts. Wait a minute.");
        }
    }

    private static void checkBytes(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) { // BCrypt's limit
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password is too long");
        }
    }

    private AuthResponse respond(User user) {
        var now = Instant.now();
        var claims = JwtClaimsSet.builder()
                .subject(user.id.toString())
                .claim("role", user.role)
                .issuedAt(now)
                .expiresAt(now.plus(Duration.ofHours(12)))
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwt.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new AuthResponse(token, new UserView(user.id.toString(), user.name, user.email, user.role));
    }

    /** The only way to create an admin: server environment variables. */
    @Component
    static class AdminProvisioner implements ApplicationRunner {
        private final AppProps props;
        private final Repos.Users users;
        private final PasswordEncoder encoder;

        AdminProvisioner(AppProps props, Repos.Users users, PasswordEncoder encoder) {
            this.props = props;
            this.users = users;
            this.encoder = encoder;
        }

        @Override
        public void run(ApplicationArguments args) {
            if (props.adminEmail().isBlank()) return;
            String email = normalise(props.adminEmail());
            var existing = users.findByEmail(email);
            if (existing.isPresent()) {
                // Never promote silently: someone may have registered this address first.
                if (!existing.get().role.equals("ADMIN")) {
                    LoggerFactory.getLogger(getClass()).warn("ADMIN_EMAIL belongs to a FAN account; not promoted");
                }
                return;
            }
            if (props.adminPassword().length() < 12) {
                throw new IllegalStateException("ADMIN_PASSWORD must be at least 12 characters");
            }
            var admin = new User();
            admin.email = email;
            admin.name = "Match Admin";
            admin.role = "ADMIN";
            admin.passwordHash = encoder.encode(props.adminPassword());
            users.save(admin);
        }
    }
}
