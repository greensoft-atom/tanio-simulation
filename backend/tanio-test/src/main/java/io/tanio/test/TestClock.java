package io.tanio.test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** The normal time plus a difference that a test can make bigger. So a test doesn't wait 30 days for the end of a session. */
public class TestClock extends Clock {

    private volatile Duration ahead = Duration.ZERO;

    public void goForward(Duration time) {
        ahead = ahead.plus(time);
    }

    @Override
    public Instant instant() {
        return Instant.now().plus(ahead);
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return this;
    }
}
