package live.krikbuzz.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import live.krikbuzz.config.ApiException;
import live.krikbuzz.config.AppProperties;
import live.krikbuzz.config.RateLimiter;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
public class UserService implements ApplicationRunner {
    private final JdbcClient db;
    private final PasswordEncoder passwords;
    private final JwtEncoder tokens;
    private final AppProperties props;
    private final RateLimiter loginAttempts = new RateLimiter(10, Duration.ofMinutes(5));
    /** Checked when the email is unknown, so both kinds of failed login take the same time. */
    private final String decoyHash;

    private record Stored(UUID id, String email, String name, String role, String passwordHash) {}

    UserService(JdbcClient db, PasswordEncoder passwords, JwtEncoder tokens, AppProperties props) {
        this.db = db;
        this.passwords = passwords;
        this.tokens = tokens;
        this.props = props;
        this.decoyHash = passwords.encode(UUID.randomUUID().toString());
    }

    User signup(String email, String password, String name) {
        return create(normalise(email), password, name.strip(), "fan");
    }

    User login(String rawEmail, String password) {
        String email = normalise(rawEmail);
        if (loginAttempts.tryHit(email) > 0) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "too_many_attempts",
                    "Too many login attempts. Wait a few minutes and try again.");
        }
        var found = db.sql("select id, email, name, role, password_hash from users where email = ?")
                .param(email).query(Stored.class).optional();
        boolean ok = passwords.matches(password, found.map(Stored::passwordHash).orElse(decoyHash));
        if (found.isEmpty() || !ok) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "bad_credentials", "Email or password is wrong.");
        }
        var u = found.get();
        return new User(u.id(), u.email(), u.name(), u.role());
    }

    User byId(UUID id) {
        return db.sql("select id, email, name, role from users where id = ?")
                .param(id).query(User.class).optional()
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "unauthorized", "This account no longer exists."));
    }

    String issueToken(User user) {
        var now = Instant.now();
        var claims = JwtClaimsSet.builder()
                .subject(user.id().toString())
                .claim("name", user.name())
                .claim("role", user.role())
                .issuedAt(now)
                .expiresAt(now.plus(Duration.ofDays(7)))
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return tokens.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    /** The only way an admin comes into being: ADMIN_EMAIL and ADMIN_PASSWORD on the server. */
    @Override
    public void run(ApplicationArguments args) {
        if (props.adminEmail() == null || props.adminEmail().isBlank() || props.adminPassword().isBlank()) return;
        db.sql("""
                insert into users (id, email, name, password_hash, role) values (?, ?, 'Match control', ?, 'admin')
                on conflict (email) do update set role = 'admin', password_hash = excluded.password_hash
                """)
                .params(UUID.randomUUID(), normalise(props.adminEmail()), passwords.encode(props.adminPassword()))
                .update();
    }

    private User create(String email, String password, String name, String role) {
        var user = new User(UUID.randomUUID(), email, name, role);
        try {
            db.sql("insert into users (id, email, name, password_hash, role) values (?, ?, ?, ?, ?)")
                    .params(user.id(), email, name, passwords.encode(password), role).update();
        } catch (DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, "email_taken", "That email already has an account. Log in instead.");
        }
        return user;
    }

    private static String normalise(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
