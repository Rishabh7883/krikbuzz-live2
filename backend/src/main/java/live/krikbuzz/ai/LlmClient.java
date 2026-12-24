package live.krikbuzz.ai;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import live.krikbuzz.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Any OpenAI-compatible chat API (Groq by default). Returns parsed JSON, or empty when no model could answer:
 * every caller must have something sensible to do without it.
 */
@Component
public class LlmClient {
    private static final Logger log = LoggerFactory.getLogger(LlmClient.class);
    private static final long PAUSE_AFTER_ERROR_MS = 15_000;

    private final RestClient http;
    private final JsonMapper json;
    private final boolean configured;
    /** Models to leave alone until a given time, because they said 429 or failed. */
    private final Map<String, Long> restingUntil = new ConcurrentHashMap<>();

    LlmClient(AppProperties props, JsonMapper json) {
        this.json = json;
        this.configured = props.ai().apiKey() != null && !props.ai().apiKey().isBlank();
        var connections = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        connections.setReadTimeout(Duration.ofSeconds(6));
        this.http = RestClient.builder()
                .baseUrl(props.ai().baseUrl())
                .defaultHeader("Authorization", "Bearer " + (configured ? props.ai().apiKey().strip() : "none"))
                .requestFactory(connections)
                .build();
        if (!configured) log.warn("GROQ_API_KEY is not set: AI features use their built-in fallbacks");
    }

    public boolean configured() {
        return configured;
    }

    /** Tries each model in turn, skipping those that are resting. */
    public Optional<JsonNode> ask(List<String> models, String system, String user, Map<String, Object> schema, int maxTokens) {
        if (!configured) return Optional.empty();
        for (String model : models) {
            if (restingUntil.getOrDefault(model, 0L) > System.currentTimeMillis()) continue;
            try {
                return Optional.of(call(model, system, user, schema, maxTokens));
            } catch (HttpClientErrorException.TooManyRequests e) {
                rest(model, retryAfterMs(e));
            } catch (RuntimeException e) {
                rest(model, PAUSE_AFTER_ERROR_MS);
                log.warn("{} failed: {}", model, e.toString());
            }
        }
        return Optional.empty();
    }

    private JsonNode call(String model, String system, String user, Map<String, Object> schema, int maxTokens) {
        var body = new HashMap<String, Object>();
        body.put("model", model);
        body.put("messages", List.of(Map.of("role", "system", "content", system), Map.of("role", "user", "content", user)));
        body.put("max_completion_tokens", maxTokens);
        // Strict mode makes the model unable to produce anything but the schema. The safeguard model lacks it.
        boolean strict = !model.contains("safeguard");
        body.put("response_format", Map.of("type", "json_schema",
                "json_schema", Map.of("name", "reply", "strict", strict, "schema", schema)));
        if (model.startsWith("openai/gpt-oss") && strict) body.put("reasoning_effort", "low");
        if (model.startsWith("qwen/")) body.put("reasoning_effort", "none");

        JsonNode reply = http.post().uri("/chat/completions")
                .header("Content-Type", "application/json")
                .body(json.writeValueAsString(body)).retrieve().body(JsonNode.class);
        return json.readTree(reply.path("choices").path(0).path("message").path("content").asString());
    }

    private void rest(String model, long ms) {
        restingUntil.put(model, System.currentTimeMillis() + ms);
    }

    private static long retryAfterMs(HttpClientErrorException e) {
        String seconds = e.getResponseHeaders() == null ? null : e.getResponseHeaders().getFirst("Retry-After");
        try {
            return seconds == null ? 60_000 : (long) (Double.parseDouble(seconds) * 1000);
        } catch (NumberFormatException notANumber) {
            return 60_000;
        }
    }

    /** A JSON schema object with every property required, as strict mode demands. */
    public static Map<String, Object> object(Map<String, Object> properties) {
        return Map.of("type", "object", "properties", properties,
                "required", new ArrayList<>(properties.keySet()), "additionalProperties", false);
    }

    public static Map<String, Object> listOf(Map<String, Object> items) {
        return Map.of("type", "array", "items", items);
    }

    public static final Map<String, Object> STRING = Map.of("type", "string");
}
