package live.krikbuzz.match;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import live.krikbuzz.ai.InningsSummaries;
import live.krikbuzz.realtime.Hub;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/matches")
class MatchController {
    private final MatchService matches;
    private final InningsSummaries summaries;
    private final Hub hub;

    MatchController(MatchService matches, InningsSummaries summaries, Hub hub) {
        this.matches = matches;
        this.summaries = summaries;
        this.hub = hub;
    }

    record MatchDetail(MatchService.MatchView match, List<Game.InningsCard> scorecard, List<InningsSummaries.Summary> summaries) {}

    record Simulate(
            @Min(value = 1, message = "Bowl at least 1 ball.") @Max(value = 12, message = "Bowl at most 12 balls at a time.")
            Integer balls,
            @Pattern(regexp = "[0-4]|6|W|WD|NB", message = "Outcome must be 0-4, 6, W, WD or NB.") String outcome) {}

    @GetMapping
    Map<String, Object> all() {
        return Map.of("matches", matches.views());
    }

    @GetMapping("/{id}")
    MatchDetail one(@PathVariable String id) {
        var view = matches.view(id);
        return new MatchDetail(view, matches.withGame(id, Game::scorecard), summaries.latest(id));
    }

    /** Served from the same in-memory log that the WebSocket replays, so the two can never disagree. */
    @GetMapping(value = "/{id}/balls", produces = MediaType.APPLICATION_JSON_VALUE)
    String balls(@PathVariable String id, @RequestParam(defaultValue = "0") long since) {
        matches.requireMatch(id);
        return "{\"balls\":[" + String.join(",", hub.ballsAfter(id, since)) + "]}";
    }

    /** Admin only: SecurityConfig rejects everyone else before this runs. */
    @PostMapping("/{id}/simulate")
    Map<String, Object> simulate(@PathVariable String id, @Valid @RequestBody(required = false) Simulate body) {
        int count = body == null || body.balls() == null ? 1 : body.balls();
        String outcome = body == null ? null : body.outcome();
        var bowled = new ArrayList<BallMessage>();
        for (int i = 0; i < count; i++) bowled.add(matches.bowl(id, outcome, false));
        return Map.of("balls", bowled);
    }
}
