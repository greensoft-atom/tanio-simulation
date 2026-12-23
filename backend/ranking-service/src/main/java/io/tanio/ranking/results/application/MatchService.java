package io.tanio.ranking.results.application;

import io.tanio.common.error.ApiException;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.ranking.results.domain.MatchParticipant;
import io.tanio.ranking.results.domain.MatchParticipantRepository;
import io.tanio.ranking.results.domain.MatchRecord;
import io.tanio.ranking.results.domain.MatchRecordRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** The matches of the last 35 days (ranking.md §11, D171): written by {@link ResultService} with the final lives, read here. */
@Service
@RequiredArgsConstructor
public class MatchService {

    private final MatchRecordRepository matches;
    private final MatchParticipantRepository participants;
    private final Clock clock;

    /** The matches of a player, newest first. The cursor is the end of the last match on the page (ms). */
    public PageResponse<MatchInfo> of(long accountId, PageQuery page) {
        long before = Math.min(page.beforeId(), clock.instant().plus(Duration.ofDays(1)).toEpochMilli());
        List<MatchParticipant> rows = participants.findByAccountIdAndEndedAtBeforeOrderByEndedAtDesc(accountId,
                Instant.ofEpochMilli(before), page.rows());
        List<UUID> ids = new ArrayList<>(rows.size());
        for (MatchParticipant p : rows) {
            ids.add(p.getMatchId());
        }
        Map<UUID, MatchRecord> byId = new HashMap<>();
        for (MatchRecord m : matches.findAllById(ids)) {
            byId.put(m.getMatchId(), m);
        }
        return page.answer(rows, p -> MatchInfo.of(byId.get(p.getMatchId()), p), p -> p.getEndedAt().toEpochMilli());
    }

    /** @param matchId as in the results: 404 MATCH_NOT_FOUND if it's unknown or older than 35 days */
    public MatchDetails details(String matchId) {
        UUID id;
        try {
            id = UUID.fromString(matchId);
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "matchId: a UUID like 0190f2a4-…");
        }
        MatchRecord match = matches.findById(id).orElseThrow(
                () -> new ApiException(HttpStatus.NOT_FOUND, "MATCH_NOT_FOUND", "There's no match " + matchId + " of the last 35 days"));
        return MatchDetails.of(match, participants.findByMatchIdOrderByTeamAscScoreDescAccountIdAsc(id));
    }
}
