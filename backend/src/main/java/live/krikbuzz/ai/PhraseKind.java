package live.krikbuzz.ai;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import live.krikbuzz.match.Ball;

/** The kinds of ball a commentary line can describe, and which facts of the ball each may mention. */
enum PhraseKind {
    DOT("no run; the ball goes towards {zone}", "batter", "bowler", "length", "zone"),
    RUNS("{runs} run; {runs} becomes \"a single\", \"two\" or \"three\"", "batter", "bowler", "length", "zone", "runs"),
    FOUR("a four along the ground through {zone}", "batter", "bowler", "length", "zone"),
    SIX("a six over {zone}", "batter", "bowler", "length", "zone"),
    WIDE("a wide", "batter", "bowler"),
    NO_BALL("a no-ball, so the next ball is a free hit", "batter", "bowler"),
    BYES("byes or leg-byes; {runs} becomes \"a single\" or \"four\"", "batter", "bowler", "runs"),
    BOWLED("out, bowled", "batter", "bowler", "length"),
    CAUGHT("out, caught by {fielder}", "batter", "bowler", "fielder", "length"),
    LBW("out, leg before wicket", "batter", "bowler", "length"),
    STUMPED("out, stumped by the keeper {fielder}", "batter", "bowler", "fielder"),
    RUN_OUT("out, run out by {fielder}", "batter", "fielder");

    private static final Pattern SLOT = Pattern.compile("\\{(\\w*)}");
    /** A line is reused for many balls, so anything specific that is not a slot would be an invention. */
    private static final Pattern INVENTED = Pattern.compile(
            "\\d|[{}]|\\b(two|three|four runs|five|seven|eight|nine|ten|fifty|century|hundred|hat-?trick|record|first|second|third|last|final"
                    + "|kmph|km|mph|crowd|stadium|debut|captain|umpire|review|drs|dropped|powerplay|death|chase|target|over)\\b",
            Pattern.CASE_INSENSITIVE);

    final String meaning;
    final Set<String> slots;

    PhraseKind(String meaning, String... slots) {
        this.meaning = meaning;
        this.slots = Set.of(slots);
    }

    static PhraseKind of(Ball b) {
        if (b.wicket() != null) return valueOf(b.wicket().name());
        return switch (b.extra()) {
            case WIDE -> WIDE;
            case NO_BALL -> NO_BALL;
            case BYE, LEG_BYE -> BYES;
            case NONE -> b.runsBat() == 0 ? DOT : b.runsBat() == 4 ? FOUR : b.runsBat() == 6 ? SIX : RUNS;
        };
    }

    /** Whether a line written by the LLM is safe to use for every ball of this kind. */
    boolean accepts(String line) {
        if (line.length() < 15 || line.length() > 130) return false;
        List<String> used = SLOT.matcher(line).results().map(m -> m.group(1)).toList();
        if (!slots.containsAll(used) || used.stream().distinct().count() != used.size()) return false;
        if (!used.contains("batter") && !used.contains("bowler")) return false;
        if (slots.contains("runs") && !used.contains("runs")) return false;
        String rest = SLOT.matcher(line).replaceAll("x");
        if (this == SIX) rest = rest.replaceAll("(?i)\\bover x\\b", "");
        return !INVENTED.matcher(rest).find();
    }

    String describeForPrompt() {
        return name() + ": " + meaning + ". Slots: " + Arrays.toString(slots.stream().sorted().map(s -> "{" + s + "}").toArray());
    }
}
