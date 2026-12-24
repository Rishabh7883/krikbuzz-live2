package live.krikbuzz.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import live.krikbuzz.match.FactSheet.Fact;
import org.junit.jupiter.api.Test;

class GroundingTest {
    private static final List<Fact> FACTS = List.of(
            new Fact("F1", "Rohan Sabnis (Mumbai Monsoon): 43 runs from 28 balls, 5 fours, 2 sixes, not out."),
            new Fact("F2", "Zubin Daruwala (Mumbai Monsoon): 12 runs from 15 balls, 1 fours, 0 sixes, b Tak."));
    private static final List<String> PLAYERS = List.of("Rohan Sabnis", "Zubin Daruwala");

    private static boolean holds(String sentence, String... ids) {
        return Grounding.holds(sentence, List.of(ids), FACTS, PLAYERS);
    }

    @Test
    void acceptsWhatTheCitedFactSays() {
        assertThat(holds("Sabnis has 43 off 28, with two sixes.", "F1")).isTrue();
    }

    @Test
    void rejectsAnInventedNumber() {
        assertThat(holds("Sabnis has 44 off 28.", "F1")).isFalse();
        assertThat(holds("Sabnis has hit seven fours.", "F1")).isFalse();
        assertThat(holds("Sabnis has a strike rate of 153.57.", "F1")).isFalse();
    }

    @Test
    void rejectsOnePlayersNumberGivenToAnother() {
        assertThat(holds("Daruwala has 43 runs.", "F2")).isFalse();
        assertThat(holds("Daruwala has 43 runs.", "F1")).isFalse();
    }

    @Test
    void rejectsAnswersWithoutARealCitation() {
        assertThat(holds("Sabnis has 43.")).isFalse();
        assertThat(holds("Sabnis has 43.", "F99")).isFalse();
    }
}
