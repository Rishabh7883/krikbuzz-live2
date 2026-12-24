package live.krikbuzz.match;

import java.time.Instant;
import java.util.List;
import java.util.random.RandomGenerator;
import live.krikbuzz.match.Ball.Extra;
import live.krikbuzz.match.Ball.Wicket;

/** Decides what happens on the next ball. Knows the odds; Innings knows the rules. */
public final class Simulator {
    private static final List<String> LENGTHS = List.of("full", "good length", "back of a length", "short", "yorker length");
    static final List<String> ZONES = List.of("third", "point", "cover", "long-off", "long-on", "midwicket", "square leg", "fine leg");

    private final RandomGenerator random;

    public Simulator(RandomGenerator random) {
        this.random = random;
    }

    /** @param forced null for a natural ball, or one of 0-4, 6, W, WD, NB (from the admin endpoint). */
    Ball next(Game game, long seq, String forced) {
        Innings in = game.current();
        Squads.Player batter = in.batting.player(in.striker);
        String bowler = in.bowler != null ? in.bowler : pickBowler(in);

        int bat = 0, extraRuns = 0;
        Extra extra = Extra.NONE;
        Wicket wicket = null;
        String dismissed = null, fielder = null;

        String outcome = forced != null ? forced : roll(in, batter);
        switch (outcome) {
            case "W" -> {
                wicket = pickWicket(in.freeHit);
                dismissed = in.striker;
                fielder = switch (wicket) {
                    case CAUGHT, RUN_OUT -> pick(in.fielding.players()).name();
                    case STUMPED -> in.fielding.keeper().name();
                    default -> null;
                };
            }
            case "WD" -> {
                extra = Extra.WIDE;
                extraRuns = 1;
            }
            case "NB" -> {
                extra = Extra.NO_BALL;
                extraRuns = 1;
                bat = random.nextInt(4) == 0 ? 4 : random.nextInt(2);
            }
            case "B", "LB" -> {
                extra = outcome.equals("B") ? Extra.BYE : Extra.LEG_BYE;
                extraRuns = random.nextInt(6) == 0 ? 4 : 1;
            }
            default -> bat = Integer.parseInt(outcome);
        }
        return new Ball(game.matchId, seq, game.number, in.number, in.currentOver(), in.nextBallNo(),
                in.striker, in.nonStriker, bowler, bat, extra, extraRuns, wicket, dismissed, fielder,
                pick(LENGTHS), pick(ZONES), null, null, Instant.now());
    }

    private String roll(Innings in, Squads.Player batter) {
        int over = in.currentOver();
        double push = over <= 6 ? 1.15 : over <= 15 ? 0.95 : 1.45;
        if (in.target != null) {
            double required = (in.target - in.runs) * 6.0 / Math.max(1, Innings.OVERS * 6 - in.legalBalls);
            push *= Math.clamp(required / 8.5, 0.8, 1.35);
        }
        double skill = 0.55 + batter.batting() * 0.6;
        String[] outcomes = {"0", "1", "2", "3", "4", "6", "W", "WD", "NB", "B", "LB"};
        double[] odds = {36 / skill, 36, 8, 0.6, 11 * push * skill, 4.8 * push * skill,
                4.6 * push / skill, 3.4, 0.5, 0.5, 1.4};
        double total = 0;
        for (double o : odds) total += o;
        double roll = random.nextDouble() * total;
        for (int i = 0; i < odds.length; i++) {
            roll -= odds[i];
            if (roll < 0) return outcomes[i];
        }
        return "0";
    }

    private Wicket pickWicket(boolean freeHit) {
        if (freeHit) return Wicket.RUN_OUT; // the only way out off a free hit
        double r = random.nextDouble();
        return r < .58 ? Wicket.CAUGHT : r < .78 ? Wicket.BOWLED : r < .90 ? Wicket.LBW : r < .96 ? Wicket.RUN_OUT : Wicket.STUMPED;
    }

    /**
     * Six bowlers, four overs each, never two in a row. Always choosing among those with the most overs
     * left means the innings can never run out of legal choices.
     */
    private String pickBowler(Innings in) {
        var free = in.fielding.players().stream()
                .filter(Squads.Player::bowls)
                .filter(p -> !p.name().equals(in.lastBowler))
                .filter(p -> oversBowled(in, p) < Innings.MAX_OVERS_PER_BOWLER)
                .toList();
        int fewest = free.stream().mapToInt(p -> oversBowled(in, p)).min().orElseThrow();
        return pick(free.stream().filter(p -> oversBowled(in, p) == fewest).toList()).name();
    }

    private static int oversBowled(Innings in, Squads.Player p) {
        var line = in.bowlers.get(p.name());
        return line == null ? 0 : line.legalBalls / 6;
    }

    private <T> T pick(List<T> from) {
        return from.get(random.nextInt(from.size()));
    }
}
