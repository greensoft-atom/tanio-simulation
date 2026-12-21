package io.tanio.common.admin;

import io.tanio.common.events.UndeliveredEvents;
import java.time.Instant;
import java.util.List;
import lombok.Value;

/** The health of one service on one page. */
@Value
public class ServiceStatus {

    String service;
    String version;
    Instant startedAt;
    Instant now;
    List<Job> jobs;
    /** Events that other services haven't taken yet. Empty = everything was delivered. */
    List<UndeliveredEvents> undeliveredEvents;

    @Value
    public static class Job {
        String name;
        Instant lastRunAt;
        /** Starts with FAILED if something went wrong; then look into the log. */
        String lastResult;
    }
}
