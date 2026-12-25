package live.krikbuzz.chat;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class WordFilterTest {
    private final WordFilter filter = new WordFilter();

    @ParameterizedTest
    @ValueSource(strings = {"fuck off", "f.u.c.k this", "f u c k", "what a f.u.c.k.i.n.g joke", "what a sh1t team", "FUUUCK", "you are an idiot", "you're so stupid",
            "chutiya hai tu", "saala ch0tiya chutiye", "go die", "I will kill you", "तू हरामी है"})
    void blocksAbuse(String text) {
        assertThat(filter.blocks(text)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"What a shot!", "he killed that ball", "that was a stupid shot", "151 is a good total", "Scunthorpe fans here",
            "kya maara yaar", "SIX!!!", "umpire needs glasses", "a b c d e", "क्या शॉट है", "class act", "Sabnis is on fire 🔥"})
    void letsCricketTalkThrough(String text) {
        assertThat(filter.blocks(text)).isFalse();
    }
}
