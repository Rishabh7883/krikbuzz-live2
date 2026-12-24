package live.krikbuzz.match;

import java.time.Instant;

/** One delivery: the facts and nothing derived. Mirrors a row of the balls table. */
public record Ball(
        String matchId, long seq, int game, int innings,
        int overNo, int ballNo,
        String striker, String nonStriker, String bowler,
        int runsBat, Extra extra, int extraRuns,
        Wicket wicket, String dismissed, String fielder,
        String length, String zone,
        String commentary, String commentaryBy,
        Instant bowledAt) {

    public enum Extra { NONE, WIDE, NO_BALL, BYE, LEG_BYE }

    public enum Wicket { BOWLED, CAUGHT, LBW, STUMPED, RUN_OUT }

    /** Wides and no-balls are not legal: they do not use up one of the six balls. */
    public boolean legal() {
        return extra != Extra.WIDE && extra != Extra.NO_BALL;
    }

    public int totalRuns() {
        return runsBat + extraRuns;
    }

    /** Byes and leg-byes are not the bowler's fault. */
    public int runsOffBowler() {
        return runsBat + (legal() ? 0 : extraRuns);
    }

    /** How many times the batters crossed. The one-run penalty for a wide or no-ball is not run. */
    int runsRun() {
        return runsBat + extraRuns - (legal() ? 0 : 1);
    }

    public Ball withCommentary(String line, String by) {
        return new Ball(matchId, seq, game, innings, overNo, ballNo, striker, nonStriker, bowler, runsBat, extra,
                extraRuns, wicket, dismissed, fielder, length, zone, line, by, bowledAt);
    }
}
