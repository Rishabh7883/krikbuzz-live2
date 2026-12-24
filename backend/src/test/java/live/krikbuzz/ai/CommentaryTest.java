package live.krikbuzz.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import live.krikbuzz.match.Ball;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

class CommentaryTest {
    @Test
    void rejectsLinesThatCouldInventSomething() {
        assertThat(PhraseKind.FOUR.accepts("{batter} drills it through {zone}, no stopping that.")).isTrue();
        assertThat(PhraseKind.FOUR.accepts("{batter} drills it at 140 through {zone}.")).isFalse();
        assertThat(PhraseKind.FOUR.accepts("{batter} brings up a fifty with that one.")).isFalse();
        assertThat(PhraseKind.FOUR.accepts("The crowd loves that from {batter}.")).isFalse();
        assertThat(PhraseKind.WIDE.accepts("{bowler} drifts it past {zone}, wide.")).isFalse(); // no zone for a wide
        assertThat(PhraseKind.RUNS.accepts("{batter} nudges it to {zone}.")).isFalse(); // must say how many
        assertThat(PhraseKind.DOT.accepts("Nothing at all happens there.")).isFalse(); // names nobody
    }

    @Test
    void handWrittenLinesHaveSlotsThatExist() throws IOException {
        new String(new ClassPathResource("house-phrases.txt").getInputStream().readAllBytes(), StandardCharsets.UTF_8).lines()
                .filter(l -> !l.startsWith("#")).map(l -> l.split("\\|", 2))
                .forEach(p -> assertThat(Commentator.fill(p[1], ball())).doesNotContain("{", "}"));
    }

    @Test
    void fillsSlotsFromTheBall() {
        assertThat(Commentator.fill("A {length} ball, {batter} works {bowler} to {zone} for {runs}", ball()))
                .isEqualTo("A full ball, Sabnis works Tak to cover for two");
    }

    private static Ball ball() {
        return new Ball("t", 1, 1, 1, 1, 1, "Rohan Sabnis", "Zubin Daruwala", "Mukul Tak", 2, Ball.Extra.NONE, 0,
                null, null, "Kunal Mahnot", "full", "cover", null, null, Instant.now());
    }
}
