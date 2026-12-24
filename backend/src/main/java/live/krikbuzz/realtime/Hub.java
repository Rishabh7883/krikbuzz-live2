package live.krikbuzz.realtime;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import live.krikbuzz.config.AppProperties;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

/**
 * Fans out every ball to every fan of a match, and replays what a returning fan missed.
 *
 * <p>Replay has no gaps because joining and publishing hold the same lock. A new fan gets the backlog queued
 * and is added to the audience in one step, so a ball bowled meanwhile lands in their queue after the backlog.
 * The lock covers only in-memory queues; the network is written by each fan's own thread.
 */
@Component
public class Hub {
    private record Logged(long seq, int game, String text) {}

    private static final class Channel {
        final ArrayDeque<Logged> balls = new ArrayDeque<>();
        final Set<FanConnection> fans = new HashSet<>();

        long lastSeq() {
            return balls.isEmpty() ? 0 : balls.getLast().seq;
        }
    }

    private final Map<String, Channel> channels = new ConcurrentHashMap<>();
    private final int retainedGames;

    Hub(AppProperties props) {
        this.retainedGames = props.retainedGames();
    }

    /** Appends a ball and sends it. A ball already seen is ignored. */
    public void ball(String matchId, long seq, int game, String text) {
        Channel channel = channel(matchId);
        synchronized (channel) {
            if (seq <= channel.lastSeq()) return;
            channel.balls.addLast(new Logged(seq, game, text));
            while (channel.balls.getFirst().game <= game - retainedGames) channel.balls.removeFirst();
            sendAll(channel, text);
        }
    }

    /** Chat, results and other messages that are not part of the replayable log. */
    public void send(String matchId, String text) {
        Channel channel = channel(matchId);
        synchronized (channel) {
            sendAll(channel, text);
        }
    }

    public List<String> ballsAfter(String matchId, long since) {
        Channel channel = channel(matchId);
        synchronized (channel) {
            return backlog(channel, since);
        }
    }

    public int viewers(String matchId) {
        Channel channel = channel(matchId);
        synchronized (channel) {
            return channel.fans.size();
        }
    }

    /** @param since the last seq the fan has, or null to start from the next live ball. */
    FanConnection join(String matchId, WebSocketSession session, Long since) {
        var fan = new FanConnection(session);
        Channel channel = channel(matchId);
        synchronized (channel) {
            long last = channel.lastSeq();
            long first = channel.balls.isEmpty() ? 0 : channel.balls.getFirst().seq;
            fan.enqueue(new TextMessage("""
                    {"type":"hello","matchId":"%s","firstSeq":%d,"lastSeq":%d,"viewers":%d}"""
                    .formatted(matchId, first, last, channel.fans.size() + 1)));
            if (since != null) backlog(channel, since).forEach(text -> fan.enqueue(new TextMessage(text)));
            channel.fans.add(fan);
        }
        fan.start();
        return fan;
    }

    void leave(String matchId, FanConnection fan) {
        Channel channel = channel(matchId);
        synchronized (channel) {
            channel.fans.remove(fan);
        }
        fan.stop();
    }

    /** Keeps idle connections open, lets clients notice a dead one, and tells them how many are watching. */
    @Scheduled(fixedRate = 10_000)
    void pulse() {
        channels.forEach((matchId, channel) -> {
            synchronized (channel) {
                sendAll(channel, "{\"type\":\"pulse\",\"lastSeq\":%d,\"viewers\":%d}".formatted(channel.lastSeq(), channel.fans.size()));
            }
        });
    }

    private Channel channel(String matchId) {
        return channels.computeIfAbsent(matchId, id -> new Channel());
    }

    private static List<String> backlog(Channel channel, long since) {
        var missed = new ArrayList<String>();
        var newestFirst = channel.balls.descendingIterator();
        while (newestFirst.hasNext()) {
            Logged ball = newestFirst.next();
            if (ball.seq <= since) break;
            missed.add(ball.text);
        }
        return missed.reversed();
    }

    private static void sendAll(Channel channel, String text) {
        var message = new TextMessage(text);
        channel.fans.forEach(fan -> fan.enqueue(message));
    }
}
