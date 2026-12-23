package live.krikbuzz.config;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class HealthController {
    private final String keepAliveUrl;
    private final HttpClient http = HttpClient.newHttpClient();

    HealthController(AppProperties props) {
        this.keepAliveUrl = props.keepAliveUrl();
    }

    @GetMapping({"/", "/api/health"})
    Map<String, String> health() {
        return Map.of("status", "ok");
    }

    /** The demo match must stay live, but a free Render service sleeps after 15 minutes without inbound traffic. */
    @Scheduled(initialDelay = 600_000, fixedRate = 600_000)
    void stayAwake() {
        if (keepAliveUrl == null || keepAliveUrl.isBlank()) return;
        var ping = HttpRequest.newBuilder(URI.create(keepAliveUrl + "/api/health")).build();
        http.sendAsync(ping, HttpResponse.BodyHandlers.discarding());
    }
}
