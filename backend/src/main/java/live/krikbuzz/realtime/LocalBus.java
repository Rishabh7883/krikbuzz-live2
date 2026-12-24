package live.krikbuzz.realtime;

import java.util.function.Consumer;

/** Used when REDIS_URL is not set. */
final class LocalBus implements Bus {
    private final Hub hub;

    LocalBus(Hub hub) {
        this.hub = hub;
    }

    @Override
    public void ballBowled(String matchId) {}

    @Override
    public void onBall(Consumer<String> catchUp) {}

    @Override
    public void broadcast(String matchId, String text) {
        hub.send(matchId, text);
    }
}
