package live.krikbuzz.prediction;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import live.krikbuzz.config.ApiException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PredictionStore {
    public record Prediction(UUID id, int game, int innings, int over, String bucket, String status,
                             Integer actualRuns, int points, OffsetDateTime createdAt) {}

    public record Rank(int rank, UUID userId, String name, int points, int correct, int predictions) {}

    private record Position(int game, int innings, int overStarted, boolean finished) {}

    private final JdbcClient db;

    PredictionStore(JdbcClient db) {
        this.db = db;
    }

    /**
     * "for share" makes this wait for a ball being bowled and makes the next ball wait for this, so a
     * prediction can never slip in after its over has started. The unique constraint stops doubles.
     */
    @Transactional
    public Prediction predict(String matchId, UUID userId, int innings, int over, String bucket) {
        var now = db.sql("select game, innings, over_started, finished from matches where id = ? for share")
                .param(matchId).query(Position.class).optional()
                .orElseThrow(() -> ApiException.notFound("That match"));
        int game = now.game();
        if (now.finished()) {
            // The next ball starts a new game, so a prediction made now belongs to that one.
            game++;
        } else if (innings < now.innings() || (innings == now.innings() && over <= now.overStarted())) {
            throw new ApiException(HttpStatus.CONFLICT, "over_locked", "Over " + over + " has already started, so it is locked.");
        }
        var id = UUID.randomUUID();
        try {
            db.sql("insert into predictions (id, match_id, game, innings, over_no, user_id, bucket) values (?, ?, ?, ?, ?, ?, ?)")
                    .params(id, matchId, game, innings, over, userId, bucket).update();
        } catch (DuplicateKeyException e) {
            throw new ApiException(HttpStatus.CONFLICT, "already_predicted", "You have already predicted over " + over + ".");
        }
        return new Prediction(id, game, innings, over, bucket, "open", null, 0, OffsetDateTime.now());
    }

    /** Runs inside the transaction that stores the over's last ball. */
    public void score(String matchId, int game, int innings, int over, int runs) {
        db.sql("""
                update predictions set status = 'scored', actual_runs = ?,
                    points = case bucket when '0-5' then ? when '6-10' then ? else ? end
                where match_id = ? and game = ? and innings = ? and over_no = ? and status = 'open'
                """)
                .params(runs, Bucket.points("0-5", runs), Bucket.points("6-10", runs), Bucket.points("11+", runs),
                        matchId, game, innings, over).update();
    }

    /** The innings ended early: guesses for overs that were never bowled score nothing. */
    public void voidUnbowled(String matchId, int game, int innings, int lastOver) {
        db.sql("""
                update predictions set status = 'void'
                where match_id = ? and game = ? and innings = ? and over_no > ? and status = 'open'
                """).params(matchId, game, innings, lastOver).update();
    }

    public List<Rank> leaderboard(String matchId, int limit) {
        return db.sql("""
                select rank() over (order by sum(p.points) desc)::int as rank, u.id as user_id, u.name,
                       sum(p.points)::int as points, count(*) filter (where p.points = 10)::int as correct,
                       count(*)::int as predictions
                from predictions p join users u on u.id = p.user_id
                where p.match_id = ? and p.status <> 'void'
                group by u.id, u.name
                order by points desc, correct desc, predictions, u.name
                limit ?
                """).params(matchId, limit).query(Rank.class).list();
    }

    List<Prediction> recentFor(String matchId, UUID userId) {
        return db.sql("""
                select id, game, innings, over_no as over, bucket, status, actual_runs, points, created_at
                from predictions where match_id = ? and user_id = ? order by created_at desc limit 20
                """).params(matchId, userId).query(Prediction.class).list();
    }
}
