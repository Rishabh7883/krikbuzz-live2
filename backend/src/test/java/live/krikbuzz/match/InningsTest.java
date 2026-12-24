package live.krikbuzz.match;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Random;
import live.krikbuzz.match.Ball.Extra;
import live.krikbuzz.match.Ball.Wicket;
import org.junit.jupiter.api.Test;

class InningsTest {
    private static final Squads.Team MUM = Squads.team("MUM"), CHE = Squads.team("CHE");
    private static final String BOWLER = CHE.players().get(10).name(), OTHER = CHE.players().get(9).name();

    private final Innings in = new Innings(1, MUM, CHE, null);

    private void bowl(String bowler, int bat, Extra extra, int extraRuns, Wicket wicket) {
        in.apply(new Ball("t", 1, 1, 1, in.currentOver(), in.nextBallNo(), in.striker, in.nonStriker, bowler, bat, extra,
                extraRuns, wicket, wicket == null ? null : in.striker, wicket == null ? null : CHE.players().get(0).name(),
                "full", "cover", "", "house", Instant.now()));
    }

    private void hit(int runs) {
        bowl(BOWLER, runs, Extra.NONE, 0, null);
    }

    @Test
    void oversCountLegalBallsOnly() {
        hit(0);
        bowl(BOWLER, 0, Extra.WIDE, 1, null);
        bowl(BOWLER, 0, Extra.NO_BALL, 1, null);
        hit(1);
        assertThat(in.overs()).isEqualTo("0.2");
        assertThat(in.runs).isEqualTo(3);
        assertThat(in.extras).isEqualTo(2);
    }

    @Test
    void runRateTreatsBallsAsSixthsOfAnOver() {
        assertThat(Innings.rate(45, 27)).isEqualTo("10.00"); // 4.3 overs is 4.5, not 4.3
        assertThat(Innings.rate(0, 0)).isEqualTo("0.00");
    }

    @Test
    void battersCrossOnOddRunsAndAtTheEndOfAnOver() {
        String first = in.striker, second = in.nonStriker;
        hit(1);
        assertThat(in.striker).isEqualTo(second);
        for (int i = 0; i < 5; i++) hit(0);
        assertThat(in.striker).isEqualTo(first);
        assertThat(in.lastBowler).isEqualTo(BOWLER);
    }

    @Test
    void aPlainWideDoesNotChangeStrikeButARunOffItDoes() {
        String first = in.striker;
        bowl(BOWLER, 0, Extra.WIDE, 1, null);
        assertThat(in.striker).isEqualTo(first);
        bowl(BOWLER, 0, Extra.WIDE, 2, null);
        assertThat(in.striker).isNotEqualTo(first);
    }

    @Test
    void byesCountForTheTeamButNotTheBatterOrBowler() {
        String batter = in.striker;
        bowl(BOWLER, 0, Extra.BYE, 4, null);
        assertThat(in.runs).isEqualTo(4);
        assertThat(in.batter(batter).runs()).isZero();
        assertThat(in.batter(batter).balls()).isEqualTo(1);
        assertThat(in.bowlerLines().getFirst().runs()).isZero();
    }

    @Test
    void aWideIsNotABallFacedAndCountsAgainstTheBowler() {
        bowl(BOWLER, 0, Extra.WIDE, 1, null);
        assertThat(in.batter(in.striker).balls()).isZero();
        assertThat(in.bowlerLines().getFirst().runs()).isEqualTo(1);
    }

    @Test
    void theBowlerGetsNoCreditForARunOut() {
        bowl(BOWLER, 0, Extra.NONE, 0, Wicket.RUN_OUT);
        bowl(BOWLER, 0, Extra.NONE, 0, Wicket.BOWLED);
        assertThat(in.wickets).isEqualTo(2);
        assertThat(in.bowlerLines().getFirst().wickets()).isEqualTo(1);
        assertThat(in.striker).isEqualTo(MUM.players().get(3).name());
    }

    @Test
    void sixScorelessBallsAreAMaidenEvenWithLegByes() {
        for (int i = 0; i < 5; i++) hit(0);
        bowl(BOWLER, 0, Extra.LEG_BYE, 1, null);
        assertThat(in.bowlerLines().getFirst().maidens()).isEqualTo(1);
        bowl(OTHER, 0, Extra.WIDE, 1, null);
        assertThat(in.overRuns).containsExactly(1, 1);
    }

    @Test
    void aFreeHitSurvivesAWide() {
        bowl(BOWLER, 0, Extra.NO_BALL, 1, null);
        bowl(BOWLER, 0, Extra.WIDE, 1, null);
        assertThat(in.freeHit).isTrue();
        hit(6);
        assertThat(in.freeHit).isFalse();
    }

    @Test
    void theInningsEndsAtTenWicketsOrWhenTheTargetIsReached() {
        for (int i = 0; i < 10; i++) bowl(i / 6 % 2 == 0 ? BOWLER : OTHER, 0, Extra.NONE, 0, Wicket.BOWLED);
        assertThat(in.complete()).isTrue();

        var chase = new Innings(2, MUM, CHE, 1);
        assertThat(chase.complete()).isFalse();
        chase.runs = 1;
        assertThat(chase.complete()).isTrue();
    }

    /** Plays whole random matches and checks the laws the simulator must never break. */
    @Test
    void threeHundredSimulatedMatchesObeyTheLaws() {
        var sim = new Simulator(new Random(7));
        long totalRuns = 0;
        for (int n = 1; n <= 300; n++) {
            var game = new Game("t", n, MUM, CHE);
            int seq = 0;
            while (!game.complete()) {
                if (game.current().complete()) game.openInnings(2);
                boolean freeHit = game.current().freeHit;
                Ball ball = sim.next(game, ++seq, null);
                if (freeHit && ball.wicket() != null) assertThat(ball.wicket()).isEqualTo(Wicket.RUN_OUT);
                game.apply(ball);
            }
            for (Innings i : game.innings) {
                assertThat(i.legalBalls).isLessThanOrEqualTo(120);
                assertThat(i.bowlers.values()).allMatch(b -> b.legalBalls <= 24);
                assertThat(i.batters.values().stream().mapToInt(b -> b.runs).sum() + i.extras).isEqualTo(i.runs);
                assertThat(i.overRuns.stream().mapToInt(r -> r).sum()).isEqualTo(i.runs);
                assertThat(i.falls).hasSize(i.wickets);
            }
            assertThat(game.result()).isNotNull();
            totalRuns += game.innings(1).runs;
        }
        assertThat(totalRuns / 300).isBetween(130L, 200L); // a believable T20 total
    }

    @Test
    void theOpenOverIsAlwaysOneThatHasNotStarted() {
        var game = new Game("t", 1, MUM, CHE);
        assertThat(game.openOver()).isEqualTo(new Game.OpenOver(1, 1, 1));
        game.apply(new Simulator(new Random(1)).next(game, 1, "0"));
        assertThat(game.openOver()).isEqualTo(new Game.OpenOver(1, 1, 2));
    }
}
