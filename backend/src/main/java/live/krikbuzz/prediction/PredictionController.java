package live.krikbuzz.prediction;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.Map;
import java.util.UUID;
import live.krikbuzz.match.MatchService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/matches/{id}")
class PredictionController {
    private final PredictionStore predictions;
    private final MatchService matches;

    PredictionController(PredictionStore predictions, MatchService matches) {
        this.predictions = predictions;
        this.matches = matches;
    }

    record Guess(
            @NotNull(message = "Say which innings.") @Min(value = 1, message = "Innings is 1 or 2.")
            @Max(value = 2, message = "Innings is 1 or 2.") Integer innings,
            @NotNull(message = "Say which over.") @Min(value = 1, message = "Over is 1 to 20.")
            @Max(value = 20, message = "Over is 1 to 20.") Integer over,
            @NotNull(message = "Pick a bucket.")
            @Pattern(regexp = "0-5|6-10|11\\+", message = "Bucket must be 0-5, 6-10 or 11+.") String bucket) {}

    @PostMapping("/predictions")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, Object> predict(@PathVariable String id, @Valid @RequestBody Guess guess, @AuthenticationPrincipal Jwt jwt) {
        var saved = predictions.predict(id, UUID.fromString(jwt.getSubject()), guess.innings(), guess.over(), guess.bucket());
        return Map.of("prediction", saved);
    }

    @GetMapping("/predictions/me")
    Map<String, Object> mine(@PathVariable String id, @AuthenticationPrincipal Jwt jwt) {
        return Map.of("predictions", predictions.recentFor(id, UUID.fromString(jwt.getSubject())));
    }

    @GetMapping("/leaderboard")
    Map<String, Object> leaderboard(@PathVariable String id) {
        matches.requireMatch(id);
        return Map.of("leaderboard", predictions.leaderboard(id, 50));
    }
}
