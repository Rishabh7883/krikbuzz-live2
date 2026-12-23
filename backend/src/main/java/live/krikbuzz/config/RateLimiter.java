package live.krikbuzz.config;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/** Sliding window: at most {@code limit} hits per key in any {@code window}. Held in this instance's memory. */
public class RateLimiter {
    private final int limit;
    private final long windowMs;
    private final LongSupplier clock;
    private final Map<String, ArrayDeque<Long>> hits = new ConcurrentHashMap<>();

    public RateLimiter(int limit, Duration window) {
        this(limit, window, System::currentTimeMillis);
    }

    public RateLimiter(int limit, Duration window, LongSupplier clock) {
        this.limit = limit;
        this.windowMs = window.toMillis();
        this.clock = clock;
    }

    /** Records a hit and returns 0 when it is allowed; otherwise returns the milliseconds to wait. */
    public long tryHit(String key) {
        long now = clock.getAsLong();
        if (hits.size() > 10_000) hits.values().removeIf(q -> q.isEmpty() || q.peekLast() <= now - windowMs);
        long[] wait = {0};
        hits.compute(key, (k, old) -> {
            var queue = old == null ? new ArrayDeque<Long>() : old;
            while (!queue.isEmpty() && queue.peekFirst() <= now - windowMs) queue.pollFirst();
            if (queue.size() < limit) queue.addLast(now);
            else wait[0] = queue.peekFirst() + windowMs - now;
            return queue;
        });
        return wait[0];
    }
}
