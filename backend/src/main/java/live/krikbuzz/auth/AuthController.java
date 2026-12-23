package live.krikbuzz.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
class AuthController {
    private final UserService users;

    AuthController(UserService users) {
        this.users = users;
    }

    // There is no "role" field: a client cannot ask to be an admin.
    record Signup(
            @NotBlank(message = "Enter your email.") @Email(message = "That email does not look right.")
            @Size(max = 254, message = "That email is too long.") String email,
            @NotNull(message = "Choose a password.")
            @Size(min = 8, max = 72, message = "Use a password of 8 to 72 characters.") String password,
            @NotBlank(message = "Enter a display name.")
            @Size(max = 40, message = "Keep your name to 40 characters.") String name) {}

    record Login(
            @NotBlank(message = "Enter your email.") String email,
            @NotBlank(message = "Enter your password.") String password) {}

    record Session(String token, User user) {}

    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    Session signup(@Valid @RequestBody Signup body) {
        User user = users.signup(body.email(), body.password(), body.name());
        return new Session(users.issueToken(user), user);
    }

    @PostMapping("/login")
    Session login(@Valid @RequestBody Login body) {
        User user = users.login(body.email(), body.password());
        return new Session(users.issueToken(user), user);
    }

    @GetMapping("/me")
    Map<String, User> me(@AuthenticationPrincipal Jwt jwt) {
        return Map.of("user", users.byId(UUID.fromString(jwt.getSubject())));
    }
}
