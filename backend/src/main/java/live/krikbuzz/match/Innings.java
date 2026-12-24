package live.krikbuzz.match;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import live.krikbuzz.match.Ball.Extra;
import live.krikbuzz.match.Ball.Wicket;

/** One innings, built by applying balls in order. The only place where cricket's scoring rules live. */
public final class Innings {
    public static final int OVERS = 20;
    static final int MAX_OVERS_PER_BOWLER = 4;

    static final class Batting {
        final String name;
        int runs, balls, fours, sixes;
        String howOut;

        Batting(String name) {
            this.name = name;
        }
    }

    static final class Bowling {
        final String name;
        int legalBalls, runs, wickets, maidens;

        Bowling(String name) {
            this.name = name;
        }
    }

    public record BatterLine(String name, int runs, int balls, int fours, int sixes, String howOut, boolean out) {}

    public record BowlerLine(String name, String overs, int maidens, int runs, int wickets, String economy) {}

    public record WicketFall(int wicket, int runs, String batter, String over) {}

    final int number;
    final Squads.Team batting;
    final Squads.Team fielding;
    final Integer target;

    int runs, wickets, legalBalls, extras;
    String striker, nonStriker, bowler, lastBowler;
    boolean freeHit;
    private int nextBatter = 2;
    private int overLegal, overOffBowler;

    final Map<String, Batting> batters = new LinkedHashMap<>();
    final Map<String, Bowling> bowlers = new LinkedHashMap<>();
    final List<WicketFall> falls = new ArrayList<>();
    /** Runs scored in each over, extras included. Index 0 is over 1. */
    final List<Integer> overRuns = new ArrayList<>();

    Innings(int number, Squads.Team batting, Squads.Team fielding, Integer target) {
        this.number = number;
        this.batting = batting;
        this.fielding = fielding;
        this.target = target;
        striker = batting.players().get(0).name();
        nonStriker = batting.players().get(1).name();
        batters.put(striker, new Batting(striker));
        batters.put(nonStriker, new Batting(nonStriker));
    }

    void apply(Ball ball) {
        if (overLegal == 0 && overRuns.size() < ball.overNo()) {
            overRuns.add(0);
            overOffBowler = 0;
        }
        bowler = ball.bowler();
        runs += ball.totalRuns();
        extras += ball.extraRuns();
        overRuns.set(overRuns.size() - 1, overRuns.getLast() + ball.totalRuns());
        overOffBowler += ball.runsOffBowler();

        Batting bat = batters.get(ball.striker());
        if (ball.extra() != Extra.WIDE) bat.balls++;
        bat.runs += ball.runsBat();
        if (ball.runsBat() == 4) bat.fours++;
        if (ball.runsBat() == 6) bat.sixes++;

        Bowling bowl = bowlers.computeIfAbsent(bowler, Bowling::new);
        bowl.runs += ball.runsOffBowler();
        if (ball.legal()) {
            legalBalls++;
            overLegal++;
            bowl.legalBalls++;
        }

        if (ball.runsRun() % 2 == 1) swapEnds();
        if (ball.wicket() != null) fall(ball, bowl);

        // A no-ball earns a free hit, and a wide off the free hit does not use it up.
        freeHit = ball.extra() == Extra.NO_BALL || (freeHit && ball.extra() == Extra.WIDE);

        if (overLegal == 6) {
            if (overOffBowler == 0) bowl.maidens++;
            overLegal = 0;
            lastBowler = bowler;
            bowler = null;
            swapEnds();
        }
    }

    private void fall(Ball ball, Bowling bowl) {
        wickets++;
        if (ball.wicket() != Wicket.RUN_OUT) bowl.wickets++;
        batters.get(ball.dismissed()).howOut = howOut(ball);
        falls.add(new WicketFall(wickets, runs, ball.dismissed(), overs()));
        if (nextBatter >= batting.players().size()) return;
        String incoming = batting.players().get(nextBatter++).name();
        batters.put(incoming, new Batting(incoming));
        if (ball.dismissed().equals(striker)) striker = incoming;
        else nonStriker = incoming;
    }

    private static String howOut(Ball b) {
        return switch (b.wicket()) {
            case BOWLED -> "b " + b.bowler();
            case LBW -> "lbw b " + b.bowler();
            case CAUGHT -> b.fielder().equals(b.bowler()) ? "c & b " + b.bowler() : "c " + b.fielder() + " b " + b.bowler();
            case STUMPED -> "st " + b.fielder() + " b " + b.bowler();
            case RUN_OUT -> "run out (" + b.fielder() + ")";
        };
    }

    private void swapEnds() {
        String s = striker;
        striker = nonStriker;
        nonStriker = s;
    }

    public boolean complete() {
        return wickets == 10 || legalBalls == OVERS * 6 || (target != null && runs >= target);
    }

    public boolean betweenOvers() {
        return overLegal == 0 && (overRuns.isEmpty() || bowler == null);
    }

    /** The over that the next ball belongs to, 1 to 20. */
    int currentOver() {
        return legalBalls / 6 + 1;
    }

    int nextBallNo() {
        return overLegal + 1;
    }

    public String overs() {
        return overs(legalBalls);
    }

    public static String overs(int legalBalls) {
        return legalBalls / 6 + "." + legalBalls % 6;
    }

    /** Runs per over to two decimals. Uses balls, because 4.3 overs is 4.5 in decimal. */
    public static String rate(int runs, int balls) {
        return balls == 0 ? "0.00" : String.format(java.util.Locale.ROOT, "%.2f", runs * 6.0 / balls);
    }

    public BatterLine batter(String name) {
        return line(batters.get(name));
    }

    List<BatterLine> batterLines() {
        return batters.values().stream().map(this::line).toList();
    }

    BatterLine line(Batting b) {
        return new BatterLine(b.name, b.runs, b.balls, b.fours, b.sixes, b.howOut == null ? "not out" : b.howOut, b.howOut != null);
    }

    List<BowlerLine> bowlerLines() {
        return bowlers.values().stream().map(this::line).toList();
    }

    BowlerLine line(Bowling b) {
        return new BowlerLine(b.name, overs(b.legalBalls), b.maidens, b.runs, b.wickets, rate(b.runs, b.legalBalls));
    }
}
