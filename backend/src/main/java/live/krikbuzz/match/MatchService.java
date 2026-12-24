package live.krikbuzz.match;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import java.util.random.RandomGenerator;
import live.krikbuzz.ai.Commentator;
import live.krikbuzz.ai.InningsSummaries;
import live.krikbuzz.config.ApiException;
import live.krikbuzz.config.AppProperties;
import live.krikbuzz.prediction.PredictionStore;
import live.krikbuzz.realtime.Bus;
import live.krikbuzz.realtime.Hub;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Bowls balls and keeps each match's current game in memory, always rebuilt from stored balls. */
@Service
public class MatchService {
    private static final Logger log = LoggerFactory.getLogger(MatchService.class);

    /** The in-memory copy of one match. {@code lock} guards every field. */
    private static final class Live {
        final BallStore.MatchInfo info;
        final ReentrantLock lock = new ReentrantLock();
        Game game;
        long lastSeq;
        /** Memory may be ahead of the database, so the next catch-up rebuilds the game from stored balls. */
        boolean stale;

        Live(BallStore.MatchInfo info) {
            this.info = info;
            reset();
        }

        void reset() {
            game = new Game(info.id(), 1, Squads.team(info.homeTeam()), Squads.team(info.awayTeam()));
            lastSeq = 0;
        }

        void apply(Ball ball) {
            if (ball.game() != game.number) game = new Game(info.id(), ball.game(), game.home, game.away);
            game.apply(ball);
            lastSeq = ball.seq();
        }
    }

    private final BallStore store;
    private final PredictionStore predictions;
    private final TransactionTemplate tx;
    private final Commentator commentator;
    private final InningsSummaries summaries;
    private final Hub hub;
    private final Bus bus;
    private final JsonMapper json;
    private final AppProperties props;
    private final Simulator simulator = new Simulator(RandomGenerator.getDefault());
    private final Map<String, Live> matches = new ConcurrentHashMap<>();

    MatchService(BallStore store, PredictionStore predictions, TransactionTemplate tx, Commentator commentator,
                 InningsSummaries summaries, Hub hub, Bus bus, JsonMapper json, AppProperties props) {
        this.store = store;
        this.predictions = predictions;
        this.tx = tx;
        this.commentator = commentator;
        this.summaries = summaries;
        this.hub = hub;
        this.bus = bus;
        this.json = json;
        this.props = props;
        for (var info : store.matches()) {
            matches.put(info.id(), new Live(info));
            catchUp(info.id());
        }
        // Another instance bowled: read the new balls from the database, which is the source of truth.
        bus.onBall(this::catchUp);
    }

    @Scheduled(fixedRateString = "${krikbuzz.ball-interval-ms}")
    void tick() {
        for (Live live : matches.values()) {
            if (!live.info.autoPlay()) continue;
            try {
                bowl(live.info.id(), null, true);
            } catch (Exception e) {
                log.warn("Could not bowl in {}: {}", live.info.id(), e.toString());
            }
        }
    }

    /** Bowls one ball. A timed ball is skipped when another instance has just bowled it. */
    public BallMessage bowl(String matchId, String forced, boolean timed) {
        Live live = live(matchId);
        BallMessage message;
        Runnable summarise = () -> {};
        live.lock.lock();
        try {
            message = tx.execute(status -> {
                var cursor = store.lock(matchId);
                catchUp(matchId);
                if (timed && !cursor.due()) return null;

                if (live.game.complete()) {
                    live.game = new Game(matchId, live.game.number + 1, live.game.home, live.game.away);
                    store.prune(matchId, live.game.number - props.retainedGames() + 1);
                } else if (live.game.current().complete()) {
                    live.game.openInnings(2);
                }
                Ball ball = simulator.next(live.game, cursor.lastSeq() + 1, forced);
                live.apply(ball);
                Innings in = live.game.innings(ball.innings());
                ball = commentator.describe(ball, in);

                // Slightly less than the tick, so our own next tick is never judged too early.
                store.save(ball, in.complete() ? Innings.OVERS : ball.overNo(), live.game.complete(), props.ballIntervalMs() - 200);
                if (in.betweenOvers() || in.complete()) {
                    predictions.score(matchId, ball.game(), ball.innings(), ball.overNo(), in.overRuns.getLast());
                }
                if (in.complete()) predictions.voidUnbowled(matchId, ball.game(), ball.innings(), ball.overNo());
                return BallMessage.of(ball, live.game);
            });
            if (message == null) return null;
            hub.ball(matchId, message.seq(), message.game(), json.writeValueAsString(message));
            if (message.score().inningsComplete()) {
                int innings = message.innings(), game = message.game();
                var card = live.game.scorecard().get(innings - 1);
                var facts = FactSheet.ofInnings(live.game, innings);
                summarise = () -> summaries.write(matchId, game, card, facts, hub.viewers(matchId) > 0);
            }
        } catch (RuntimeException e) {
            live.stale = true;
            try {
                catchUp(matchId);
            } catch (RuntimeException unreachable) {
                // The database is still failing. Fans keep the last score, and the next ball tries again.
                e.addSuppressed(unreachable);
            }
            throw e;
        } finally {
            live.lock.unlock();
        }
        bus.ballBowled(matchId);
        announceOver(message);
        summarise.run();
        return message;
    }

    private void announceOver(BallMessage m) {
        boolean legal = !m.extra().equals("wide") && !m.extra().equals("no_ball");
        if (!m.score().inningsComplete() && !(m.ball() == 6 && legal)) return;
        var result = Map.of("type", "over_result", "matchId", m.matchId(), "game", m.game(), "innings", m.innings(),
                "over", m.over(), "runs", m.score().overRuns().getLast(), "leaderboard", predictions.leaderboard(m.matchId(), 10));
        bus.broadcast(m.matchId(), json.writeValueAsString(result));
    }

    /** Applies any stored balls this instance has not seen, in order, and sends them to its own fans. */
    private void catchUp(String matchId) {
        Live live = matches.get(matchId);
        live.lock.lock();
        try {
            // Read before resetting: if the database fails here, the score on show stays as it was.
            var balls = store.after(matchId, live.stale ? 0 : live.lastSeq);
            if (live.stale) {
                live.reset();
                live.stale = false;
            }
            for (Ball ball : balls) {
                live.apply(ball);
                var message = BallMessage.of(ball, live.game);
                hub.ball(matchId, message.seq(), message.game(), json.writeValueAsString(message));
            }
        } finally {
            live.lock.unlock();
        }
    }

    /** Reads the current game under its lock. Return records from here, never the Game itself. */
    public <T> T withGame(String matchId, Function<Game, T> read) {
        Live live = live(matchId);
        live.lock.lock();
        try {
            return read.apply(live.game);
        } finally {
            live.lock.unlock();
        }
    }

    public void requireMatch(String matchId) {
        live(matchId);
    }

    public record MatchView(
            String id, String title, String venue, Squads.Team home, Squads.Team away, boolean autoPlay, String status,
            long lastSeq, int game, int viewers, Game.Score score, Game.OpenOver openOver) {}

    public MatchView view(String matchId) {
        Live live = live(matchId);
        live.lock.lock();
        try {
            var info = live.info;
            String status = live.lastSeq == 0 ? "upcoming" : live.game.complete() ? "finished" : "live";
            return new MatchView(info.id(), info.title(), info.venue(), live.game.home, live.game.away, info.autoPlay(), status,
                    live.lastSeq, live.game.number, hub.viewers(matchId), live.game.score(), live.game.openOver());
        } finally {
            live.lock.unlock();
        }
    }

    public List<MatchView> views() {
        return matches.values().stream()
                .sorted((a, b) -> Boolean.compare(b.info.autoPlay(), a.info.autoPlay()))
                .map(l -> view(l.info.id())).toList();
    }

    private Live live(String matchId) {
        Live live = matches.get(matchId);
        if (live == null) throw ApiException.notFound("That match");
        return live;
    }
}
