package live.krikbuzz.chat;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import live.krikbuzz.config.ApiException;
import live.krikbuzz.config.RateLimiter;
import live.krikbuzz.match.MatchService;
import live.krikbuzz.realtime.Bus;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

@RestController
@RequestMapping("/api/matches/{id}/chat")
class ChatController {
    private final JdbcClient db;
    private final MatchService matches;
    private final Moderator moderator;
    private final Bus bus;
    private final JsonMapper json;
    private final RateLimiter limiter = new RateLimiter(5, Duration.ofSeconds(10));

    ChatController(JdbcClient db, MatchService matches, Moderator moderator, Bus bus, JsonMapper json) {
        this.db = db;
        this.matches = matches;
        this.moderator = moderator;
        this.bus = bus;
        this.json = json;
    }

    record NewMessage(
            @NotBlank(message = "Write something first.")
            @Size(max = 280, message = "Keep it to 280 characters.") String text) {}

    record Message(long id, UUID userId, String name, String text, OffsetDateTime createdAt) {}

    record ChatEvent(String type, String matchId, Message message) {}

    private record Saved(long id, OffsetDateTime createdAt) {}

    @GetMapping
    Map<String, List<Message>> recent(@PathVariable String id) {
        matches.requireMatch(id);
        var newestFirst = db.sql("""
                select c.id, c.user_id, u.name, c.text, c.created_at
                from chat_messages c join users u on u.id = c.user_id
                where c.match_id = ? order by c.id desc limit 50
                """).param(id).query(Message.class).list();
        return Map.of("messages", newestFirst.reversed());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, Message> send(@PathVariable String id, @Valid @RequestBody NewMessage body, @AuthenticationPrincipal Jwt jwt) {
        matches.requireMatch(id);
        long wait = limiter.tryHit(jwt.getSubject() + "@" + id);
        if (wait > 0) throw ApiException.tooFast("Slow down: 5 messages every 10 seconds.", wait);

        String text = body.text().strip();
        if (moderator.isAbusive(text)) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "message_blocked",
                    "That message was blocked as abusive. Keep it about the cricket.");
        }
        var userId = UUID.fromString(jwt.getSubject());
        var saved = db.sql("insert into chat_messages (match_id, user_id, text) values (?, ?, ?) returning id, created_at")
                .params(id, userId, text).query(Saved.class).single();
        var message = new Message(saved.id(), userId, jwt.getClaimAsString("name"), text, saved.createdAt());
        bus.broadcast(id, json.writeValueAsString(new ChatEvent("chat", id, message)));
        return Map.of("message", message);
    }
}
