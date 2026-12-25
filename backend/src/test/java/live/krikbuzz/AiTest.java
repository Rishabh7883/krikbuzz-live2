package live.krikbuzz;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The AI features against a stand-in LLM that sometimes lies, breaks the rules or runs out of quota. */
class AiTest {
    private static final JsonMapper JSON = JsonMapper.shared();
    private static final List<String> modelsCalled = new CopyOnWriteArrayList<>();
    private static HttpServer llm;
    private static EmbeddedPostgres postgres;
    private static ConfigurableApplicationContext app;
    private static String base, token;

    @BeforeAll
    static void start() throws Exception {
        llm = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        llm.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        llm.createContext("/chat/completions", exchange -> {
            JsonNode request = JSON.readTree(exchange.getRequestBody().readAllBytes());
            modelsCalled.add(request.path("model").asString());
            boolean outOfQuota = request.path("model").asString().equals("tired-model");
            String content = outOfQuota ? "" : reply(request.path("messages").path(0).path("content").asString(),
                    request.path("messages").path(1).path("content").asString());
            byte[] body = JSON.writeValueAsBytes(Map.of("choices", List.of(Map.of("message", Map.of("content", content)))));
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            if (outOfQuota) exchange.getResponseHeaders().add("Retry-After", "3600");
            exchange.sendResponseHeaders(outOfQuota ? 429 : 200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        llm.start();
        postgres = EmbeddedPostgres.start();
        app = new SpringApplicationBuilder(KrikbuzzApplication.class).run("--server.port=0",
                "--krikbuzz.database-url=postgresql://postgres:postgres@localhost:" + postgres.getPort() + "/postgres",
                "--krikbuzz.redis-url=", "--krikbuzz.keep-alive-url=", "--krikbuzz.ai.api-key=test",
                "--krikbuzz.ai.base-url=http://localhost:" + llm.getAddress().getPort(),
                "--krikbuzz.ai.ask-models=tired-model,good-model");
        base = "http://localhost:" + app.getEnvironment().getProperty("local.server.port");
        token = post("/api/auth/signup", "{\"email\":\"a@test.dev\",\"password\":\"password-1\",\"name\":\"A\"}").body().path("token").asString();
        Thread.sleep(6_000); // a few balls, and the first batch of commentary lines
    }

    @AfterAll
    static void stop() throws Exception {
        if (app != null) app.close();
        postgres.close();
        llm.stop(0);
    }

    private static String reply(String system, String user) {
        if (system.contains("moderate")) return "{\"abusive\":%b}".formatted(user.contains("subtle insult"));
        if (system.contains("commentary lines")) {
            return """
                    {"lines":[{"kind":"DOT","text":"AI says {batter} blocks it to {zone}."},{"kind":"DOT","text":"AI says {bowler} gives nothing away."},
                    {"kind":"DOT","text":"{bowler} hits 150 kmph there."},{"kind":"DOT","text":"{batter} is thinking of his century."}]}""";
        }
        var fact = Pattern.compile("(F\\d+): (.* are batting in innings 1: (\\d+) runs.*)").matcher(user);
        assertThat(fact.find()).isTrue();
        if (user.contains("truthfully")) {
            return "{\"answerable\":true,\"answer\":\"They have %s runs.\",\"factIds\":[\"%s\"]}".formatted(fact.group(3), fact.group(1));
        }
        return "{\"answerable\":true,\"answer\":\"They have 987 runs.\",\"factIds\":[\"%s\"]}".formatted(fact.group(1));
    }

    private record Reply(int status, JsonNode body) {}

    private static Reply post(String path, String body) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(base + path)).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        if (token != null) request.header("Authorization", "Bearer " + token);
        var response = HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.ofString());
        return new Reply(response.statusCode(), JSON.readTree(response.body()));
    }

    @Test
    void aGroundedAnswerPassesAndShowsItsFacts() throws Exception {
        var answer = post("/api/matches/demo/ask", "{\"question\":\"Summarise the innings truthfully\"}").body();
        assertThat(answer.path("source").asString()).isEqualTo("ai");
        assertThat(answer.path("facts").size()).isEqualTo(1);
        // The first model was out of quota, so the second one answered; the first is then left to rest.
        assertThat(modelsCalled).contains("tired-model", "good-model");
        post("/api/matches/demo/ask", "{\"question\":\"Summarise it again truthfully\"}");
        assertThat(modelsCalled.stream().filter("tired-model"::equals)).hasSize(1);
    }

    @Test
    void anInventedNumberNeverReachesTheFan() throws Exception {
        var answer = post("/api/matches/demo/ask", "{\"question\":\"Describe the innings however you like\"}").body();
        assertThat(answer.path("source").asString()).isEqualTo("refused");
        assertThat(answer.toString()).doesNotContain("987");
    }

    @Test
    void theLlmBlocksWhatTheWordFilterMisses() throws Exception {
        assertThat(post("/api/matches/demo/chat", "{\"text\":\"a subtle insult\"}").status()).isEqualTo(422);
        assertThat(post("/api/matches/demo/chat", "{\"text\":\"a kind word\"}").status()).isEqualTo(201);
    }

    @Test
    void onlySafeCommentaryLinesAreKept() {
        var db = app.getBean(org.springframework.jdbc.core.simple.JdbcClient.class);
        assertThat(db.sql("select text from phrases").query(String.class).list())
                .containsExactlyInAnyOrder("AI says {batter} blocks it to {zone}.", "AI says {bowler} gives nothing away.");
    }
}
