package live.krikbuzz.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("krikbuzz")
public record AppProperties(
        String databaseUrl,
        String redisUrl,
        List<String> corsOrigins,
        String jwtSecret,
        String adminEmail,
        String adminPassword,
        long ballIntervalMs,
        int retainedGames,
        String keepAliveUrl,
        Ai ai) {

    public record Ai(
            String baseUrl,
            String apiKey,
            List<String> askModels,
            List<String> moderationModels,
            List<String> commentaryModels,
            List<String> summaryModels) {}
}
