package io.tanio.common.admin;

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
    List<Events> undeliveredEvents;

    @Value
    public static class Job {
        String name;
        Instant lastRunAt;
        /** Starts with FAILED if something went wrong; then look into the log. */
        String lastResult;
    }

    @Value
    public static class Events {
        String receiver;
        long waiting;
        /** Refused 20 times. Somebody must look at them. */
        long dead;
        Instant oldest;
    }
}
