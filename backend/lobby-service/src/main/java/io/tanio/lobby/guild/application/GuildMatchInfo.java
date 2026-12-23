package io.tanio.lobby.guild.application;

import io.tanio.game.data.RuleSet;
import io.tanio.lobby.guild.domain.GuildMatch;
import io.tanio.lobby.guild.domain.GuildMatchKind;
import io.tanio.lobby.guild.domain.GuildMatchPlayer;
import io.tanio.lobby.guild.domain.GuildMatchSide;
import io.tanio.lobby.guild.domain.GuildMatchStatus;
import io.tanio.lobby.guild.domain.StatPolicy;
import java.time.Instant;
import java.util.List;
import lombok.Value;

/** A guild match for the admin (guild-battles.md §7): its state, its sides, and in the details its starters. */
@Value
public class GuildMatchInfo {
    long guildMatchId;
    GuildMatchKind kind;
    int playersPerSide;
    RuleSet ruleSet;
    StatPolicy statPolicy;
    boolean rated;
    boolean paid;
    GuildMatchStatus status;
    Integer node;
    String roomId;
    /** The match in ranking (GET /admin/ranking/matches/...); null without a result. */
    String matchId;
    Instant createdAt;
    Instant startedAt;
    Instant deadlineAt;
    Instant endedAt;
    String endReason;
    List<SideInfo> sides;
    /** Only in the details of one match; null in lists. */
    List<PlayerInfo> players;

    @Value
    public static class SideInfo {
        int team;
        GuildBadge guild;
        /** Kills in a war; in a Guild Clash the side's points. */
        int score;
        /** 1 the winner (both for a draw), 2 the loser; 1–4 in a Guild Clash; null before the end. */
        Integer place;
        Integer ratingBefore;
        Integer ratingAfter;
        long treasuryReward;

        static SideInfo of(GuildMatchSide s, GuildBadge guild) {
            return new SideInfo(s.getTeam(), guild, s.getScore(), s.getPlace(), s.getRatingBefore(), s.getRatingAfter(),
                    s.getTreasuryReward());
        }
    }

    @Value
    public static class PlayerInfo {
        long accountId;
        int team;
        boolean played;
        int kills;
        long seconds;

        static PlayerInfo of(GuildMatchPlayer p) {
            return new PlayerInfo(p.getAccountId(), p.getTeam(), p.isPlayed(), p.getKills(), p.getSeconds());
        }
    }

    /** For the members of a guild: without the node and the room. */
    GuildMatchInfo withoutRoom() {
        return new GuildMatchInfo(guildMatchId, kind, playersPerSide, ruleSet, statPolicy, rated, paid, status, null, null, matchId,
                createdAt, startedAt, deadlineAt, endedAt, endReason, sides, players);
    }

    static GuildMatchInfo of(GuildMatch m, List<SideInfo> sides, List<PlayerInfo> players) {
        return new GuildMatchInfo(m.getId(), m.getKind(), m.getPlayersPerSide(), m.getRuleSet(), m.getStatPolicy(), m.isRated(),
                m.isPaid(), m.getStatus(), m.getNode(), m.getRoomId(), m.getMatchId() == null ? null : m.getMatchId().toString(),
                m.getCreatedAt(), m.getStartedAt(), m.getDeadlineAt(), m.getEndedAt(), m.getEndReason(), sides, players);
    }
}
