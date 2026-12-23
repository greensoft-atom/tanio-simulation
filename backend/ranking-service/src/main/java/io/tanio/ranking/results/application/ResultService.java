package io.tanio.ranking.results.application;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.common.data.TimeUuid;
import io.tanio.common.data.Transactions;
import io.tanio.common.events.MatchRecorded;
import io.tanio.common.events.Outbox;
import io.tanio.common.events.ResultRecorded;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.game.result.LifeResult;
import io.tanio.game.result.MatchPart;
import io.tanio.ranking.boards.application.BoardService;
import io.tanio.ranking.results.domain.LifeRecord;
import io.tanio.ranking.results.domain.LifeRecordRepository;
import io.tanio.ranking.results.domain.MatchParticipant;
import io.tanio.ranking.results.domain.MatchParticipantRepository;
import io.tanio.ranking.results.domain.MatchRecordRepository;
import io.tanio.ranking.stats.application.StatsService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Takes the results of the game-servers (ranking.md §2, §3): one transaction per result writes the life, the match of a final life
 * (§10), the statistics, the boards and the event ResultRecorded for player-service, and for the lobby if the player has a guild. A
 * life that is known already is a duplicate and changes nothing.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ResultService {

    public static final int MAX_RESULTS = 500;
    static final String PLAYER = "player";
    static final String LOBBY = "lobby";

    private final LifeRecordRepository lives;
    private final MatchRecordRepository matches;
    private final MatchParticipantRepository participants;
    private final ObjectMapper json;
    private final StatsService stats;
    private final BoardService boards;
    private final Outbox outbox;
    private final Transactions transactions;
    private final Clock clock;

    public TakeAnswer take(List<LifeResult> results) {
        Instant now = clock.instant();
        int stored = 0;
        int duplicates = 0;
        List<TakeAnswer.Refusal> refused = new ArrayList<>();
        for (LifeResult r : results) {
            String problem = r == null ? "empty" : r.problem(now);
            if (problem != null) {
                refuse(refused, r, problem);
                continue;
            }
            try {
                if (transactions.run(() -> store(r, now))) {
                    stored++;
                } else {
                    duplicates++;
                }
            } catch (DataIntegrityViolationException e) {
                if (lives.existsById(r.getLifeId())) {
                    duplicates++; // the other instance stored the same life at this moment
                } else {
                    refuse(refused, r, "the database refused it: " + e.getMostSpecificCause().getMessage()); // too long, too big
                }
            }
        }
        return new TakeAnswer(stored, duplicates, refused);
    }

    /** The last final life of a counted match or a guild match: the lobby gets the whole match, once (guild.md §3, D172, D174). */
    private void publishMatch(LifeResult last, MatchPart match) {
        List<MatchRecorded.Participant> players = new ArrayList<>();
        for (MatchParticipant p : participants.findByMatchIdOrderByTeamAscScoreDescAccountIdAsc(match.getMatchId())) {
            players.add(new MatchRecorded.Participant(p.getAccountId(), p.getTeam(), p.getGuildId(), p.getWon(), p.isQualified(),
                    p.getKills(), p.getSeconds(), p.getPlace(), p.getTeamScore()));
        }
        MatchRecorded recorded = new MatchRecorded(match.getMatchId(), last.getMode(), match.getEndedAt(), match.getEndReason(),
                match.getWinner(), players, match.getGuildMatchId());
        outbox.publish(match.getMatchId(), match.getMatchId().getMostSignificantBits(), recorded, LOBBY);
    }

    private static void refuse(List<TakeAnswer.Refusal> refused, LifeResult r, String problem) {
        String id = r == null || r.getLifeId() == null ? "" : r.getLifeId().toString();
        log.error("Result {} refused: {}. The game-server keeps it in spool/refused/", id, problem);
        refused.add(new TakeAnswer.Refusal(id, problem));
    }

    /**
     * The player's own lives of the last 35 days, newest first, without the empty final lives of matches. The cursor is the end of
     * the last life on the page.
     */
    public PageResponse<LifeInfo> mine(long accountId, PageQuery page) {
        List<LifeRecord> rows = lives.findByAccountIdAndEndedAtBeforeAndMaxLevelGreaterThanOrderByEndedAtDesc(accountId, before(page), 0,
                page.rows());
        return page.answer(rows, LifeInfo::of, r -> r.getEndedAt().toEpochMilli());
    }

    /** For the admin: every life, the empty final lives too. */
    public PageResponse<LifeDetails> details(long accountId, PageQuery page) {
        List<LifeRecord> rows = lives.findByAccountIdAndEndedAtBeforeOrderByEndedAtDesc(accountId, before(page), page.rows());
        return page.answer(rows, LifeDetails::of, r -> r.getEndedAt().toEpochMilli());
    }

    /** Without a cursor: from a day ahead, as the first page's "before" must be a time that MySQL can hold. */
    private Instant before(PageQuery page) {
        return Instant.ofEpochMilli(Math.min(page.beforeId(), clock.instant().plus(Duration.ofDays(1)).toEpochMilli()));
    }

    private boolean store(LifeResult r, Instant now) {
        if (lives.existsById(r.getLifeId())) {
            return false;
        }
        lives.saveAndFlush(LifeRecord.of(r, now, itemsJson(r))); // the primary key is checked here, before the sums
        MatchPart match = r.getMatch();
        if (match != null) {
            matches.insertOnce(TimeUuid.toBytes(match.getMatchId()), r.getMode(), match.getGuildMatchId(), r.getNode(), r.getRoomId(),
                    Date.from(match.getStartedAt()), Date.from(match.getEndedAt()), match.getWinner() == 0 ? null : match.getWinner(),
                    match.getEndReason(), match.getCounted(), match.getPlayers(), Date.from(now));
            participants.saveAndFlush(MatchParticipant.of(r));
            // insertOnce holds the match's row lock: the final life that completes the match sees all the others. Without players
            // (a game-server before step 4f) the lobby gets nothing. A guild match goes to the lobby also when it didn't count
            // (VOID, a drain, friendly): the lobby ends its guild match with it (D174).
            Integer players = match.getPlayers();
            boolean wanted = match.getCounted() || match.getGuildMatchId() != null;
            if (wanted && players != null && participants.countByMatchId(match.getMatchId()) == players) {
                publishMatch(r, match);
            }
        }
        stats.addResult(r);
        if (!r.friendlyMatch()) {
            boards.record(r); // a challenge is played for fun (D165)
        }
        ResultRecorded recorded = new ResultRecorded(r.getMode(), r.getEndedAt(), r.getScore(), r.getEarned(), r.getActiveSeconds(),
                r.getKills(), r.getBotKills(), r.getShapes(), r.getGems(), r.getMaxLevel(), r.getEndReason(), r.getItemsUsed(),
                r.getGuildId(), match == null ? null : match.getQualified(), match == null ? null : match.getWon(), r.getFriendly());
        if (r.getGuildId() == null) {
            outbox.publish(r.getLifeId(), r.getAccountId(), recorded, PLAYER);
        } else {
            outbox.publish(r.getLifeId(), r.getAccountId(), recorded, PLAYER, LOBBY); // the guild exp (guild.md §7)
        }
        return true;
    }

    private String itemsJson(LifeResult r) {
        if (r.getItemsUsed() == null || r.getItemsUsed().isEmpty()) {
            return null;
        }
        try {
            return json.writeValueAsString(r.getItemsUsed());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("items of life " + r.getLifeId(), e); // a map of strings and numbers: never
        }
    }
}
