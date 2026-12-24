package live.krikbuzz.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import live.krikbuzz.match.Game;
import live.krikbuzz.match.Innings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ScorebookAnswersTest {
    private static final ScorebookAnswers BOOK = new ScorebookAnswers(
            new Game.Score(1, "MUM", "CHE", 62, 1, "7.3", "8.27", null, null, null, null,
                    "Rohan Sabnis", "Advait Karnik", "Bala Ezhilan", false, List.of(8, 9), false, null),
            List.of(new Game.InningsCard(1, "MUM", 62, 1, "7.3", "8.27", 4,
                    List.of(new Innings.BatterLine("Rohan Sabnis", 34, 20, 4, 1, "not out", false),
                            new Innings.BatterLine("Advait Karnik", 18, 17, 2, 0, "not out", false),
                            new Innings.BatterLine("Zubin Daruwala", 6, 8, 1, 0, "b Bala Ezhilan", true)),
                    List.of(new Innings.BowlerLine("Bala Ezhilan", "3.3", 0, 21, 1, "6.00")), List.of())));

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "who is the top scorer?|Top scorer: Rohan Sabnis with 34 off 20 balls.",
            "Who has scored the most runs so far?|Top scorer: Rohan Sabnis with 34 off 20 balls.",
            "Best bowler?|Best bowler: Bala Ezhilan with 1/21 in 3.3 overs.",
            "What's the score?|MUM are 62/1 after 7.3 overs.",
            "What is the current run rate?|MUM are scoring at 8.27 an over.",
            "How many sixes have been hit?|Total sixes: MUM 1.",
            "How many runs has Karnik scored?|Advait Karnik has 18 off 17 balls, with 2 fours and 0 sixes (not out)."})
    void answersFromTheCard(String question, String answer) {
        assertThat(BOOK.answer(question)).contains(answer);
    }

    /** Each contains a word it does not know, so it must not guess. */
    @ParameterizedTest
    @ValueSource(strings = {"Who was the top scorer in IPL 2016?", "Will Sabnis win the match?", "How many runs has Kohli scored?", "What is the weather?", "Who?"})
    void staysSilentWhenItDoesNotUnderstandEveryWord(String question) {
        assertThat(BOOK.answer(question)).isEmpty();
    }
}
