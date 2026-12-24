package live.krikbuzz.prediction;

import java.util.List;

/** The three guesses a fan can make for an over: 10 points for the right one, 3 for the one beside it. */
public final class Bucket {
    public static final List<String> ALL = List.of("0-5", "6-10", "11+");

    private Bucket() {}

    static String forRuns(int runs) {
        return runs <= 5 ? "0-5" : runs <= 10 ? "6-10" : "11+";
    }

    static int points(String guess, int runs) {
        int distance = Math.abs(ALL.indexOf(guess) - ALL.indexOf(forRuns(runs)));
        return distance == 0 ? 10 : distance == 1 ? 3 : 0;
    }
}
