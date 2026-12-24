package live.krikbuzz.match;

import java.time.Instant;
import java.util.List;

/**
 * What a client receives for each ball, over the WebSocket and from GET /balls alike.
 * It carries the score after the ball plus only the scorecard lines that changed.
 */
public record BallMessage(
        String type, String matchId, long seq, int game, int innings, int over, int ball, String label,
        String striker, String nonStriker, String bowler,
        int runs, int runsBat, String extra, int extraRuns,
        String wicket, String dismissed, String fielder, String length, String zone,
        String commentary, String commentaryBy, Instant bowledAt,
        Game.Score score, List<Innings.BatterLine> batters, Innings.BowlerLine bowling, int extrasTotal,
        Innings.WicketFall fall, Game.OpenOver openOver) {

    /** @param after the game with this ball already applied. */
    static BallMessage of(Ball b, Game after) {
        Innings in = after.innings(b.innings());
        var changed = in.batters.values().stream()
                .filter(x -> x.name.equals(b.striker()) || x.name.equals(b.nonStriker())
                        || x.name.equals(in.striker) || x.name.equals(in.nonStriker))
                .map(in::line).toList();
        return new BallMessage("ball", b.matchId(), b.seq(), b.game(), b.innings(), b.overNo(), b.ballNo(),
                b.overNo() - 1 + "." + b.ballNo(), b.striker(), b.nonStriker(), b.bowler(),
                b.totalRuns(), b.runsBat(), b.extra().name().toLowerCase(), b.extraRuns(),
                b.wicket() == null ? null : b.wicket().name().toLowerCase(), b.dismissed(), b.fielder(), b.length(), b.zone(),
                b.commentary(), b.commentaryBy(), b.bowledAt(),
                after.score(), changed, in.line(in.bowlers.get(b.bowler())), in.extras,
                b.wicket() == null ? null : in.falls.getLast(), after.openOver());
    }
}
