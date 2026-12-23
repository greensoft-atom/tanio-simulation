package io.tanio.ranking.results.application;

import io.tanio.ranking.results.domain.MatchParticipant;
import io.tanio.ranking.results.domain.MatchRecord;
import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;
import lombok.Value;

/** One match for the admin (GET /admin/ranking/matches/{matchId}): where it was played, and every player in the room at its end. */
@Value
public class MatchDetails {
    String matchId;
    String mode;
    int node;
    String roomId;
    Instant startedAt;
    Instant endedAt;
    String endReason;
    /** 0: a draw or no winner. */
    int winner;
    boolean counted;
    /** When its first final life arrived. */
    Instant receivedAt;
    /** By team, then score. */
    List<Player> players;

    @Value
    public static class Player {
        long accountId;
        int team;
        Long guildId;
        /** null: a draw or no winner. */
        Boolean won;
        boolean qualified;
        long score;
        int kills;
        int seconds;
        /** Guild Clash: the place and the points of its side; null in other modes. */
        Integer place;
        Integer teamScore;
    }

    static MatchDetails of(MatchRecord m, List<MatchParticipant> participants) {
        List<Player> players = participants.stream().map(p -> new Player(p.getAccountId(), p.getTeam(), p.getGuildId(), p.getWon(),
                p.isQualified(), p.getScore(), p.getKills(), p.getSeconds(), p.getPlace(), p.getTeamScore())).collect(Collectors.toList());
        return new MatchDetails(m.getMatchId().toString(), m.getMode(), m.getNode(), m.getRoomId(), m.getStartedAt(), m.getEndedAt(),
                m.getEndReason(), m.getWinner() == null ? 0 : m.getWinner(), m.isCounted(), m.getReceivedAt(), players);
    }
}
