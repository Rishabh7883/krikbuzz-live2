package live.krikbuzz.match;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The match written out as numbered sentences. It is all the AI ever sees, and it must cite them by id. */
public final class FactSheet {
    public record Fact(String id, String text) {}

    private final List<Fact> facts = new ArrayList<>();

    private void add(String text, Object... args) {
        facts.add(new Fact("F" + (facts.size() + 1), text.formatted(args)));
    }

    public static List<Fact> of(Game g) {
        var sheet = new FactSheet();
        sheet.add("This is a T20 match: %s against %s, 20 overs each.", g.home.name(), g.away.name());
        for (Innings in : g.innings) sheet.addInnings(in);
        var s = g.score();
        if (s.result() != null) {
            sheet.add("Result: %s.", s.result());
        } else {
            sheet.add("The match is in progress, so there is no result yet.");
            if (s.target() != null) {
                sheet.add("%s need %d runs from %d balls to win. Required run rate: %s.",
                        g.current().batting.name(), s.runsNeeded(), s.ballsLeft(), s.requiredRate());
            }
            if (!s.inningsComplete()) {
                sheet.add("At the crease now: %s (on strike) and %s.", s.striker(), s.nonStriker());
                if (s.bowler() != null) sheet.add("Bowling now: %s.", s.bowler());
            }
        }
        return List.copyOf(sheet.facts);
    }

    public static List<Fact> ofInnings(Game g, int innings) {
        var sheet = new FactSheet();
        sheet.addInnings(g.innings(innings));
        if (g.result() != null) sheet.add("Result: %s.", g.result());
        return List.copyOf(sheet.facts);
    }

    private void addInnings(Innings in) {
        String team = in.batting.name();
        add("%s are %s in innings %d: %d runs for %d wickets in %s overs. Run rate: %s. Extras: %d.", team,
                in.complete() ? "finished" : "batting", in.number, in.runs, in.wickets, in.overs(),
                Innings.rate(in.runs, in.legalBalls), in.extras);
        if (in.target != null) add("The target for %s is %d.", team, in.target);

        var batters = in.batterLines();
        batters.stream().max(Comparator.comparingInt(Innings.BatterLine::runs)).filter(b -> b.runs() > 0)
                .ifPresent(b -> add("Top scorer for %s: %s with %d runs from %d balls.", team, b.name(), b.runs(), b.balls()));
        for (var b : batters) {
            add("%s (%s): %d runs from %d balls, %d fours, %d sixes, %s.",
                    b.name(), team, b.runs(), b.balls(), b.fours(), b.sixes(), b.howOut());
        }
        add("%s have hit %d fours and %d sixes.", team,
                batters.stream().mapToInt(Innings.BatterLine::fours).sum(),
                batters.stream().mapToInt(Innings.BatterLine::sixes).sum());

        String fielding = in.fielding.name();
        var bowlers = in.bowlerLines();
        bowlers.stream().max(Comparator.comparingInt(Innings.BowlerLine::wickets).thenComparing(b -> -b.runs()))
                .filter(b -> b.wickets() > 0)
                .ifPresent(b -> add("Best bowler for %s: %s with %d wickets for %d runs.", fielding, b.name(), b.wickets(), b.runs()));
        for (var b : bowlers) {
            add("%s (%s) bowling: %s overs, %d maidens, %d runs, %d wickets, economy %s.",
                    b.name(), fielding, b.overs(), b.maidens(), b.runs(), b.wickets(), b.economy());
        }
        for (var f : in.falls) {
            add("Wicket %d for %s: %s, at %d runs, in %s overs.", f.wicket(), team, f.batter(), f.runs(), f.over());
        }
        for (int i = 0; i < in.overRuns.size(); i++) add("Over %d for %s: %d runs.", i + 1, team, in.overRuns.get(i));
    }
}
