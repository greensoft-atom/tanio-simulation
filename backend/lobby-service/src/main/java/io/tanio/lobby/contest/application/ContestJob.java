package io.tanio.lobby.contest.application;

import io.tanio.common.data.JobRunner;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** The contest engine every 30 s (tanio.lobby.contests-every), by one lobby at a time: the job lock contests, held at most 1 min (D184). */
@Component
@RequiredArgsConstructor
class ContestJob {

    static final String NAME = "contests";

    private final ContestEngine engine;
    private final JobRunner jobs;

    @Scheduled(fixedDelayString = "${tanio.lobby.contests-every}", initialDelayString = "${tanio.lobby.contests-every}")
    void run() {
        jobs.run(NAME, Duration.ofMinutes(1), engine::run);
    }
}
