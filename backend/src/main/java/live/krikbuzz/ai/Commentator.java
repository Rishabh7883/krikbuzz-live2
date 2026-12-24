package live.krikbuzz.ai;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import live.krikbuzz.config.AppProperties;
import live.krikbuzz.match.Ball;
import live.krikbuzz.match.Innings;
import live.krikbuzz.realtime.Hub;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * One line of AI commentary for every ball.
 *
 * <p>The match bowls about 34,000 balls a day and a free LLM plan allows about 100 calls, so the LLM does not
 * write per ball. It writes lines in bulk with slots, such as "{batter} finds the rope at {zone}", and the
 * slots are filled here from the ball record. Bowling therefore never waits for the LLM, and because
 * PhraseKind rejects any line with a number in it, the LLM has no way to invent one.
 */
@Component
public class Commentator {
    private static final Logger log = LoggerFactory.getLogger(Commentator.class);
    private static final int KINDS_PER_CALL = 3, LINES_PER_KIND = 10, ENOUGH = 8, PLENTY = 40;

    private static final String RULES = """
            You write ball-by-ball commentary lines for a T20 cricket app read on phones.
            Each line is a template that will be reused for many different balls, with slots filled in later.
            Rules for every line:
            - 6 to 18 words, plain spoken English, like a good radio commentator. Vary the rhythm and the opening.
            - Always include {batter} or {bowler}. Use each slot at most once, and only the slots listed for that kind.
            - {length} is an adjective, used as "a {length} ball". {zone} is a fielding position such as cover or long-on.
            - Never write a digit or a number word. Never mention speed, records, milestones, the crowd, the weather,
              the state of the match, umpires' reviews or anything else the slots do not tell you.
            - No hashtags, no emoji.""";

    private static final Map<String, Object> SCHEMA = LlmClient.object(Map.of("lines", LlmClient.listOf(
            LlmClient.object(Map.of("kind", LlmClient.STRING, "text", LlmClient.STRING)))));

    private final Map<PhraseKind, List<String>> house = new EnumMap<>(PhraseKind.class);
    private final Map<PhraseKind, List<String>> written = new EnumMap<>(PhraseKind.class);
    private final Map<PhraseKind, String> lastUsed = new EnumMap<>(PhraseKind.class);
    private final JdbcClient db;
    private final LlmClient llm;
    private final Hub hub;
    private final List<String> models;

    Commentator(JdbcClient db, LlmClient llm, Hub hub, AppProperties props) throws IOException {
        this.db = db;
        this.llm = llm;
        this.hub = hub;
        this.models = props.ai().commentaryModels();
        for (var kind : PhraseKind.values()) {
            house.put(kind, new ArrayList<>());
            written.put(kind, new CopyOnWriteArrayList<>());
        }
        try (var in = new ClassPathResource("house-phrases.txt").getInputStream()) {
            new String(in.readAllBytes(), StandardCharsets.UTF_8).lines()
                    .filter(l -> !l.isBlank() && !l.startsWith("#")).map(l -> l.split("\\|", 2))
                    .forEach(p -> house.get(PhraseKind.valueOf(p[0])).add(p[1]));
        }
        db.sql("select kind, text from phrases").query((r, i) -> Map.entry(PhraseKind.valueOf(r.getString(1)), r.getString(2)))
                .list().forEach(e -> written.get(e.getKey()).add(e.getValue()));
    }

    /** Fills a line for this ball. Memory only: no database, no network. */
    public synchronized Ball describe(Ball ball, Innings after) {
        var kind = PhraseKind.of(ball);
        boolean ai = written.get(kind).size() >= 2;
        var lines = ai ? written.get(kind) : house.get(kind);
        String line;
        do {
            line = lines.get(ThreadLocalRandom.current().nextInt(lines.size()));
        } while (line.equals(lastUsed.get(kind)));
        lastUsed.put(kind, line);
        return ball.withCommentary(capitalised(fill(line, ball)) + milestone(ball, after), ai ? "ai" : "house");
    }

    static String fill(String line, Ball b) {
        String batter = b.dismissed() != null ? b.dismissed() : b.striker();
        int ran = b.legal() && b.extraRuns() > 0 ? b.extraRuns() : b.runsBat();
        return line.replace("{batter}", surname(batter))
                .replace("{bowler}", surname(b.bowler()))
                .replace("{fielder}", b.fielder() == null ? "" : surname(b.fielder()))
                .replace("{length}", b.length())
                .replace("{zone}", b.zone())
                .replace("{runs}", switch (ran) {
                    case 1 -> "a single";
                    case 2 -> "two";
                    case 3 -> "three";
                    default -> "four";
                });
    }

    /** The parts with numbers in them, computed by code from the scorecard. */
    static String milestone(Ball ball, Innings after) {
        if (ball.dismissed() != null) {
            var out = after.batter(ball.dismissed());
            return " %s goes for %d off %d.".formatted(surname(out.name()), out.runs(), out.balls());
        }
        var bat = after.batter(ball.striker());
        for (int mark : new int[] {100, 50}) {
            if (bat.runs() >= mark && bat.runs() - ball.runsBat() < mark) {
                return " That is %d for %s, off %d balls.".formatted(mark, surname(bat.name()), bat.balls());
            }
        }
        return "";
    }

    private static String surname(String name) {
        return name.substring(name.lastIndexOf(' ') + 1);
    }

    private static String capitalised(String s) {
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** Tops up the thinnest kinds. Lines are kept in the database, so a restart costs no quota. */
    @Scheduled(initialDelay = 5_000, fixedDelay = 600_000)
    void writeMore() {
        if (!llm.configured()) return;
        for (int call = 0; call < 4; call++) {
            var thinnest = Arrays.stream(PhraseKind.values())
                    .sorted(Comparator.comparingInt(k -> written.get(k).size())).limit(KINDS_PER_CALL).toList();
            int fewest = written.get(thinnest.getFirst()).size();
            boolean urgent = fewest < ENOUGH;
            if (fewest >= PLENTY || (!urgent && hub.viewers("demo") == 0)) return;
            if (!writeLines(thinnest) || !urgent) return;
        }
    }

    private boolean writeLines(List<PhraseKind> kinds) {
        String request = "Write %d lines for each of these kinds:\n%s".formatted(LINES_PER_KIND,
                kinds.stream().map(PhraseKind::describeForPrompt).collect(Collectors.joining("\n")));
        var reply = llm.ask(models, RULES, request, SCHEMA, 3_000);
        if (reply.isEmpty()) return false;
        var tally = new LinkedHashMap<String, Integer>();
        for (var line : reply.get().path("lines").valueStream().toList()) {
            var kind = kinds.stream().filter(k -> k.name().equals(line.path("kind").asString(""))).findFirst();
            String text = line.path("text").asString("").strip();
            if (kind.isEmpty() || !kind.get().accepts(text)) {
                tally.merge("rejected", 1, Integer::sum);
                continue;
            }
            int added = db.sql("insert into phrases (kind, text) values (?, ?) on conflict do nothing").params(kind.get().name(), text).update();
            if (added == 1) written.get(kind.get()).add(text);
            tally.merge(kind.get().name(), added, Integer::sum);
        }
        log.info("Commentary lines written: {}", tally);
        return true;
    }
}
