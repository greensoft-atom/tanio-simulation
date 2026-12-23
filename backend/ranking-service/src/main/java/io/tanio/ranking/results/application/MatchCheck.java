package io.tanio.ranking.results.application;

import io.tanio.common.data.NightlyCheck;
import io.tanio.common.data.TimeUuid;
import io.tanio.ranking.results.domain.MatchRecordRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * A counted match or a guild match whose final lives didn't all arrive within an hour never told the lobby (MatchRecorded, ranking.md
 * §11, D172, D174): no guild stats and no treasury income; a guild match waits for the lobby's timeout. A life is missing: refused
 * (spool/refused/ on its node) or lost. The last two days, so each match is in two nights at most.
 */
@Component
@RequiredArgsConstructor
class MatchCheck implements NightlyCheck {

    static final Duration WAIT = Duration.ofHours(1);
    static final Duration BACK = Duration.ofDays(2);

    private final MatchRecordRepository matches;
    private final Clock clock;

    @Override
    public String name() {
        return "matches";
    }

    @Override
    public List<String> problems() {
        Instant now = clock.instant();
        List<String> problems = new ArrayList<>();
        for (Object[] row : matches.incomplete(Date.from(now.minus(BACK)), Date.from(now.minus(WAIT)))) {
            problems.add("match " + TimeUuid.fromBytes((byte[]) row[0]) + ": " + row[2] + " of " + row[1] + " final lives, so the lobby"
                    + " got no MatchRecorded: look for the others in spool/refused/ of its node; GET /admin/ranking/matches/"
                    + TimeUuid.fromBytes((byte[]) row[0]));
        }
        return problems;
    }
}
