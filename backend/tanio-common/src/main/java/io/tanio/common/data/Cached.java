package io.tanio.common.data;

import java.time.Clock;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;

/**
 * Keeps something from the database in memory and reads it again after 60 seconds, so a change in the table works
 * without a restart. The first time is at the start: if the table is empty or broken, the service doesn't start.
 * Later the old values stay in use and the log gets an ERROR. So a typing mistake in a rule table can't stop the game.
 */
@Slf4j
public class Cached<T> {

    private static final long KEEP_MILLIS = 60_000;

    private final String name;
    private final Clock clock;
    private final Supplier<T> reader;
    private volatile T value;
    private volatile long readAgainAt;

    /**
     * @param name   the table, for the log
     * @param reader reads and checks. It throws an exception if something is missing or wrong
     */
    public Cached(String name, Clock clock, Supplier<T> reader) {
        this.name = name;
        this.clock = clock;
        this.reader = reader;
        this.readAgainAt = clock.millis() + KEEP_MILLIS;
        this.value = reader.get();
    }

    /** The next get() reads the database again. Call it after the transaction that changed the table. */
    public void readAgain() {
        readAgainAt = 0;
    }

    public T get() {
        long now = clock.millis();
        if (now >= readAgainAt) {
            readAgainAt = now + KEEP_MILLIS; // the other threads go on with the old value while this one reads
            try {
                value = reader.get();
            } catch (RuntimeException e) {
                log.error("Table {}: the new values can't be used, the old ones stay active: {}", name, e.getMessage(), e);
            }
        }
        return value;
    }
}
