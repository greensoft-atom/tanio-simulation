package io.tanio.lobby.game.application;

import io.tanio.common.data.JobRunner;
import io.tanio.lobby.game.domain.CcuRecord;
import io.tanio.lobby.game.domain.CcuRecordRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Players online per node and minute (table ccu_history), for the admin's GET /ccu and for capacity plans. */
@Component
public class CcuHistory {

    private final GameNodes nodes;
    private final CcuRecordRepository records;
    private final JobRunner jobs;
    private final Clock clock;

    public CcuHistory(GameNodes nodes, CcuRecordRepository records, JobRunner jobs, Clock clock) {
        this.nodes = nodes;
        this.records = records;
        this.jobs = jobs;
        this.clock = clock;
    }

    @Scheduled(cron = "30 * * * * *", zone = "UTC")
    void run() {
        jobs.run("ccu", Duration.ofMinutes(1), this::record);
    }

    /** One row per node that is up. A second run in the same minute changes nothing. */
    public String record() {
        Instant minute = clock.instant().truncatedTo(ChronoUnit.MINUTES);
        int written = 0;
        for (NodeView view : nodes.nodes()) {
            if (!view.isUp()) {
                continue;
            }
            CcuRecord.Key key = new CcuRecord.Key(minute, view.getNode().name());
            if (!records.existsById(key)) {
                NodeStatus status = view.getStatus();
                records.save(CcuRecord.of(key, status.getPlayers(), status.getRooms().size()));
                written++;
            }
        }
        return written + " nodes";
    }

    /** The rows from this time on, oldest first. */
    public List<CcuRow> since(Instant from) {
        return records.findByAtMinuteGreaterThanEqualOrderByAtMinuteAscNodeAsc(from).stream()
                .map(r -> new CcuRow(r.getAtMinute(), r.getNode(), r.getPlayers(), r.getRooms()))
                .collect(Collectors.toList());
    }
}
