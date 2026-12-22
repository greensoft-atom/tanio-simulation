package io.tanio.common.data;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;

/** Runs all {@link NightlyCheck}s of the service after the purge. Every problem is an ERROR in the log; the sum is on the status page. */
@Slf4j
@RequiredArgsConstructor
public class NightlyChecks {

    /** More lines of one check only fill the log. The number of problems is complete anyway. */
    private static final int LINES_PER_CHECK = 20;

    private final List<NightlyCheck> checks;
    private final JobRunner jobs;

    @Scheduled(cron = "0 30 4 * * *", zone = "UTC")
    public void run() {
        jobs.run("nightly-checks", Duration.ofHours(1), this::checkAll);
    }

    /** A check that fails doesn't stop the others. */
    String checkAll() {
        List<String> wrong = new ArrayList<>();
        for (NightlyCheck check : checks) {
            try {
                List<String> problems = check.problems();
                problems.stream().limit(LINES_PER_CHECK).forEach(problem -> log.error("Nightly check {}: {}", check.name(), problem));
                if (!problems.isEmpty()) {
                    wrong.add(check.name() + " " + problems.size());
                }
            } catch (RuntimeException e) {
                log.error("Nightly check {} couldn't run", check.name(), e);
                wrong.add(check.name() + " didn't run");
            }
        }
        return wrong.isEmpty() ? "OK: " + checks.size() + " checks" : "FAILED: " + String.join(", ", wrong) + ". Details in the log";
    }
}
