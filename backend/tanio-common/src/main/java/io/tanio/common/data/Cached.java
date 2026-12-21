package io.tanio.common.data;

import java.time.Clock;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Keeps something from the database in memory and reads it again after 60 seconds, so a change in the table works
 * without a restart. If the new values are broken or the database doesn't answer, the old values stay in use and
 * the log gets an ERROR. So a typing mistake in a rule table can't stop the game.
 */
@Slf4j
@RequiredArgsConstructor
public class Cached<T> {

    private static final long KEEP_MILLIS = 60_000;

    private final String name;
    private final Clock clock;
    private final Supplier<T> reader;
    private volatile T value;
    private volatile long readAgainAt;

    /** The next get() reads the database again. Call it after the transaction that changed the table. */
    public void readAgain() {
        readAgainAt = 0;
    }

    public T get() {
        T old = value;
        long now = clock.millis();
        if (old != null && now < readAgainAt) {
            return old;
        }
        readAgainAt = now + KEEP_MILLIS; // the other threads go on with the old value while this one reads
        try {
            T fresh = reader.get();
            value = fresh;
            return fresh;
        } catch (RuntimeException e) {
            if (old == null) {
                throw e; // the first time there is nothing to fall back to
            }
            log.error("Table {}: the new values can't be used, the old ones stay active: {}", name, e.getMessage(), e);
            return old;
        }
    }
}
