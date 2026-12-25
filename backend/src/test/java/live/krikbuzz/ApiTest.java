package live.krikbuzz;

import static org.assertj.core.api.Assertions.assertThat;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import redis.embedded.RedisServer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The contract over real HTTP and WebSockets, against real Postgres and Redis. Two instances of the app run
 * side by side, so every test that writes to A and reads from B also proves the scale-out path.
 * The "exhibition" match is used because it moves only when a test bowls.
 */
class ApiTest {
    private static final JsonMapper JSON = JsonMapper.shared();
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final String MATCH = "/api/matches/exhibition";
    private static EmbeddedPostgres postgres;
    private static RedisServer redis;
    private static ConfigurableApplicationContext appA, appB;
    private static int a, b;
    private static String admin;

    record Reply(int status, JsonNode json) {}

    @BeforeAll
    static void start() throws Exception {
        postgres = EmbeddedPostgres.start();
        int redisPort;
        try (var s = new java.net.ServerSocket(0)) {
            redisPort = s.getLocalPort();
        }
        redis = new RedisServer(redisPort);
        redis.start();
        appA = launch(redisPort);
        appB = launch(redisPort);
        a = appA.getEnvironment().getProperty("local.server.port", Integer.class);
        b = appB.getEnvironment().getProperty("local.server.port", Integer.class);
        admin = post(a, "/api/auth/login", null, "{\"email\":\"boss@test.dev\",\"password\":\"test-admin-pass\"}").json.path("token").asString();
    }

    private static ConfigurableApplicationContext launch(int redisPort) {
        return new SpringApplicationBuilder(KrikbuzzApplication.class).run("--server.port=0",
                "--krikbuzz.database-url=postgresql://postgres:postgres@localhost:" + postgres.getPort() + "/postgres",
                "--krikbuzz.redis-url=redis://localhost:" + redisPort,
                "--krikbuzz.jwt-secret=a-test-secret-shared-by-both-instances",
                "--krikbuzz.admin-email=boss@test.dev", "--krikbuzz.admin-password=test-admin-pass",
                "--krikbuzz.ai.api-key=", "--krikbuzz.keep-alive-url=");
    }

    @AfterAll
    static void stop() throws Exception {
        if (appA != null) appA.close();
        if (appB != null) appB.close();
        redis.stop();
        postgres.close();
    }

    private static Reply send(int port, String method, String path, String token, String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (token != null) request.header("Authorization", "Bearer " + token);
        var response = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
        return new Reply(response.statusCode(), JSON.readTree(response.body()));
    }

    private static Reply post(int port, String path, String token, String body) throws Exception {
        return send(port, "POST", path, token, body);
    }

    private static Reply get(int port, String path) throws Exception {
        return send(port, "GET", path, null, null);
    }

    private static String fan() throws Exception {
        String body = "{\"email\":\"%s@test.dev\",\"password\":\"password-1\",\"name\":\"Fan\"}".formatted(UUID.randomUUID());
        return post(a, "/api/auth/signup", null, body).json.path("token").asString();
    }

    private static List<JsonNode> bowl(int port, int count) throws Exception {
        var bowled = new ArrayList<JsonNode>();
        for (int left = count; left > 0; left -= 12) {
            var reply = post(port, MATCH + "/simulate", admin, "{\"balls\":%d,\"outcome\":\"1\"}".formatted(Math.min(12, left)));
            assertThat(reply.status).isEqualTo(200);
            reply.json.path("balls").forEach(bowled::add);
        }
        return bowled;
    }

    private static final class Fan implements WebSocket.Listener, AutoCloseable {
        final List<JsonNode> received = new CopyOnWriteArrayList<>();
        private final StringBuilder partial = new StringBuilder();
        private final WebSocket socket;

        Fan(int port, String since) {
            socket = HTTP.newWebSocketBuilder()
                    .buildAsync(URI.create("ws://localhost:" + port + "/ws?matchId=exhibition" + since), this).join();
        }

        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
            partial.append(data);
            if (last) {
                received.add(JSON.readTree(partial.toString()));
                partial.setLength(0);
            }
            ws.request(1);
            return null;
        }

        List<Long> seqs() {
            return received.stream().filter(m -> m.path("type").asString().equals("ball")).map(m -> m.path("seq").asLong()).toList();
        }

        void waitFor(String type, int count) throws InterruptedException {
            for (int i = 0; i < 200 && received.stream().filter(m -> m.path("type").asString().equals(type)).count() < count; i++) Thread.sleep(25);
            assertThat(received.stream().filter(m -> m.path("type").asString().equals(type)).count()).as(type).isGreaterThanOrEqualTo(count);
        }

        @Override
        public void close() {
            socket.abort();
        }
    }

    @Test
    void healthIsExactlyTheContract() throws Exception {
        assertThat(get(a, "/api/health").json).isEqualTo(JSON.readTree("{\"status\":\"ok\"}"));
    }

    @Test
    void rolesAreEnforcedOnTheServer() throws Exception {
        String fan = fan();
        assertThat(post(a, MATCH + "/simulate", null, null).status).isEqualTo(401);
        assertThat(post(a, MATCH + "/simulate", "not.a.token", null).status).isEqualTo(401);
        assertThat(post(a, MATCH + "/simulate", fan, null).status).isEqualTo(403);
        assertThat(post(a, MATCH + "/simulate", admin, null).status).isEqualTo(200);
        var greedy = post(a, "/api/auth/signup", null,
                "{\"email\":\"%s@test.dev\",\"password\":\"password-1\",\"name\":\"x\",\"role\":\"admin\"}".formatted(UUID.randomUUID()));
        assertThat(greedy.json.path("user").path("role").asString()).isEqualTo("fan");
        assertThat(greedy.json.toString()).doesNotContain("password");
    }

    @Test
    void badInputGetsAClearError() throws Exception {
        assertThat(post(a, "/api/auth/signup", null, "{\"email\":\"nope\",\"password\":\"password-1\",\"name\":\"x\"}").status).isEqualTo(400);
        assertThat(post(a, "/api/auth/signup", null, "{\"email\":\"x@test.dev\",\"password\":\"short\",\"name\":\"x\"}").status).isEqualTo(400);
        assertThat(post(a, "/api/auth/login", null, "{\"email\":\"boss@test.dev\",\"password\":\"wrong-one\"}").status).isEqualTo(401);
        assertThat(post(a, MATCH + "/chat", fan(), "not json").status).isEqualTo(400);
        assertThat(get(a, "/api/matches/nope/balls").status).isEqualTo(404);
        assertThat(get(a, "/api/no-such-thing").status).isEqualTo(404);
    }

    @Test
    void aReturningFanGetsEveryMissedBallThenLiveOnes() throws Exception {
        long last = bowl(a, 3).getLast().path("seq").asLong();
        bowl(a, 7);
        // Balls keep coming while the fan reconnects: this is where a gap would show.
        var bowling = Thread.startVirtualThread(() -> {
            try {
                bowl(a, 24);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        try (var fan = new Fan(a, "&since=" + last)) {
            fan.waitFor("ball", 31);
            bowling.join();
            var seqs = fan.seqs();
            assertThat(seqs.subList(0, 31)).isEqualTo(LongStream.rangeClosed(last + 1, last + 31).boxed().toList());
        }
    }

    @Test
    void aBallBowledOnOneInstanceReachesFansOfTheOther() throws Exception {
        try (var fan = new Fan(b, "")) {
            fan.waitFor("hello", 1);
            long seq = bowl(a, 1).getFirst().path("seq").asLong();
            fan.waitFor("ball", 1);
            assertThat(fan.seqs()).contains(seq);
            post(a, MATCH + "/chat", fan(), "{\"text\":\"hello from the other side\"}");
            fan.waitFor("chat", 1);
        }
    }

    @Test
    void bothInstancesBowlingAtOnceStillMakeOneCleanSequence() throws Exception {
        var threads = IntStream.of(a, b).mapToObj(port -> Thread.startVirtualThread(() -> {
            try {
                bowl(port, 24);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        })).toList();
        for (var t : threads) t.join();
        Thread.sleep(300);
        var fromA = get(a, MATCH + "/balls?since=0").json.path("balls");
        var seqs = fromA.valueStream().map(x -> x.path("seq").asLong()).toList();
        assertThat(seqs).isEqualTo(LongStream.rangeClosed(seqs.getFirst(), seqs.getLast()).boxed().toList());
        assertThat(get(b, MATCH + "/balls?since=0").json.path("balls").valueStream().map(x -> x.path("seq").asLong()).toList()).containsAll(seqs);
    }

    @Test
    void predictionsLockScoreAndCannotBeDoubled() throws Exception {
        String fan = fan();
        // Get well inside an over, with room for another one after it.
        JsonNode open;
        do {
            bowl(a, 1);
            open = get(a, MATCH).json.path("match").path("openOver");
        } while (open.path("over").asInt() < 2 || open.path("over").asInt() > 19);
        int innings = open.path("innings").asInt(), over = open.path("over").asInt();

        String guess = "{\"innings\":%d,\"over\":%d,\"bucket\":\"6-10\"}";
        assertThat(post(a, MATCH + "/predictions", fan, guess.formatted(innings, over - 1)).json.path("error").asString()).isEqualTo("over_locked");
        assertThat(post(a, MATCH + "/predictions", fan, guess.formatted(innings, over)).status).isEqualTo(201);
        assertThat(post(b, MATCH + "/predictions", fan, guess.formatted(innings, over)).json.path("error").asString()).isEqualTo("already_predicted");
        assertThat(post(a, MATCH + "/predictions", fan, "{\"innings\":1,\"over\":3,\"bucket\":\"12\"}").status).isEqualTo(400);

        // Every ball is a single, so the over goes for 6 unless the chase ends inside it.
        for (int i = 0; i < 12; i++) bowl(a, 1);
        var mine = send(a, "GET", MATCH + "/predictions/me", fan, null).json.path("predictions").path(0);
        assertThat(mine.path("status").asString()).isIn("scored", "void");
        if (mine.path("actualRuns").asInt() == 6) {
            assertThat(mine.path("points").asInt()).isEqualTo(10);
            assertThat(get(b, MATCH + "/leaderboard").json.path("leaderboard").toString()).contains("\"points\":10");
        }
    }

    @Test
    void chatIsModeratedAndRateLimited() throws Exception {
        String fan = fan();
        assertThat(post(a, MATCH + "/chat", null, "{\"text\":\"hi\"}").status).isEqualTo(401);
        assertThat(post(a, MATCH + "/chat", fan, "{\"text\":\"you are an idiot\"}").status).isEqualTo(422);
        for (int i = 0; i < 4; i++) assertThat(post(a, MATCH + "/chat", fan, "{\"text\":\"great over\"}").status).isEqualTo(201);
        assertThat(post(a, MATCH + "/chat", fan, "{\"text\":\"one more\"}").status).isEqualTo(429);
        assertThat(get(a, MATCH + "/chat").json.path("messages").toString()).contains("great over").doesNotContain("idiot");
    }

    @Test
    void askAnswersFromTheScorebookAndRefusesTheRest() throws Exception {
        bowl(a, 2);
        String fan = fan();
        assertThat(post(a, MATCH + "/ask", fan, "{\"question\":\"Who is the top scorer?\"}").json.path("source").asString()).isEqualTo("scorebook");
        assertThat(post(a, MATCH + "/ask", fan, "{\"question\":\"Who won the 2011 World Cup?\"}").json.path("source").asString()).isEqualTo("refused");
    }

    @Test
    void theDemoMatchPlaysByItself() throws Exception {
        long before = get(a, "/api/matches/demo").json.path("match").path("lastSeq").asLong();
        Thread.sleep(6_000);
        long bowled = get(a, "/api/matches/demo").json.path("match").path("lastSeq").asLong() - before;
        assertThat(bowled).isBetween(2L, 4L); // two instances, but still one ball every 2.5 seconds
    }

    /** With "balls" away nothing can be read or stored; with "predictions" away the over's last ball rolls back. */
    @Test
    void aDatabaseFailureNeverBlanksOrChangesTheScore() throws Exception {
        bowl(a, 1);
        for (String table : List.of("balls", "predictions")) {
            int failed = 0;
            sql("alter table krikbuzz." + table + " rename to away");
            try {
                for (int i = 0; i < 8 && failed == 0; i++) {
                    var before = get(a, MATCH).json.path("match");
                    if (post(a, MATCH + "/simulate", admin, "{\"balls\":1,\"outcome\":\"1\"}").status == 200) continue;
                    failed++;
                    var after = get(a, MATCH).json.path("match");
                    assertThat(after.path("score")).as(table).isEqualTo(before.path("score"));
                    assertThat(after.path("lastSeq")).as(table).isEqualTo(before.path("lastSeq"));
                }
            } finally {
                sql("alter table krikbuzz.away rename to " + table);
            }
            assertThat(failed).as(table).isEqualTo(1);
            long last = get(a, MATCH).json.path("match").path("lastSeq").asLong();
            assertThat(bowl(a, 1).getFirst().path("seq").asLong()).as(table).isEqualTo(last + 1);
        }
    }

    private static void sql(String statement) throws Exception {
        try (var c = postgres.getPostgresDatabase().getConnection(); var st = c.createStatement()) {
            st.execute(statement);
        }
    }
}
