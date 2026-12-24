package live.krikbuzz.match;

import java.util.ArrayList;
import java.util.List;

/** A full T20: two innings folded from balls. Not thread-safe; MatchService guards it. */
public final class Game {
    final String matchId;
    final int number;
    final Squads.Team home, away;
    final List<Innings> innings = new ArrayList<>();
    private int ballsToChase;

    public record Score(
            int innings, String batting, String bowling,
            int runs, int wickets, String overs, String runRate,
            Integer target, Integer runsNeeded, Integer ballsLeft, String requiredRate,
            String striker, String nonStriker, String bowler, boolean freeHit,
            List<Integer> overRuns, boolean inningsComplete, String result) {}

    public record InningsCard(
            int innings, String batting, int runs, int wickets, String overs, String runRate, int extras,
            List<Innings.BatterLine> batters, List<Innings.BowlerLine> bowlers, List<Innings.WicketFall> falls) {}

    /** The next over a fan can still predict. */
    public record OpenOver(int game, int innings, int over) {}

    Game(String matchId, int number, Squads.Team home, Squads.Team away) {
        this.matchId = matchId;
        this.number = number;
        this.home = home;
        this.away = away;
        // The teams take turns to bat first, so the looping match does not repeat itself.
        boolean homeFirst = number % 2 == 1;
        innings.add(new Innings(1, homeFirst ? home : away, homeFirst ? away : home, null));
    }

    Innings current() {
        return innings.getLast();
    }

    Innings innings(int number) {
        return innings.get(number - 1);
    }

    void apply(Ball ball) {
        openInnings(ball.innings());
        current().apply(ball);
    }

    /** The second innings opens lazily, so the first one's final score stays on screen until the next ball. */
    void openInnings(int number) {
        if (number == 2 && innings.size() == 1) {
            Innings first = innings.getFirst();
            innings.add(new Innings(2, first.fielding, first.batting, first.runs + 1));
        }
    }

    boolean complete() {
        return innings.size() == 2 && current().complete();
    }

    OpenOver openOver() {
        if (complete()) return new OpenOver(number + 1, 1, 1);
        Innings in = current();
        if (in.complete()) return new OpenOver(number, 2, 1);
        int next = in.overRuns.size() + 1;
        if (next <= Innings.OVERS) return new OpenOver(number, in.number, next);
        return in.number == 1 ? new OpenOver(number, 2, 1) : new OpenOver(number + 1, 1, 1);
    }

    String result() {
        if (!complete()) return null;
        Innings first = innings.getFirst(), chase = current();
        if (chase.runs >= chase.target) return chase.batting.name() + " won by " + plural(10 - chase.wickets, "wicket");
        if (chase.runs == first.runs) return "Match tied";
        return first.batting.name() + " won by " + plural(first.runs - chase.runs, "run");
    }

    private static String plural(int n, String word) {
        return n + " " + word + (n == 1 ? "" : "s");
    }

    public Score score() {
        Innings in = current();
        boolean chasing = in.target != null;
        int left = Innings.OVERS * 6 - in.legalBalls;
        Integer needed = chasing ? Math.max(0, in.target - in.runs) : null;
        return new Score(in.number, in.batting.code(), in.fielding.code(), in.runs, in.wickets, in.overs(),
                Innings.rate(in.runs, in.legalBalls), in.target, needed, chasing ? left : null,
                chasing && !in.complete() ? Innings.rate(needed, left) : null,
                in.striker, in.nonStriker, in.bowler, in.freeHit,
                List.copyOf(in.overRuns), in.complete(), result());
    }

    public List<InningsCard> scorecard() {
        return innings.stream().map(in -> new InningsCard(in.number, in.batting.code(), in.runs, in.wickets, in.overs(),
                Innings.rate(in.runs, in.legalBalls), in.extras, in.batterLines(), in.bowlerLines(), List.copyOf(in.falls))).toList();
    }
}
