package live.krikbuzz.ai;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import live.krikbuzz.config.AppProperties;
import live.krikbuzz.match.FactSheet.Fact;
import live.krikbuzz.match.Game.InningsCard;
import live.krikbuzz.match.Innings;
import live.krikbuzz.realtime.Bus;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** A headline and three highlights when an innings ends, written off the ball-by-ball path. */
@Service
public class InningsSummaries {
    public record Summary(int game, int innings, String headline, List<String> highlights, String writtenBy) {}

    record Event(String type, String matchId, Summary summary) {}

    private static final String RULES = """
            Write a summary of one T20 innings for fans, from the numbered facts only. You know nothing else.
            Give one headline of at most 10 words and exactly 3 highlights of at most 20 words, each about something different.
            Use only numbers that appear in the facts, written as digits. Do not calculate anything.
            In factIds, list every fact each sentence uses. Do not describe the crowd, weather, pitch or emotions.""";

    private static final Map<String, Object> LINE = LlmClient.object(Map.of(
            "text", LlmClient.STRING, "factIds", LlmClient.listOf(LlmClient.STRING)));
    private static final Map<String, Object> SCHEMA = LlmClient.object(Map.of(
            "headline", LINE, "highlights", LlmClient.listOf(LINE)));

    private final JdbcClient db;
    private final LlmClient llm;
    private final Bus bus;
    private final JsonMapper json;
    private final List<String> models;

    InningsSummaries(JdbcClient db, LlmClient llm, Bus bus, JsonMapper json, AppProperties props) {
        this.db = db;
        this.llm = llm;
        this.bus = bus;
        this.json = json;
        this.models = props.ai().summaryModels();
    }

    /** @param worthAnLlmCall false when nobody is watching, which keeps free quota for when somebody is. */
    public void write(String matchId, int game, InningsCard card, List<Fact> facts, boolean worthAnLlmCall) {
        Thread.ofVirtual().name("summary").start(() -> {
            try {
                var written = worthAnLlmCall ? fromLlm(game, card, facts) : Optional.<Summary>empty();
                save(matchId, written.orElseGet(() -> fromCard(game, card)));
            } catch (RuntimeException e) {
                LoggerFactory.getLogger(InningsSummaries.class).warn("Could not write the innings summary", e);
            }
        });
    }

    public List<Summary> latest(String matchId) {
        return db.sql("""
                select game, innings, headline, highlights, written_by from innings_summaries
                where match_id = ? order by game desc, innings desc limit 2
                """).param(matchId)
                .query((r, i) -> new Summary(r.getInt(1), r.getInt(2), r.getString(3),
                        List.of((String[]) r.getArray(4).getArray()), r.getString(5))).list();
    }

    private Optional<Summary> fromLlm(int game, InningsCard card, List<Fact> facts) {
        String sheet = facts.stream().map(f -> f.id() + ": " + f.text()).collect(Collectors.joining("\n"));
        var players = Stream.concat(card.batters().stream().map(Innings.BatterLine::name),
                card.bowlers().stream().map(Innings.BowlerLine::name)).toList();
        return llm.ask(models, RULES, sheet, SCHEMA, 900).flatMap(reply -> {
            var highlights = reply.path("highlights").valueStream().toList();
            boolean grounded = highlights.size() == 3
                    && Stream.concat(Stream.of(reply.path("headline")), highlights.stream())
                    .allMatch(line -> Grounding.holds(text(line), ids(line), facts, players));
            return grounded
                    ? Optional.of(new Summary(game, card.innings(), text(reply.path("headline")), highlights.stream().map(InningsSummaries::text).toList(), "ai"))
                    : Optional.empty();
        });
    }

    private static String text(JsonNode line) {
        return line.path("text").asString("");
    }

    private static List<String> ids(JsonNode line) {
        return line.path("factIds").valueStream().map(n -> n.asString()).toList();
    }

    /** The same three highlights, read directly from the scorecard. */
    static Summary fromCard(int game, InningsCard card) {
        var bat = card.batters().stream().max(Comparator.comparingInt(Innings.BatterLine::runs)).orElseThrow();
        var bowl = card.bowlers().stream()
                .max(Comparator.comparingInt(Innings.BowlerLine::wickets).thenComparing(b -> -b.runs())).orElseThrow();
        int fours = card.batters().stream().mapToInt(Innings.BatterLine::fours).sum();
        int sixes = card.batters().stream().mapToInt(Innings.BatterLine::sixes).sum();
        return new Summary(game, card.innings(),
                "%s finish on %d/%d in %s overs".formatted(card.batting(), card.runs(), card.wickets(), card.overs()),
                List.of("%s top-scored with %d off %d balls.".formatted(bat.name(), bat.runs(), bat.balls()),
                        "%s had the best figures: %d/%d in %s overs.".formatted(bowl.name(), bowl.wickets(), bowl.runs(), bowl.overs()),
                        "%s hit %d fours and %d sixes.".formatted(card.batting(), fours, sixes)),
                "house");
    }

    private void save(String matchId, Summary s) {
        int added = db.sql("""
                insert into innings_summaries (match_id, game, innings, headline, highlights, written_by)
                values (?, ?, ?, ?, ?, ?) on conflict do nothing
                """).params(matchId, s.game(), s.innings(), s.headline(), s.highlights().toArray(String[]::new), s.writtenBy()).update();
        if (added == 1) bus.broadcast(matchId, json.writeValueAsString(new Event("summary", matchId, s)));
    }
}
