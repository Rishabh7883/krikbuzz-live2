package live.krikbuzz.prediction;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class BucketTest {
    @ParameterizedTest
    @CsvSource({"0-5,0,10", "0-5,5,10", "0-5,6,3", "0-5,11,0", "6-10,5,3", "6-10,6,10", "6-10,10,10", "6-10,11,3",
            "11+,11,10", "11+,36,10", "11+,10,3", "11+,5,0"})
    void tenForTheBucketThreeForTheOneBeside(String guess, int runs, int points) {
        assertThat(Bucket.points(guess, runs)).isEqualTo(points);
    }
}
