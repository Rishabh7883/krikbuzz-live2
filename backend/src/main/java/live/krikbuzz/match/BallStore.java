package live.krikbuzz.match;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import live.krikbuzz.config.ApiException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class BallStore {
    record MatchInfo(String id, String title, String venue, String homeTeam, String awayTeam, boolean autoPlay) {}

    record Cursor(long lastSeq, boolean due) {}

    private final JdbcClient db;

    BallStore(JdbcClient db) {
        this.db = db;
    }

    List<MatchInfo> matches() {
        return db.sql("select id, title, venue, home_team, away_team, auto_play from matches order by auto_play desc, id")
                .query(MatchInfo.class).list();
    }

    /** Locks the match row until commit. Bowling and predicting both queue here, across every instance. */
    Cursor lock(String matchId) {
        return db.sql("select last_seq, next_ball_at <= now() as due from matches where id = ? for update")
                .param(matchId).query(Cursor.class).optional()
                .orElseThrow(() -> ApiException.notFound("That match"));
    }

    List<Ball> after(String matchId, long seq) {
        return db.sql("select * from balls where match_id = ? and seq > ? order by seq")
                .params(matchId, seq).query(BallStore::read).list();
    }

    /**
     * Stores the ball and moves the match on in one statement, because every trip to the database delays the fans.
     *
     * @param over the latest over closed to predictions: 20 once an innings has ended.
     */
    void save(Ball b, int over, boolean finished, long nextBallInMs) {
        db.sql("""
                with stored as (insert into balls (match_id, seq, game, innings, over_no, ball_no, striker, non_striker, bowler,
                    runs_bat, extra, extra_runs, wicket, dismissed, fielder, length, zone, commentary, commentary_by, bowled_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?))
                update matches set last_seq = ?, game = ?, innings = ?, over_started = ?, finished = ?,
                    next_ball_at = now() + ? * interval '1 millisecond'
                where id = ?
                """)
                .params(b.matchId(), b.seq(), b.game(), b.innings(), b.overNo(), b.ballNo(), b.striker(), b.nonStriker(),
                        b.bowler(), b.runsBat(), b.extra().name(), b.extraRuns(), b.wicket() == null ? null : b.wicket().name(),
                        b.dismissed(), b.fielder(), b.length(), b.zone(), b.commentary(), b.commentaryBy(),
                        Timestamp.from(b.bowledAt()),
                        b.seq(), b.game(), b.innings(), over, finished, nextBallInMs, b.matchId())
                .update();
    }

    void prune(String matchId, int oldestGameKept) {
        db.sql("delete from balls where match_id = ? and game < ?").params(matchId, oldestGameKept).update();
        db.sql("delete from innings_summaries where match_id = ? and game < ?").params(matchId, oldestGameKept).update();
    }

    private static Ball read(ResultSet r, int row) throws SQLException {
        String wicket = r.getString("wicket");
        return new Ball(r.getString("match_id"), r.getLong("seq"), r.getInt("game"), r.getInt("innings"),
                r.getInt("over_no"), r.getInt("ball_no"), r.getString("striker"), r.getString("non_striker"),
                r.getString("bowler"), r.getInt("runs_bat"), Ball.Extra.valueOf(r.getString("extra")), r.getInt("extra_runs"),
                wicket == null ? null : Ball.Wicket.valueOf(wicket), r.getString("dismissed"), r.getString("fielder"),
                r.getString("length"), r.getString("zone"), r.getString("commentary"), r.getString("commentary_by"),
                r.getTimestamp("bowled_at").toInstant());
    }
}
