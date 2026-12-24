package live.krikbuzz.realtime;

import io.lettuce.core.RedisURI;
import live.krikbuzz.config.AppProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;

@Configuration
class BusConfig {
    @Bean
    Bus bus(Hub hub, AppProperties props) {
        if (props.redisUrl() == null || props.redisUrl().isBlank()) return new LocalBus(hub);
        var uri = RedisURI.create(props.redisUrl());
        var connections = new LettuceConnectionFactory(LettuceConnectionFactory.createRedisConfiguration(uri));
        if (uri.isSsl()) connections.setUseSsl(true);
        connections.afterPropertiesSet();
        connections.start();
        return new RedisBus(hub, connections);
    }
}
