package live.krikbuzz.realtime;

import java.io.IOException;
import java.util.concurrent.LinkedBlockingQueue;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

/** One fan's socket with its own queue and virtual thread, so one slow phone never delays the others. */
final class FanConnection {
    private static final int MAX_QUEUED = 2_000;

    private final WebSocketSession session;
    private final LinkedBlockingQueue<TextMessage> queue = new LinkedBlockingQueue<>(MAX_QUEUED);
    private volatile Thread writer;

    FanConnection(WebSocketSession session) {
        this.session = session;
    }

    /** Never blocks. A fan too far behind is disconnected, then reconnects and replays from their last seq. */
    void enqueue(TextMessage message) {
        if (!queue.offer(message)) stop();
    }

    void start() {
        writer = Thread.ofVirtual().name("fan-" + session.getId()).start(() -> {
            try {
                while (session.isOpen()) session.sendMessage(queue.take());
            } catch (InterruptedException | IOException | IllegalStateException e) {
                closeQuietly();
            }
        });
    }

    void stop() {
        if (writer != null) writer.interrupt();
    }

    private void closeQuietly() {
        try {
            session.close(CloseStatus.SESSION_NOT_RELIABLE);
        } catch (IOException | IllegalStateException ignored) {
            // The socket is already gone, which is what we wanted.
        }
    }
}
