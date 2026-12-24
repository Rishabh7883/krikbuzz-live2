package live.krikbuzz.realtime;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

/** /ws?matchId=demo&since=42. Read-only and public, like the scoreboard; writes go through the HTTP API. */
@Configuration
@EnableWebSocket
class WebSocketConfig implements WebSocketConfigurer {
    private final Hub hub;
    private final JdbcClient db;

    WebSocketConfig(Hub hub, JdbcClient db) {
        this.hub = hub;
        this.db = db;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(new Handler(), "/ws").setAllowedOriginPatterns("*");
    }

    private final class Handler extends TextWebSocketHandler {
        private record Seat(String matchId, FanConnection fan) {}

        private final Map<String, Seat> seats = new ConcurrentHashMap<>();

        @Override
        public void afterConnectionEstablished(WebSocketSession session) throws Exception {
            var query = UriComponentsBuilder.fromUri(session.getUri()).build().getQueryParams();
            String matchId = query.getFirst("matchId");
            String since = query.getFirst("since");
            boolean known = matchId != null
                    && db.sql("select count(*) from matches where id = ?").param(matchId).query(Integer.class).single() == 1;
            if (!known) {
                session.close(CloseStatus.POLICY_VIOLATION.withReason("Unknown matchId"));
                return;
            }
            Long from;
            try {
                from = since == null || since.isBlank() ? null : Long.valueOf(since);
            } catch (NumberFormatException e) {
                session.close(CloseStatus.POLICY_VIOLATION.withReason("since must be a number"));
                return;
            }
            seats.put(session.getId(), new Seat(matchId, hub.join(matchId, session, from)));
        }

        @Override
        public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
            Seat seat = seats.remove(session.getId());
            if (seat != null) hub.leave(seat.matchId(), seat.fan());
        }
    }
}
