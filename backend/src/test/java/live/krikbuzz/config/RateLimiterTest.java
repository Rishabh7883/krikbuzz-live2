package live.krikbuzz.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class RateLimiterTest {
    @Test
    void slidesInsteadOfResetting() {
        var clock = new AtomicLong(1_000_000);
        var limiter = new RateLimiter(2, Duration.ofSeconds(10), clock::get);
        assertThat(limiter.tryHit("a")).isZero();
        clock.addAndGet(6_000);
        assertThat(limiter.tryHit("a")).isZero();
        assertThat(limiter.tryHit("a")).isEqualTo(4_000);
        assertThat(limiter.tryHit("b")).isZero();
        clock.addAndGet(4_000);
        assertThat(limiter.tryHit("a")).isZero(); // only the first hit has expired
        assertThat(limiter.tryHit("a")).isEqualTo(6_000);
    }
}
