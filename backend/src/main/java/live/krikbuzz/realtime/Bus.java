package live.krikbuzz.realtime;

import java.util.function.Consumer;

/** Carries news between server instances. With one instance, that means straight back to the local hub. */
public interface Bus {
    /** Tells the other instances that a new ball is in the database. */
    void ballBowled(String matchId);

    void onBall(Consumer<String> catchUp);

    /** Sends a non-ball message to every fan of the match on every instance. */
    void broadcast(String matchId, String text);
}
