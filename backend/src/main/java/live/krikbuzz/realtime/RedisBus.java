package live.krikbuzz.realtime;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/**
 * Redis pub/sub between instances. Redis may drop a message, so a ball is announced rather than carried: the
 * receiver reads every ball after its last seq from Postgres. A lost announcement is repaired by the next one.
 */
final class RedisBus implements Bus {
    private static final Logger log = LoggerFactory.getLogger(RedisBus.class);
    private static final String BALLS = "krikbuzz:balls", MESSAGES = "krikbuzz:messages";

    private final String self = UUID.randomUUID().toString();
    private final StringRedisTemplate redis;
    private final RedisMessageListenerContainer listener = new RedisMessageListenerContainer();
    private final Hub hub;

    RedisBus(Hub hub, LettuceConnectionFactory connections) {
        this.hub = hub;
        this.redis = new StringRedisTemplate(connections);
        listener.setConnectionFactory(connections);
        listener.afterPropertiesSet();
        subscribe(MESSAGES, hub::send);
        listener.start();
    }

    @Override
    public void ballBowled(String matchId) {
        publish(BALLS, matchId, "");
    }

    @Override
    public void onBall(Consumer<String> catchUp) {
        subscribe(BALLS, (matchId, text) -> catchUp.accept(matchId));
    }

    @Override
    public void broadcast(String matchId, String text) {
        hub.send(matchId, text);
        publish(MESSAGES, matchId, text);
    }

    /** If Redis is down, fans on this instance still get everything. */
    private void publish(String topic, String matchId, String text) {
        try {
            redis.convertAndSend(topic, self + "\n" + matchId + "\n" + text);
        } catch (RuntimeException e) {
            log.warn("Redis publish failed: {}", e.toString());
        }
    }

    private interface Receiver {
        void accept(String matchId, String text);
    }

    private void subscribe(String topic, Receiver receiver) {
        MessageListener onMessage = (message, pattern) -> {
            String[] parts = new String(message.getBody(), StandardCharsets.UTF_8).split("\n", 3);
            if (!parts[0].equals(self)) receiver.accept(parts[1], parts[2]);
        };
        listener.addMessageListener(onMessage, new ChannelTopic(topic));
    }

    void stop() {
        listener.stop();
    }
}
