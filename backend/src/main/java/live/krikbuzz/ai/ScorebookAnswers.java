package live.krikbuzz.ai;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.ToIntFunction;
import java.util.stream.Stream;
import live.krikbuzz.match.Game.InningsCard;
import live.krikbuzz.match.Game.Score;
import live.krikbuzz.match.Innings.BatterLine;
import live.krikbuzz.match.Innings.BowlerLine;

/**
 * Answers the common questions straight from the scorecard, with no LLM involved.
 *
 * <p>It speaks only when it understands every word. "Top scorer?" is answered here. "Top scorer in 2016?" has a
 * word it does not know, so it stays silent and the question goes on to the LLM.
 */
final class ScorebookAnswers {
    private static final Set<String> FILLER = Set.of("who", "whos", "is", "s", "the", "what", "whats", "was", "are", "has", "have",
            "had", "in", "of", "this", "match", "game", "a", "an", "so", "far", "now", "currently", "current", "right", "tell",
            "me", "please", "for", "to", "did", "does", "do", "how", "many", "much", "at", "by", "and", "on", "it", "moment",
            "give", "show", "been", "there", "were", "still", "hey", "hi", "just");
    private static final Set<String> MOST = Set.of("top", "highest", "leading", "most", "best");
    private static final Set<String> BATTING = Set.of("scorer", "scored", "score", "runs", "run", "batter", "batsman", "batting", "made", "scoring");
    private static final Set<String> BOWLING = Set.of("bowler", "wickets", "wicket", "taker", "taken", "took", "bowling", "figures");
    private static final Set<String> ABOUT_PLAYER = Set.of("runs", "run", "score", "scored", "made", "hit", "balls", "faced", "out", "got",
            "wickets", "wicket", "taken", "took", "figures", "doing", "sixes", "fours", "bowled", "conceded", "not", "batting", "bowling");

    private final Score score;
    private final List<InningsCard> cards;

    ScorebookAnswers(Score score, List<InningsCard> cards) {
        this.score = score;
        this.cards = cards;
    }

    Optional<String> answer(String question) {
        var words = Stream.of(question.toLowerCase(Locale.ROOT).replace("'s", "").split("[^\\p{L}\\p{N}]+"))
                .filter(w -> !w.isEmpty() && !FILLER.contains(w)).toList();
        if (words.isEmpty()) return Optional.empty();
        if (score.overRuns().isEmpty() && cards.size() == 1) return Optional.empty();
        return Optional.ofNullable(match(words));
    }

    private String match(List<String> w) {
        if (any(w, MOST) && any(w, BATTING) && only(w, MOST, BATTING, Set.of("hit"))) return topScorer();
        if (any(w, MOST) && any(w, BOWLING) && only(w, MOST, BOWLING)) return topBowler();
        if (any(w, MOST) && w.contains("sixes") && only(w, MOST, Set.of("sixes", "hit"))) return mostHits("sixes", BatterLine::sixes);
        if (any(w, MOST) && w.contains("fours") && only(w, MOST, Set.of("fours", "hit"))) return mostHits("fours", BatterLine::fours);
        if (w.contains("rate") || w.contains("crr") || w.contains("rrr")) {
            if (only(w, Set.of("run", "rate", "crr"))) return "%s are scoring at %s an over.".formatted(score.batting(), score.runRate());
            if (only(w, Set.of("run", "rate", "rrr", "required", "needed", "asking"))) return needed();
        }
        if (any(w, Set.of("need", "needed", "required")) && only(w, Set.of("need", "needed", "required", "win", "runs", "balls", "left", "chase"))) return needed();
        if (only(w, Set.of("target"))) return score.target() == null
                ? "There is no target yet: %s are batting first.".formatted(score.batting())
                : "The target is %d.".formatted(score.target());
        if (w.contains("sixes") && only(w, Set.of("sixes", "hit"))) return teamHits("sixes", BatterLine::sixes);
        if (w.contains("fours") && only(w, Set.of("fours", "hit"))) return teamHits("fours", BatterLine::fours);
        if (w.contains("wickets") && only(w, Set.of("wickets", "fallen", "down", "lost", "gone"))) {
            return "%s have lost %d of their 10 wickets.".formatted(score.batting(), score.wickets());
        }
        if (only(w, Set.of("score", "scoreline", "total", "live", "latest", "runs"))) return scoreline();
        if (only(w, Set.of("won", "win", "winner", "winning", "result"))) {
            return score.result() != null ? score.result() + "." : "The match is still going, so there is no result yet. " + scoreline();
        }
        if (!score.inningsComplete()) {
            if (only(w, Set.of("batting", "crease", "batters", "batsmen", "strike"))) {
                return "%s is on strike, with %s at the other end.".formatted(score.striker(), score.nonStriker());
            }
            if (score.bowler() != null && only(w, Set.of("bowling", "bowler"))) return score.bowler() + " is bowling.";
        }
        return aboutPlayer(w);
    }

    private String scoreline() {
        return "%s are %d/%d after %s overs.".formatted(score.batting(), score.runs(), score.wickets(), score.overs());
    }

    private String needed() {
        if (score.result() != null) return score.result() + ".";
        if (score.target() == null) return "There is no chase yet: %s are batting first.".formatted(score.batting());
        return "%s need %d runs from %d balls, at %s an over.".formatted(score.batting(), score.runsNeeded(), score.ballsLeft(), score.requiredRate());
    }

    private String topScorer() {
        var best = leaders(batters(), BatterLine::runs);
        if (best.isEmpty()) return "Nobody has scored a run yet.";
        return joined(best.stream().map(b -> "%s with %d off %d balls".formatted(b.name(), b.runs(), b.balls())).toList(), "Top scorer: ", "Joint top scorers: ");
    }

    private String topBowler() {
        var bowlers = cards.stream().flatMap(c -> c.bowlers().stream()).toList();
        var most = leaders(bowlers, BowlerLine::wickets);
        if (most.isEmpty()) return "Nobody has taken a wicket yet.";
        int fewestRuns = most.stream().mapToInt(BowlerLine::runs).min().orElseThrow();
        var best = most.stream().filter(b -> b.runs() == fewestRuns).toList();
        return joined(best.stream().map(b -> "%s with %d/%d in %s overs".formatted(b.name(), b.wickets(), b.runs(), b.overs())).toList(), "Best bowler: ", "Joint best bowlers: ");
    }

    private String mostHits(String what, ToIntFunction<BatterLine> count) {
        var best = leaders(batters(), count);
        if (best.isEmpty()) return "Nobody has hit any " + what + " yet.";
        return joined(best.stream().map(b -> "%s (%d)".formatted(b.name(), count.applyAsInt(b))).toList(), "Most " + what + ": ", "Most " + what + ": ");
    }

    private String teamHits(String what, ToIntFunction<BatterLine> count) {
        var teams = cards.stream().map(c -> "%s %d".formatted(c.batting(), c.batters().stream().mapToInt(count).sum())).toList();
        return "Total " + what + ": " + String.join(", ", teams) + ".";
    }

    private String aboutPlayer(List<String> w) {
        var names = Stream.concat(batters().stream().map(BatterLine::name),
                cards.stream().flatMap(c -> c.bowlers().stream()).map(BowlerLine::name)).distinct()
                .filter(n -> Stream.of(n.toLowerCase(Locale.ROOT).split(" ")).anyMatch(w::contains)).toList();
        if (names.size() != 1) return null;
        String name = names.getFirst();
        if (!only(w, ABOUT_PLAYER, Set.of(name.toLowerCase(Locale.ROOT).split(" ")))) return null;

        var said = new ArrayList<String>();
        batters().stream().filter(b -> b.name().equals(name)).forEach(b ->
                said.add("%s has %d off %d balls, with %d fours and %d sixes (%s)."
                        .formatted(name, b.runs(), b.balls(), b.fours(), b.sixes(), b.howOut())));
        cards.stream().flatMap(c -> c.bowlers().stream()).filter(b -> b.name().equals(name)).forEach(b ->
                said.add("%s has bowled %s overs for %d runs and %d wickets.".formatted(name, b.overs(), b.runs(), b.wickets())));
        return String.join(" ", said);
    }

    private List<BatterLine> batters() {
        return cards.stream().flatMap(c -> c.batters().stream()).toList();
    }

    /** Everyone level at the top, or nobody if the best is zero. */
    private static <T> List<T> leaders(List<T> from, ToIntFunction<T> by) {
        int best = from.stream().max(Comparator.comparingInt(by)).map(by::applyAsInt).orElse(0);
        return best == 0 ? List.of() : from.stream().filter(x -> by.applyAsInt(x) == best).toList();
    }

    private static String joined(List<String> parts, String one, String several) {
        return (parts.size() == 1 ? one : several) + String.join(" and ", parts) + ".";
    }

    private static boolean any(List<String> words, Set<String> set) {
        return words.stream().anyMatch(set::contains);
    }

    @SafeVarargs
    private static boolean only(List<String> words, Set<String>... sets) {
        return words.stream().allMatch(w -> Stream.of(sets).anyMatch(s -> s.contains(w)));
    }
}
